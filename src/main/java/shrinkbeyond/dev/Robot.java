package shrinkbeyond.dev;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.lang.reflect.Field;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.util.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import shrinkbeyond.interact.Fixtures;
import shrinkbeyond.mixin.client.SoundEngineAccessor;
import shrinkbeyond.mixin.client.SoundManagerAccessor;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.play.TinyItem;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.display.RecipeDisplayId;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import shrinkbeyond.giant.GiantSize;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.client.HoopView;
import shrinkbeyond.giant.SkyBodies;
import shrinkbeyond.client.Titans;
import shrinkbeyond.net.Network;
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

	// A recording that runs while the robot does other things
	private static AtomicBoolean recording;
	private static List<NativeImage> recorded;
	private static StringBuilder recordTimes;
	private static String recordName;
	private static Thread recorder;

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
		// The robot plays in the background, where the game would otherwise pause itself.
		CLIENT.execute(() -> CLIENT.options.pauseOnLostFocus = false);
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
				server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(LevelBasedPermissionSet.OWNER), line.substring(1));
			}).join();
			return "ok";
		}

		String[] words = line.split(" ");
		switch (words[0]) {
			case "world" -> {
				while (!CLIENT.submit(() -> CLIENT.gui.screen() instanceof TitleScreen && CLIENT.gui.overlay() == null).join()) {
					Thread.sleep(200);
				}
				boolean flat = words[2].equals("flat");
				CLIENT.execute(() -> CLIENT.createWorldOpenFlows().createFreshLevel(
					words[1],
					new LevelSettings(words[1], GameType.SURVIVAL, new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT),
					new WorldOptions(12345L, true, false),
					registries -> registries.lookupOrThrow(Registries.WORLD_PRESET)
						.getOrThrow(flat ? WorldPresets.FLAT : WorldPresets.NORMAL).value().createWorldDimensions(),
					CLIENT.gui.screen()
				));
				while (CLIENT.player == null || CLIENT.gui.screen() != null) {
					Thread.sleep(200);
				}
				ticks(40);
			}
			// Lets a second robot on this computer join, for testing with two players.
			case "open" -> {
				while (!CLIENT.submit(() -> CLIENT.gui.screen() instanceof TitleScreen && CLIENT.gui.overlay() == null).join()) {
					Thread.sleep(200);
				}
				CLIENT.execute(() -> CLIENT.createWorldOpenFlows().openWorld(words[1], () -> {}));
				while (CLIENT.player == null || CLIENT.gui.screen() != null) {
					if (CLIENT.gui.screen() instanceof DeathScreen) {
						CLIENT.submit(() -> CLIENT.player.respawn()).join();
					}
					// A world from an older version asks before and after it is brought over. Its first button goes on.
					CLIENT.submit(() -> {
						Screen screen = CLIENT.gui.screen();
						if (screen instanceof BackupConfirmScreen || screen instanceof ConfirmScreen) {
							for (GuiEventListener child : screen.children()) {
								if (child instanceof Button button && button.active) {
									button.onPress(new MouseButtonInfo(0, 0));
									break;
								}
							}
						}
					}).join();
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
				while (!CLIENT.submit(() -> CLIENT.gui.screen() instanceof TitleScreen && CLIENT.gui.overlay() == null).join()) {
					Thread.sleep(200);
				}
				ServerAddress address = ServerAddress.parseString("127.0.0.1:" + PORT);
				CLIENT.execute(() -> ConnectScreen.startConnecting(
					CLIENT.gui.screen(), CLIENT, address, new ServerData("test", address.toString(), ServerData.Type.OTHER), false, null
				));
				while (CLIENT.player == null || CLIENT.gui.screen() != null) {
					Thread.sleep(200);
				}
				ticks(40);
			}
			case "wait" -> ticks(Integer.parseInt(words[1]));
			case "look" -> CLIENT.submit(() -> {
				CLIENT.player.setYRot(Float.parseFloat(words[1]));
				CLIENT.player.setXRot(Float.parseFloat(words[2]));
			}).join();
			case "slot" -> CLIENT.submit(() -> CLIENT.player.getInventory().setSelectedSlot(Integer.parseInt(words[1]))).join();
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
			case "click" -> CLIENT.submit(() -> CLIENT.gui.screen().mouseClicked(new MouseButtonEvent(Double.parseDouble(words[1]), Double.parseDouble(words[2]), new MouseButtonInfo(1, 0)), false)).join();
			case "fov" -> CLIENT.submit(() -> CLIENT.options.fov().set(Integer.parseInt(words[1]))).join();
			case "improved" -> CLIENT.submit(() -> CLIENT.options.improvedTransparency().set(words[1].equals("on"))).join();
			case "fog" -> CLIENT.submit(() -> CLIENT.options.improvedFog().set(words[1].equals("on"))).join();
			case "chunks" -> CLIENT.submit(() -> CLIENT.options.renderDistance().set(Integer.parseInt(words[1]))).join();
			case "hud" -> CLIENT.submit(() -> hideHud(words[1].equals("off"))).join();
			// Takes pictures at half size until "stop", while the commands in between are carried out.
			case "record" -> {
				AtomicBoolean running = recording = new AtomicBoolean(true);
				List<NativeImage> images = recorded = new ArrayList<>();
				StringBuilder times = recordTimes = new StringBuilder("ms between pictures:");
				recordName = words[1];
				recorder = new Thread(() -> {
					long last = Util.getMillis();
					try {
						while (running.get() && images.size() < 500) {
							ticks(1);
							images.add(picture(2));
							times.append(' ').append(Util.getMillis() - last);
							last = Util.getMillis();
						}
					} catch (InterruptedException error) {
						throw new RuntimeException(error);
					}
				}, "Recorder");
				recorder.setDaemon(true);
				recorder.start();
			}
			case "stop" -> {
				recording.set(false);
				recorder.join();
				for (int i = 0; i < recorded.size(); i++) {
					try (NativeImage image = recorded.get(i)) {
						image.writeToFile(answers.resolveSibling("%s%03d.png".formatted(recordName, i)));
					}
				}
				return recordTimes.toString();
			}
			// Turns the head smoothly instead of all at once.
			case "pan" -> {
				float yaw0 = CLIENT.player.getYRot();
				float pitch0 = CLIENT.player.getXRot();
				float yaw1 = Float.parseFloat(words[1]);
				float pitch1 = Float.parseFloat(words[2]);
				int steps = Integer.parseInt(words[3]);
				for (int i = 1; i <= steps; i++) {
					float t = (float) i / steps;
					float eased = t * t * (3 - 2 * t);
					CLIENT.submit(() -> {
						CLIENT.player.setYRot(yaw0 + (yaw1 - yaw0) * eased);
						CLIENT.player.setXRot(pitch0 + (pitch1 - pitch0) * eased);
					}).join();
					ticks(1);
				}
			}
			// Digs a box of pixels out of the lever, door, rail or the like at a block: three numbers for the block, then
			// the corners of the box in pixels within it.
			case "cut" -> {
				MinecraftServer server = CLIENT.getSingleplayerServer();
				return server.submit(() -> {
					ServerLevel level = server.getPlayerList().getPlayers().getFirst().level();
					int[] at = Arrays.stream(words, 1, 10).mapToInt(Integer::parseInt).toArray();
					BlockPos pos = new BlockPos(at[0], at[1], at[2]);
					int dug = 0;
					for (int x = at[3]; x < at[6]; x++) {
						for (int y = at[4]; y < at[7]; y++) {
							for (int z = at[5]; z < at[8]; z++) {
								if (Fixtures.is(level.getBlockState(pos))) {
									dug += Fixtures.dig(level, new PixelRegion(pos, PixelGrid.index(x, y, z), 1), null).size();
								}
							}
						}
					}
					return "dug " + dug;
				}).join();
			}
			// Fills a box of pixels with little blocks, to set up a scene. Positions count pixels.
			case "pixfill" -> {
				MinecraftServer server = CLIENT.getSingleplayerServer();
				String spec = words[7];
				return server.submit(() -> {
					ServerLevel level = server.getPlayerList().getPlayers().getFirst().level();
					BlockState state;
					try {
						state = BlockStateParser.parseForBlock(level.holderLookup(Registries.BLOCK), spec, false).blockState();
					} catch (Exception error) {
						throw new RuntimeException(error);
					}
					PixelLevel pixels = new PixelLevel(level);
					BlockPos from = new BlockPos(Integer.parseInt(words[1]), Integer.parseInt(words[2]), Integer.parseInt(words[3]));
					BlockPos to = new BlockPos(Integer.parseInt(words[4]), Integer.parseInt(words[5]), Integer.parseInt(words[6]));
					for (BlockPos at : BlockPos.betweenClosed(from, to)) {
						pixels.set(at, Pixel.built(state));
					}
					pixels.updateNeighbours();
					return pixels.write() ? "ok" : "does not fit";
				}).join();
			}
			// Gives tiny items, like the ones a tiny player digs up.
			case "tiny" -> {
				MinecraftServer server = CLIENT.getSingleplayerServer();
				server.submit(() -> {
					ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
					player.getInventory().add(TinyItem.shrink(new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(words[1])), Integer.parseInt(words[2]))));
				}).join();
			}
			case "camera" ->CLIENT.submit(() -> CLIENT.options.setCameraType(CameraType.valueOf(words[1]))).join();
			case "move" -> {
				CLIENT.submit(() -> CLIENT.gameMode.handleContainerInput(CLIENT.player.containerMenu.containerId, Integer.parseInt(words[1]), 0, ContainerInput.valueOf(words[2]), CLIENT.player)).join();
				ticks(4);
			}
			case "recipe" -> {
				CLIENT.submit(() -> CLIENT.gameMode.handlePlaceRecipe(CLIENT.player.containerMenu.containerId, recipe(words[1]), words.length > 2)).join();
				ticks(6);
			}
			case "respawn" -> CLIENT.submit(() -> CLIENT.player.respawn()).join();
			case "close" -> CLIENT.submit(() -> CLIENT.gui.setScreen(null)).join();
			// Shows what a second player would see of one of the biggest giants far away: x y z yaw state.
			case "titan" -> CLIENT.submit(() -> Titans.update(new Network.Titan(
				java.util.UUID.nameUUIDFromBytes("titan".getBytes()), Double.parseDouble(words[1]), Double.parseDouble(words[2]), Double.parseDouble(words[3]),
				Float.parseFloat(words[4]), 64.0F, Integer.parseInt(words[5])
			))).join();
			case "shot" -> {
				ticks(3);
				try (NativeImage image = picture(1)) {
					image.writeToFile(answers.resolveSibling(words[1] + ".png"));
				}
			}
			// One picture per tick.
			case "film" -> {
				List<NativeImage> images = new ArrayList<>();
				StringBuilder times = new StringBuilder("ms between pictures:");
				long last = Util.getMillis();
				for (int i = 0; i < Integer.parseInt(words[2]); i++) {
					ticks(1);
					images.add(picture(1));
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
						+ " rain " + CLIENT.level.getRainLevel(1.0F) + " screen " + CLIENT.gui.screen() + " fps " + CLIENT.getFps()
						+ " camera " + CLIENT.gameRenderer.mainCamera().position() + " chunks " + CLIENT.level.getChunkSource().gatherStats();
				}).join();
			}
			case "reload" -> CLIENT.submit(CLIENT::reloadResourcePacks).join().join();
			// Knocks the sun or the moon out of the sky, or puts both back the way a black hole does.
			case "gone" -> {
				MinecraftServer server = CLIENT.getSingleplayerServer();
				server.submit(() -> {
					ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
					for (int i = 0; i < 3; i++) {
						SkyBodies.loosen(player, words[1].equals("sun"), player.position().add(0.0, 40.0, 0.0));
					}
				}).join();
			}
			case "bringback" -> CLIENT.getSingleplayerServer().submit(() -> SkyBodies.bringBack(CLIENT.getSingleplayerServer())).join();
			// Makes a player a giant, or normal again: size <name> <scale>.
			case "size" -> {
				MinecraftServer server = CLIENT.getSingleplayerServer();
				server.submit(() -> GiantSize.setScale(server.getPlayerList().getPlayerByName(words[1]), Double.parseDouble(words[2]))).join();
			}
			// Where a player or the nearest of a kind of creature is on each of the next ticks: track <name> <ticks>.
			case "track" -> {
				MinecraftServer server = CLIENT.getSingleplayerServer();
				StringBuilder way = new StringBuilder();
				for (int i = 0; i < Integer.parseInt(words[2]); i++) {
					way.append(server.submit(() -> {
						ServerPlayer player = server.getPlayerList().getPlayerByName(words[1]);
						return "(%.2f %.2f %.2f hp %.0f%s) ".formatted(player.getX(), player.getY(), player.getZ(), player.getHealth(),
							player.getVehicle() == null ? "" : " on " + player.getVehicle().getName().getString());
					}).join());
					ticks(1);
				}
				return way.toString();
			}
			// Writes down what this player hears from now on, with how high and how loud.
			case "listen" -> CLIENT.submit(() -> PlaySoundEvent.BUS.addListener(event -> {
				SoundInstance sound = event.getSound();
				if (sound != null) {
					try {
						Files.writeString(answers.resolveSibling("sounds.log"), "%s pitch %s\n".formatted(sound.getIdentifier(), pitch(sound)),
							StandardOpenOption.CREATE, StandardOpenOption.APPEND);
					} catch (IOException error) {
						throw new RuntimeException(error);
					}
				}
			})).join();
			// What can be heard right now and goes on until something ends it.
			case "playing" -> {
				return CLIENT.submit(() -> {
					SoundEngineAccessor engine = (SoundEngineAccessor) ((SoundManagerAccessor) CLIENT.getSoundManager()).shrinkbeyond$engine();
					return engine.shrinkbeyond$playing().keySet().stream().map(sound -> sound.getIdentifier() + (sound.isLooping() ? " goes on" : "")).sorted().toList().toString();
				}).join();
			}
			case "quit" -> CLIENT.execute(CLIENT::stop);
			default -> {
				return "what?";
			}
		}
		return "ok";
	}

	/** A sound only knows its pitch once the game has picked which recording to play. */
	private static String pitch(SoundInstance sound) {
		try {
			sound.resolveAndSelectSound(CLIENT.getSoundManager());
			return "%.2f".formatted(sound.getPitch());
		} catch (RuntimeException error) {
			return "?";
		}
	}

	private static String items(Player player) {
		return player.getInventory().getNonEquipmentItems().stream().filter(stack -> !stack.isEmpty()).map(stack -> stack.getCount() + " " + stack.getHoverName().getString()).toList().toString();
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

	/** What is on the screen, at full size or a fraction of it. The graphics card hands it over a little later. */
	private static NativeImage picture(int fraction) {
		CompletableFuture<NativeImage> picture = new CompletableFuture<>();
		CLIENT.execute(() -> Screenshot.takeScreenshot(CLIENT.gameRenderer.mainRenderTarget(), fraction, picture::complete));
		return picture.join();
	}

	private static void hideHud(boolean hidden) {
		if (CLIENT.gui.hud.isHidden() != hidden) {
			CLIENT.gui.hud.toggle();
		}
	}

	/** The first recipe in the recipe book that makes this. */
	private static RecipeDisplayId recipe(String item) {
		Item wanted = BuiltInRegistries.ITEM.getValue(Identifier.parse(item));
		return CLIENT.player.getRecipeBook().getCollections().stream().flatMap(group -> group.getRecipes().stream())
			.filter(entry -> entry.resultItems(SlotDisplayContext.fromLevel(CLIENT.level)).stream().anyMatch(stack -> stack.is(wanted)))
			.findFirst().orElseThrow().id();
	}

	private static void ticks(int ticks) throws InterruptedException {
		// Players start counting again when they change worlds.
		int until = CLIENT.gui.hud.getGuiTicks() + ticks;
		while (CLIENT.gui.hud.getGuiTicks() < until) {
			// Something outside the game can open the pause menu, and then time stands still for ever.
			if (CLIENT.gui.screen() instanceof PauseScreen) {
				CLIENT.execute(() -> CLIENT.gui.setScreen(null));
			}
			Thread.sleep(10);
		}
	}

	private static KeyMapping key(String name) {
		return switch (name) {
			case "attack" -> CLIENT.options.keyAttack;
			case "inventory" -> CLIENT.options.keyInventory;
			case "drop" -> CLIENT.options.keyDrop;
			case "use" -> CLIENT.options.keyUse;
			case "pick" -> CLIENT.options.keyPickItem;
			case "forward" -> CLIENT.options.keyUp;
			case "back" -> CLIENT.options.keyDown;
			case "left" -> CLIENT.options.keyLeft;
			case "right" -> CLIENT.options.keyRight;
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
