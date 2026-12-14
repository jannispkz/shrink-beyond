package shrinkbeyond.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.nio.FloatBuffer;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.color.block.BlockTintSources;
import net.minecraft.client.gui.screens.inventory.BlastFurnaceScreen;
import net.minecraft.client.gui.screens.inventory.BrewingStandScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.DispenserScreen;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.client.gui.screens.inventory.FurnaceScreen;
import net.minecraft.client.gui.screens.inventory.HopperScreen;
import net.minecraft.client.gui.screens.inventory.SmokerScreen;
import net.minecraft.client.gui.screens.inventory.StonecutterScreen;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.event.AddGuiOverlayLayersEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ComputeFovModifierEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderHighlightEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import org.lwjgl.sdl.SDLMouse;
import org.lwjgl.system.MemoryStack;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.depth.DepthBlocks;
import shrinkbeyond.interact.Fixtures;
import shrinkbeyond.interact.Shells;
import shrinkbeyond.net.Network;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.Brush;
import shrinkbeyond.play.DugBlock;
import shrinkbeyond.play.LittleContainer;
import shrinkbeyond.play.LittleStations;
import shrinkbeyond.play.TinyFurnace;

public final class ShrinkBeyondClient {
	private static final KeyMapping.Category KEYS = KeyMapping.Category.register(ShrinkBeyond.id("main"));
	private static final KeyMapping SIZE_KEY = key("size", InputConstants.KEY_R);
	/** With Ctrl, as a common map mod has Z to itself. */
	private static final KeyMapping UNDO_KEY = new KeyMapping(
		"key.shrinkbeyond.undo", KeyConflictContext.IN_GAME, KeyModifier.CONTROL, InputConstants.Type.KEYBOARD, InputConstants.KEY_Z, KEYS, 0
	);
	private static boolean undoing;

	private ShrinkBeyondClient() {
	}

	static KeyMapping key(String name, int key) {
		return new KeyMapping("key.shrinkbeyond." + name, key, KEYS);
	}

	public static void register(BusGroup group) {
		ClientObjects.register(group);
		ExtraModels.register();
		DepthEffects.register();
		TravelView.register();
		LivingView.register();
		GiantClient.register();
		OrbitView.register();
		BlackHoleView.register();
		Titans.register();
		MicrobeModels.register();
		ToyCarRenderer.register();
		LittleRenderers.register();
		HangingRenderers.register();
		FallingPixelsRenderer.register();
		RoomView.register();
		CloseUp.register();
		ButtonView.register();
		RegisterKeyMappingsEvent.BUS.addListener(event -> {
			event.register(SIZE_KEY);
			event.register(UNDO_KEY);
			event.register(HipKeys.LEFT);
			event.register(HipKeys.RIGHT);
		});
		AddGuiOverlayLayersEvent.BUS.addListener(event -> {
			event.getLayeredDraw().add(ShrinkBeyond.id("trophies"), TrophyShelf::draw);
		});
		ClientObjects.screen(TinyFurnace.MENU, FurnaceScreen::new);
		ClientObjects.screen(TinyFurnace.SMOKER_MENU, SmokerScreen::new);
		ClientObjects.screen(TinyFurnace.BLAST_MENU, BlastFurnaceScreen::new);
		ClientObjects.screen(LittleStations.SMITHING_MENU, TinySmithingScreen::new);
		ClientObjects.screen(LittleStations.STONECUTTER_MENU, StonecutterScreen::new);
		ClientObjects.screen(LittleStations.ENCHANTING_MENU, EnchantmentScreen::new);
		ClientObjects.screen(LittleStations.BREWING_MENU, BrewingStandScreen::new);
		ClientObjects.screen(LittleContainer.DISPENSER_MENU, DispenserScreen::new);
		ClientObjects.screen(LittleContainer.HOPPER_MENU, HopperScreen::new);
		ClientObjects.screen(LittleContainer.CHEST_MENU, ContainerScreen::new);
		ClientObjects.screen(LittleContainer.DOUBLE_CHEST_MENU, ContainerScreen::new);
		ClientObjects.block(Pixels.BLOCK_ENTITY, LittleEntityBlocks::new);
		RegisterColorHandlersEvent.Block.BUS.addListener(event -> {
			event.register(List.of(BlockTintSources.foliage()), DepthBlocks.LEAF.get());
			event.register(List.of(BlockTintSources.grass()), DepthBlocks.GRASS.get());
			event.register(List.of(rainbow(0.011F, 0.75F)), DepthBlocks.STRING.get());
			event.register(List.of(rainbow(0.006F, 0.16F)), DepthBlocks.FOAM.get());
		});
		ModelEvent.ModifyBakingResult.BUS.addListener(event -> {
			Map<BlockState, BlockStateModel> models = event.getResults().blockStateModels();
			models.replaceAll((state, model) -> change(models, state, model));
			event.getResults().itemStackModels().computeIfPresent(DugBlock.ITEM.getId(), (id, model) -> new DugModel(model));
		});
		InputEvent.InteractionKeyMappingTriggered.Attack.BUS.addListener(event -> {
			if (PixelMining.onAttack(Minecraft.getInstance())) {
				event.setSwingHand(false);
				return true;
			}
			return false;
		});
		InputEvent.InteractionKeyMappingTriggered.PickBlock.BUS.addListener((Predicate<InputEvent.InteractionKeyMappingTriggered.PickBlock>) event -> PixelMining.onPick(Minecraft.getInstance()));
		ClientPlayerNetworkEvent.LoggingIn.BUS.addListener(event -> Brush.forgetOnClient());
		ComputeFovModifierEvent.BUS.addListener(HipKeys::zoom);
		RenderHandEvent.BUS.addListener(event -> HoopView.hidesHand() || BlackHoleView.isPulling());
		RenderHighlightEvent.Block.BUS.addListener(PixelOutline::draw);
		TickEvent.ClientTickEvent.Post.BUS.addListener(event -> {
			Minecraft client = Minecraft.getInstance();
			handleKeys(client);
			HipKeys.tick(client);
			HoopView.tick(client);
			TinyParticles.tick(client);
			TravelView.tick(client);
		});
	}

	/** The model a block gets from us instead of its own. */
	private static BlockStateModel change(Map<BlockState, BlockStateModel> models, BlockState state, BlockStateModel model) {
		if (state.is(Pixels.BLOCK.get())) {
			return new PixelModel(model);
		}
		if (Shells.isSign(state)) {
			return new SignModel(model);
		}
		// Thick first, so that holes are cut into the thick one.
		BlockStateModel thick = ThickModel.of(state, model);
		ExtraModels cage = Cages.of(state);
		BlockStateModel detailed = cage != null ? models.get(cage.state()) : ThickModel.closeUp(state, model);
		if (detailed != null) {
			return new CloseUp.Model(thick, detailed);
		}
		return Fixtures.is(state) ? new FixtureModel(thick) : thick;
	}

	/** Slowly changes from one spot to the next. */
	private static BlockTintSource rainbow(float speed, float strength) {
		return new BlockTintSource() {
			@Override
			public int color(BlockState state) {
				return Mth.hsvToRgb(0.8F, strength, 1.0F);
			}

			@Override
			public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
				return Mth.hsvToRgb(Mth.positiveModulo((pos.getX() + pos.getY() + pos.getZ()) * speed, 1.0F), strength, 1.0F);
			}
		};
	}

	private static void handleKeys(Minecraft client) {
		while (SIZE_KEY.consumeClick()) {
			int size = Brush.next(Brush.of(client.player));
			Brush.set(client.player, size);
			Network.sendToServer(new Network.BrushSize(size));
			int dig = Brush.forDigging(client.player);
			client.player.sendOverlayMessage(dig == size ? Component.translatable("message.shrinkbeyond.size", size) : Component.translatable("message.shrinkbeyond.size_limited", size, dig));
		}
		boolean undo = false;
		while (UNDO_KEY.consumeClick()) {
			undo = true;
		}
		// A key that is held down clicks on and on, and would take a whole build apart.
		if (undo && !undoing) {
			Network.sendToServer(new Network.Undo());
		}
		undoing = isHeld(UNDO_KEY);
	}

	/** Whether the key itself is down. The game never notices that a key with Ctrl was let go of when Ctrl went first. */
	private static boolean isHeld(KeyMapping mapping) {
		InputConstants.Key key = mapping.getKey();
		if (mapping.isUnbound()) {
			return false;
		}
		if (key.getType() == InputConstants.Type.KEYBOARD) {
			return InputConstants.isKeyDown(key.getValue());
		}
		try (MemoryStack stack = MemoryStack.stackPush()) {
			FloatBuffer x = stack.mallocFloat(1);
			FloatBuffer y = stack.mallocFloat(1);
			return (SDLMouse.SDL_GetMouseState(x, y) >> key.getValue() - 1 & 1) != 0;
		}
	}
}
