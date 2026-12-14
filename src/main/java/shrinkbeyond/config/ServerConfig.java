package shrinkbeyond.config;

import java.util.List;
import java.util.Locale;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.BooleanValue;
import net.minecraftforge.common.ForgeConfigSpec.ConfigValue;
import net.minecraftforge.common.ForgeConfigSpec.IntValue;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.server.ServerLifecycleHooks;
import shrinkbeyond.giant.GiantTravel;
import shrinkbeyond.net.Network;

/**
 * The file a server owner edits, one for each world: serverconfig/shrinkbeyond-server.toml. A change counts as soon as
 * the file is saved. The game rules giantStomping and tinyMonsters stay what they are: switches for anyone with cheats.
 */
public final class ServerConfig {
	private static final List<String> BIGGEST = List.of("normal", "4x", "16x", "64x", "unlimited");
	private static final List<String> SMALLEST = List.of("normal", "tiny", "speck", "unlimited");
	private static final List<String> VICTIMS = List.of("everyone", "creatures", "nobody");

	private static final ConfigValue<String> BIGGEST_SIZE;
	private static final ConfigValue<String> SMALLEST_SIZE;
	private static final BooleanValue BURST_OUT;
	private static final BooleanValue BREAK_BLOCKS;
	private static final ConfigValue<String> HURT_OTHERS;
	private static final IntValue BLOCKS_PER_TICK;
	private static final BooleanValue FIT_THROUGH_GAPS;
	private static final BooleanValue PICK_UP_PLAYERS;
	private static final IntValue LITTLE_HOMES;
	private static final ForgeConfigSpec SPEC;

	static {
		ForgeConfigSpec.Builder file = new ForgeConfigSpec.Builder();
		file.comment(
			"Every change counts as soon as you save this file, no restart needed.",
			"These are the rules for everybody in this world, operators and creative mode too.",
			"The sizes players can have. Whoever is past a limit goes back to it by themselves."
		).push("sizes");
		BIGGEST_SIZE = file.comment(
			"How big players can get by eating brown mushrooms.",
			"\"normal\" means no giants at all, \"4x\", \"16x\" and \"64x\" are the sizes of giants.",
			"\"unlimited\" is one more step, and from there one player can do things the whole server notices."
		).define("biggestSize", "unlimited", value -> isOneOf(BIGGEST, value));
		SMALLEST_SIZE = file.comment(
			"How small players can get by eating red mushrooms.",
			"\"normal\" means nobody shrinks, \"tiny\" is as small as a pixel, \"speck\" is one step smaller, and \"unlimited\" goes on from there."
		).define("smallestSize", "unlimited", value -> isOneOf(SMALLEST, value));
		BURST_OUT = file.comment(
			"Whether players who grow where there is no room break what is in their way.",
			"If false, they have to find a place with enough room first."
		).define("burstOut", true);
		file.pop();

		file.comment(
			"What giants do to the world around them.",
			"The game rule giantStomping turns off both breaking blocks and hurting others, whatever it says here."
		).push("giants");
		BREAK_BLOCKS = file.comment(
			"Whether giants break blocks by walking, landing and punching.",
			"If false, they still dig one block at a time like everyone else."
		).define("breakBlocks", true);
		HURT_OTHERS = file.comment(
			"Who giants hurt by stepping on them, by landing next to them, or by hitting someone else close by.",
			"\"everyone\", \"creatures\" (animals and monsters, but no players) or \"nobody\". They can still hit anyone they aim at."
		).define("hurtOthers", "everyone", value -> isOneOf(VICTIMS, value));
		BLOCKS_PER_TICK = file.comment(
			"About how many blocks giants can break in one tick, of which there are 20 in a second. The rest follows right after.",
			"Lower this if the server lags when giants are around."
		).defineInRange("blocksPerTick", 3000, 100, 20000);
		file.pop();

		file.comment("What tiny players can do, and what can be done to them.").push("tiny");
		FIT_THROUGH_GAPS = file.comment(
			"Whether tiny players fit through fences, iron bars, copper grates and the holes in doors and trapdoors.",
			"If false, these keep them out as they do everyone else."
		).define("fitThroughGaps", true);
		PICK_UP_PLAYERS = file.comment(
			"Whether bigger players can pick up smaller ones, or a toy car with someone in it, and put them on their shoulder.",
			"If false, the smaller ones can still climb up by themselves."
		).define("pickUpPlayers", true);
		file.pop();

		file.push("world");
		LITTLE_HOMES = file.comment(
			"How many of the little homes are built in new parts of the world, in percent. 0 means none.",
			"What is already there stays as it is."
		).defineInRange("littleHomes", 100, 0, 100);
		file.pop();
		SPEC = file.build();
	}

	private ServerConfig() {
	}

	public static void register(FMLJavaModLoadingContext context) {
		context.registerConfig(ModConfig.Type.SERVER, SPEC);
		context.getModEventBus().addListener((ModConfigEvent.Loading event) -> {
			if (event.getConfig().getSpec() == SPEC) {
				Settings.setOnServer(read());
			}
		});
		context.getModEventBus().addListener((ModConfigEvent.Reloading event) -> {
			// Comes from whatever noticed that the file was saved, in the middle of anything.
			MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
			if (event.getConfig().getSpec() == SPEC && server != null) {
				server.execute(() -> {
					if (SPEC.isLoaded()) {
						change(server, read());
					}
				});
			}
		});
		MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> Settings.setOnServer(Settings.DEFAULT));
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
			if (event.getEntity() instanceof ServerPlayer player) {
				Network.sendTo(player, Settings.ofServer());
			}
		});
	}

	private static Settings read() {
		return new Settings(
			Settings.biggest(name(BIGGEST_SIZE)), Settings.smallest(name(SMALLEST_SIZE)), BURST_OUT.get(), BREAK_BLOCKS.get(),
			Settings.Victims.valueOf(HURT_OTHERS.get().toUpperCase(Locale.ROOT)), BLOCKS_PER_TICK.get(), FIT_THROUGH_GAPS.get(), PICK_UP_PLAYERS.get(), LITTLE_HOMES.get()
		);
	}

	private static String name(ConfigValue<String> value) {
		return value.get().toLowerCase(Locale.ROOT);
	}

	private static boolean isOneOf(List<String> names, Object value) {
		return value instanceof String name && names.contains(name.toLowerCase(Locale.ROOT));
	}

	private static void change(MinecraftServer server, Settings settings) {
		Settings before = Settings.ofServer();
		if (settings.equals(before)) {
			return;
		}
		Settings.setOnServer(settings);
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			Network.sendTo(player, settings);
			if (before.breakBlocks() && !settings.breakBlocks()) {
				// Nobody stays behind inside a wall that no longer gives way.
				GiantTravel.stepClear(player);
			}
		}
	}
}
