package shrinkbeyond.dev;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.lang.reflect.Field;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.client.HoopView;
import shrinkbeyond.client.PixelMining;

/**
 * Plays the game by itself to test the mod. Start with -Probot=some/file and add lines to that file while the game runs.
 * Not part of the finished mod.
 */
@Mod.EventBusSubscriber(modid = ShrinkBeyond.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class Robot {
	private static final Minecraft CLIENT = Minecraft.getInstance();

	private static final int PORT = 47391;

	private static Path answers;

	@SubscribeEvent
	public static void start(FMLClientSetupEvent event) {
		String script = System.getProperty("shrinkbeyond.robot");
		if (script != null) {
			answers = Path.of(script + ".log");
			Thread thread = new Thread(() -> follow(Path.of(script)), "Robot");
			thread.setDaemon(true);
			thread.start();
		}
	}

	private static void follow(Path script) {
		int done = 0;
		while (true) {
			try {
				List<String> lines = Files.exists(script) ? Files.readAllLines(script) : List.of();
				while (done < lines.size()) {
					String line = lines.get(done++).trim();
					if (!line.isEmpty()) {
						String result;
						try {
							result = perform(line);
						} catch (Throwable error) {
							result = "ERROR " + error;
							error.printStackTrace();
						}
						Files.writeString(answers, line + " -> " + result + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
					}
				}
				Thread.sleep(50);
			} catch (IOException | InterruptedException error) {
				throw new RuntimeException(error);
			}
		}
	}

	private static String perform(String line) throws Exception {
		if (line.startsWith("/")) {
			MinecraftServer server = CLIENT.getSingleplayerServer();
			server.submit(() -> {
				ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
				server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(4), line.substring(1));
			}).join();
			return "ok";
		}

		String[] words = line.split(" ");
		switch (words[0]) {
			case "world" -> {
				while (!CLIENT.submit(() -> CLIENT.screen instanceof TitleScreen && CLIENT.getOverlay() == null).join()) {
					Thread.sleep(200);
				}
				boolean flat = words[2].equals("flat");
				CLIENT.execute(() -> CLIENT.createWorldOpenFlows().createFreshLevel(
					words[1],
					new LevelSettings(words[1], GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
					new WorldOptions(12345L, true, false),
					registries -> registries.registryOrThrow(Registries.WORLD_PRESET)
						.getOrThrow(flat ? WorldPresets.FLAT : WorldPresets.NORMAL).createWorldDimensions(),
					CLIENT.screen
				));
				while (CLIENT.player == null || CLIENT.screen != null) {
					Thread.sleep(200);
				}
				ticks(40);
			}
			// Lets a second robot on this computer join, for testing with two players.
			case "open" -> {
				while (!CLIENT.submit(() -> CLIENT.screen instanceof TitleScreen && CLIENT.getOverlay() == null).join()) {
					Thread.sleep(200);
				}
				CLIENT.execute(() -> CLIENT.createWorldOpenFlows().openWorld(words[1], () -> {}));
				while (CLIENT.player == null || CLIENT.screen != null) {
					Thread.sleep(200);
				}
				ticks(40);
			}
			case "host" -> {
				MinecraftServer server = CLIENT.getSingleplayerServer();
				server.setUsesAuthentication(false);
				server.getConnection().startTcpServerListener(InetAddress.getByName("127.0.0.1"), PORT);
			}
			case "join" -> {
				while (!CLIENT.submit(() -> CLIENT.screen instanceof TitleScreen && CLIENT.getOverlay() == null).join()) {
					Thread.sleep(200);
				}
				ServerAddress address = new ServerAddress("127.0.0.1", PORT);
				CLIENT.execute(() -> ConnectScreen.startConnecting(
					CLIENT.screen, CLIENT, address, new ServerData("test", address.toString(), ServerData.Type.OTHER), false, null
				));
				while (CLIENT.player == null || CLIENT.screen != null) {
					Thread.sleep(200);
				}
				ticks(40);
			}
			case "wait" -> ticks(Integer.parseInt(words[1]));
			case "look" -> CLIENT.submit(() -> {
				CLIENT.player.setYRot(Float.parseFloat(words[1]));
				CLIENT.player.setXRot(Float.parseFloat(words[2]));
			}).join();
			case "slot" -> CLIENT.submit(() -> CLIENT.player.getInventory().selected = Integer.parseInt(words[1])).join();
			case "tap" -> {
				CLIENT.submit(() -> KeyMapping.click(key(words[1]).getKey())).join();
				ticks(2);
			}
			case "hold" -> {
				CLIENT.submit(() -> {
					grabMouse();
					key(words[1]).setDown(true);
					KeyMapping.click(key(words[1]).getKey());
				}).join();
				ticks(Integer.parseInt(words[2]));
				CLIENT.submit(() -> key(words[1]).setDown(false)).join();
			}
			case "press" -> CLIENT.submit(() -> {
				grabMouse();
				key(words[1]).setDown(true);
				KeyMapping.click(key(words[1]).getKey());
			}).join();
			case "release" -> CLIENT.submit(() -> key(words[1]).setDown(false)).join();
			case "click" -> CLIENT.submit(() -> CLIENT.screen.mouseClicked(Double.parseDouble(words[1]), Double.parseDouble(words[2]), 0)).join();
			case "hud" -> CLIENT.submit(() -> CLIENT.options.hideGui = words[1].equals("off")).join();
			case "camera" ->CLIENT.submit(() -> CLIENT.options.setCameraType(CameraType.valueOf(words[1]))).join();
			case "move" -> {
				CLIENT.submit(() -> CLIENT.gameMode.handleInventoryMouseClick(CLIENT.player.containerMenu.containerId, Integer.parseInt(words[1]), 0, ClickType.valueOf(words[2]), CLIENT.player)).join();
				ticks(4);
			}
			case "recipe" -> {
				CLIENT.submit(() -> CLIENT.gameMode.handlePlaceRecipe(
					CLIENT.player.containerMenu.containerId, CLIENT.level.getRecipeManager().byKey(ResourceLocation.parse(words[1])).orElseThrow(), words.length > 2
				)).join();
				ticks(6);
			}
			case "close" -> CLIENT.submit(() -> CLIENT.setScreen(null)).join();
			case "shot" -> {
				ticks(3);
				CLIENT.submit(() -> {
					try (NativeImage image = Screenshot.takeScreenshot(CLIENT.getMainRenderTarget())) {
						image.writeToFile(answers.resolveSibling(words[1] + ".png"));
					} catch (IOException error) {
						throw new RuntimeException(error);
					}
				}).join();
			}
			// One picture per tick.
			case "film" -> {
				List<NativeImage> images = new ArrayList<>();
				StringBuilder times = new StringBuilder("ms between pictures:");
				long last = Util.getMillis();
				for (int i = 0; i < Integer.parseInt(words[2]); i++) {
					ticks(1);
					CLIENT.submit(() -> images.add(Screenshot.takeScreenshot(CLIENT.getMainRenderTarget()))).join();
					times.append(' ').append(Util.getMillis() - last);
					last = Util.getMillis();
				}
				for (int i = 0; i < images.size(); i++) {
					try (NativeImage image = images.get(i)) {
						image.writeToFile(answers.resolveSibling("%s%02d.png".formatted(words[1], i)));
					}
				}
				return times.toString();
			}
			// Steers to the middle of the hoop, like a player would.
			case "chase" -> {
				for (int i = 0; i < Integer.parseInt(words[1]); i++) {
					CLIENT.submit(Robot::lookAtHoop).join();
					ticks(1);
				}
			}
			case "info" -> {
				return CLIENT.submit(() -> {
					var player = CLIENT.player;
					String hit = CLIENT.hitResult instanceof BlockHitResult block
						? block.getType() + " " + block.getBlockPos().toShortString() + " " + block.getDirection() + " " + CLIENT.level.getBlockState(block.getBlockPos()).getBlock()
						: String.valueOf(CLIENT.hitResult);
					return "at " + player.position() + " moving " + player.getDeltaMovement() + " scale " + player.getScale() + " ground " + player.onGround() + " health " + player.getHealth()
						+ " looking at " + hit + " target " + PixelMining.target(CLIENT) + " items " + items(player)
						+ " screen " + CLIENT.screen + " fps " + CLIENT.getFps();
				}).join();
			}
			case "reload" -> CLIENT.submit(CLIENT::reloadResourcePacks).join().join();
			case "quit" -> CLIENT.execute(CLIENT::stop);
			default -> {
				return "what?";
			}
		}
		return "ok";
	}

	private static String items(Player player) {
		return player.getInventory().items.stream().filter(stack -> !stack.isEmpty()).map(stack -> stack.getCount() + " " + stack.getHoverName().getString()).toList().toString();
	}

	private static void lookAtHoop() {
		try {
			Field hoop = HoopView.class.getDeclaredField("hoop");
			Field age = HoopView.class.getDeclaredField("age");
			hoop.setAccessible(true);
			age.setAccessible(true);
			Object found = hoop.get(null);
			if (found != null) {
				var position = found.getClass().getDeclaredMethod("at", double.class);
				position.setAccessible(true);
				CLIENT.player.lookAt(EntityAnchorArgument.Anchor.EYES, (Vec3) position.invoke(found, age.getInt(null) + 8.0));
			}
		} catch (ReflectiveOperationException error) {
			throw new RuntimeException(error);
		}
	}

	private static void ticks(int ticks) throws InterruptedException {
		// Players start counting again when they change worlds.
		int until = CLIENT.gui.getGuiTicks() + ticks;
		while (CLIENT.gui.getGuiTicks() < until) {
			Thread.sleep(10);
		}
	}

	private static KeyMapping key(String name) {
		return switch (name) {
			case "attack" -> CLIENT.options.keyAttack;
			case "inventory" -> CLIENT.options.keyInventory;
			case "use" -> CLIENT.options.keyUse;
			case "pick" -> CLIENT.options.keyPickItem;
			case "forward" -> CLIENT.options.keyUp;
			case "jump" -> CLIENT.options.keyJump;
			case "sneak" -> CLIENT.options.keyShift;
			case "sprint" -> CLIENT.options.keySprint;
			default -> java.util.Arrays.stream(CLIENT.options.keyMappings).filter(key -> key.getName().equals("key.shrinkbeyond." + name)).findFirst().orElseThrow();
		};
	}

	/** Holding the mouse button only counts when the game has the mouse, which it never gets in the background. */
	private static void grabMouse() {
		try {
			Field grabbed = MouseHandler.class.getDeclaredField("mouseGrabbed");
			grabbed.setAccessible(true);
			grabbed.set(CLIENT.mouseHandler, true);
		} catch (ReflectiveOperationException error) {
			throw new RuntimeException(error);
		}
	}
}
