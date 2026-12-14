package shrinkbeyond.dev;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.level.block.Rotation;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.gametest.ForgeGameTestHooks;
import net.minecraftforge.gametest.GameTestNamespace;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.registries.RegisterEvent;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.gamerules.GameRules;
import org.objectweb.asm.Type;
import shrinkbeyond.ShrinkBeyond;

/** Hands every method marked as a test to the game, which wants a file for each. Not part of the finished mod. */
@Mod.EventBusSubscriber(modid = ShrinkBeyond.ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class Tests {
	/** As in any world: fire only burns near players. */
	private static final String FIRE = "{\"type\": \"minecraft:game_rules\", \"rules\": {\"minecraft:fire_spread_radius_around_player\": 128}}";
	private static final String FAST = "{\"type\": \"minecraft:game_rules\", \"rules\": {\"minecraft:random_tick_speed\": 4096}}";
	private static final String RAIN = "{\"type\": \"minecraft:weather\", \"weather\": \"rain\"}";
	/** What is different in the world for some tests. Tests with the same environment run at the same time. */
	private static final Map<String, String> SPECIAL = Map.of(
		"littlefire", FIRE, "littlerain", FIRE + ", " + RAIN, "fastgrowth", FAST, "gardenrain", FAST + ", " + RAIN, "worldrain", RAIN
	);
	private static final Map<Identifier, ForgeGameTestHooks.TestReference> ALL = new HashMap<>();

	private Tests() {
	}

	@SubscribeEvent
	public static void register(RegisterEvent event) {
		if (!ForgeGameTestHooks.isGametestEnabled()) {
			return;
		}
		event.register(Registries.TEST_FUNCTION, registry -> {
			find();
			ALL.forEach((name, test) -> registry.register(name, test.consumer()));
			ServerStartedEvent.BUS.addListener(started -> calm(started.getServer()));
			// Rain is all there or all gone, or it would take its time and still fall on the tests that come after.
			TickEvent.LevelTickEvent.Pre.BUS.addListener(tick -> {
				if (tick.level() instanceof ServerLevel level && level.getServer() instanceof GameTestServer) {
					level.setRainLevel(level.getWeatherData().isRaining() ? 1.0F : 0.0F);
				}
			});
			AddPackFindersEvent.BUS.addListener(packs -> {
				if (packs.getPackType() == PackType.SERVER_DATA) {
					Pack pack = pack();
					packs.addRepositorySource(found -> found.accept(pack));
				}
			});
		});
	}

	/** A world where nothing happens by itself, so that tests that run next to each other only see what they did. */
	private static void calm(MinecraftServer server) {
		GameRules rules = server.getGameRules();
		rules.set(GameRules.SPAWN_MOBS, false, server);
		rules.set(GameRules.ADVANCE_WEATHER, false, server);
		rules.set(GameRules.RANDOM_TICK_SPEED, 0, server);
		rules.set(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0, server);
		rules.set(GameRules.PVP, false, server);
	}

	private static void find() {
		Type marked = Type.getType(GameTestNamespace.class);
		for (var annotation : ModList.getModFileById(ShrinkBeyond.ID).getFile().getScanResult().getAnnotations()) {
			if (annotation.annotationType().equals(marked)) {
				try {
					ForgeGameTestHooks.gatherTests(Class.forName(annotation.clazz().getClassName()), null).forEach((name, test) -> {
						if (ALL.put(name, test) != null) {
							throw new IllegalStateException("Two tests are called " + name);
						}
					});
				} catch (ClassNotFoundException e) {
					throw new IllegalStateException(e);
				}
			}
		}
	}

	private static Pack pack() {
		try {
			Path folder = Files.createTempDirectory("shrinkbeyond-tests");
			Files.writeString(folder.resolve("pack.mcmeta"), "{\"pack\": {\"description\": \"Tests\", \"min_format\": 129, \"max_format\": 129}}");
			Path tests = Files.createDirectories(folder.resolve("data/" + ShrinkBeyond.ID + "/test_instance"));
			Path environments = Files.createDirectories(folder.resolve("data/" + ShrinkBeyond.ID + "/test_environment"));
			for (var test : ALL.entrySet()) {
				var data = test.getValue().data();
				Identifier environment = data.environment();
				JsonObject json = new JsonObject();
				json.addProperty("type", "minecraft:function");
				json.addProperty("function", test.getKey().toString());
				json.addProperty("environment", environment.toString());
				json.addProperty("dimension", data.dimension().identifier().toString());
				json.addProperty("structure", data.structure().toString());
				json.addProperty("max_ticks", data.maxTicks());
				json.addProperty("setup_ticks", data.setupTicks());
				json.addProperty("required", data.required());
				json.add("rotation", Rotation.CODEC.encodeStart(JsonOps.INSTANCE, data.rotation()).getOrThrow());
				json.addProperty("sky_access", data.skyAccess());
				json.addProperty("padding", data.padding());
				Files.writeString(tests.resolve(test.getKey().getPath() + ".json"), json.toString());
				if (environment.getNamespace().equals(ShrinkBeyond.ID)) {
					JsonElement special = JsonParser.parseString(
						"{\"type\": \"minecraft:all_of\", \"definitions\": [" + SPECIAL.getOrDefault(environment.getPath(), "") + "]}"
					);
					Files.writeString(environments.resolve(environment.getPath() + ".json"), special.toString());
				}
			}
			return Pack.readMetaAndCreate(
				new PackLocationInfo("shrinkbeyond_tests", Component.literal("Tests"), PackSource.BUILT_IN, Optional.empty()),
				new PathPackResources.PathResourcesSupplier(folder), PackType.SERVER_DATA, new PackSelectionConfig(true, Pack.Position.TOP, false)
			);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
