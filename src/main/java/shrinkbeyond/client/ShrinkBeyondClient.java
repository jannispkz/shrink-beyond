package shrinkbeyond.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.DispenserScreen;
import net.minecraft.client.gui.screens.inventory.BlastFurnaceScreen;
import net.minecraft.client.gui.screens.inventory.BrewingStandScreen;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.client.gui.screens.inventory.FurnaceScreen;
import net.minecraft.client.gui.screens.inventory.SmokerScreen;
import net.minecraft.client.gui.screens.inventory.StonecutterScreen;
import net.minecraft.client.gui.screens.inventory.HopperScreen;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.util.Mth;
import net.minecraft.world.level.FoliageColor;
import net.minecraft.world.level.GrassColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.AddGuiOverlayLayersEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderHighlightEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.lwjgl.glfw.GLFW;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.depth.DepthBlocks;
import shrinkbeyond.interact.Fixtures;
import shrinkbeyond.net.Network;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.DugBlock;
import shrinkbeyond.play.Brush;
import shrinkbeyond.play.LittleContainer;
import shrinkbeyond.play.LittleStations;
import shrinkbeyond.play.TinyFurnace;
import shrinkbeyond.play.TinyItem;

public final class ShrinkBeyondClient {
	private static final KeyMapping SIZE_KEY = key("size", GLFW.GLFW_KEY_R);
	/** With Ctrl, as a common map mod has Z to itself. */
	private static final KeyMapping UNDO_KEY = new KeyMapping(
		"key.shrinkbeyond.undo", KeyConflictContext.IN_GAME, KeyModifier.CONTROL, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, "key.categories.shrinkbeyond"
	);
	private static boolean undoing;

	private ShrinkBeyondClient() {
	}

	static KeyMapping key(String name, int key) {
		return new KeyMapping("key.shrinkbeyond." + name, key, "key.categories.shrinkbeyond");
	}

	public static void register(IEventBus modBus) {
		DepthEffects.register(modBus);
		TravelView.register();
		LivingView.register(modBus);
		GiantClient.register();
		OrbitView.register(modBus);
		Titans.register();
		MicrobeModels.register(modBus);
		ToyCarRenderer.register(modBus);
		LittleRenderers.register(modBus);
		TinyTravelView.register(modBus);
		HangingRenderers.register(modBus);
		RoomView.register(modBus);
		CloseUp.register();
		Cages.register(modBus);
		ButtonView.register(modBus);
		modBus.addListener((RegisterKeyMappingsEvent event) -> {
			event.register(SIZE_KEY);
			event.register(UNDO_KEY);
			event.register(HipKeys.LEFT);
			event.register(HipKeys.RIGHT);
		});
		modBus.addListener((AddGuiOverlayLayersEvent event) -> {
			event.getLayeredDraw().add(ShrinkBeyond.id("trophies"), TrophyShelf::draw);
		});
		modBus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() -> {
			MenuScreens.register(TinyFurnace.MENU.get(), FurnaceScreen::new);
			MenuScreens.register(TinyFurnace.SMOKER_MENU.get(), SmokerScreen::new);
			MenuScreens.register(TinyFurnace.BLAST_MENU.get(), BlastFurnaceScreen::new);
			MenuScreens.register(LittleStations.SMITHING_MENU.get(), TinySmithingScreen::new);
			MenuScreens.register(LittleStations.STONECUTTER_MENU.get(), StonecutterScreen::new);
			MenuScreens.register(LittleStations.ENCHANTING_MENU.get(), EnchantmentScreen::new);
			MenuScreens.register(LittleStations.BREWING_MENU.get(), BrewingStandScreen::new);
			MenuScreens.register(LittleContainer.DISPENSER_MENU.get(), DispenserScreen::new);
			MenuScreens.register(LittleContainer.HOPPER_MENU.get(), HopperScreen::new);
			MenuScreens.register(LittleContainer.CHEST_MENU.get(), ContainerScreen::new);
			MenuScreens.register(LittleContainer.DOUBLE_CHEST_MENU.get(), ContainerScreen::new);
			// A tiny shield is raised like a normal one. The game only looks for the very thing in the hand.
			ItemProperties.register(Items.SHIELD, ResourceLocation.withDefaultNamespace("blocking"), (stack, level, holder, seed) ->
				holder != null && holder.isUsingItem() && (holder.getUseItem() == stack || TinyItem.grow(holder.getUseItem()).is(Items.SHIELD)) ? 1.0F : 0.0F);
			// Likewise the strokes of a tiny brush.
			ItemProperties.register(Items.BRUSH, ResourceLocation.withDefaultNamespace("brushing"), (stack, level, holder, seed) ->
				holder != null && (holder.getUseItem() == stack || TinyItem.grow(holder.getUseItem()).is(Items.BRUSH))
					? holder.getUseItemRemainingTicks() % 10 / 10.0F : 0.0F);
		}));
		modBus.addListener((EntityRenderersEvent.RegisterRenderers event) ->
			event.registerBlockEntityRenderer(Pixels.BLOCK_ENTITY.get(), LittleEntityBlocks::new));
		TurfModels.register(modBus);
		FallingPixelsRenderer.register(modBus);
		modBus.addListener((RegisterColorHandlersEvent.Block event) -> event.register(
			(state, level, pos, layer) -> level == null || pos == null ? FoliageColor.getDefaultColor() : BiomeColors.getAverageFoliageColor(level, pos),
			DepthBlocks.LEAF.get()
		));
		modBus.addListener((RegisterColorHandlersEvent.Block event) -> {
			event.register((state, level, pos, layer) -> level == null || pos == null ? GrassColor.getDefaultColor() : BiomeColors.getAverageGrassColor(level, pos), DepthBlocks.GRASS.get());
			event.register((state, level, pos, layer) -> rainbow(pos, 0.011F, 0.75F), DepthBlocks.STRING.get());
			event.register((state, level, pos, layer) -> rainbow(pos, 0.006F, 0.16F), DepthBlocks.FOAM.get());
		});
		modBus.addListener((RegisterColorHandlersEvent.Item event) -> event.register((stack, layer) -> FoliageColor.getDefaultColor() | 0xFF000000, DepthBlocks.LEAF.get()));
		modBus.addListener((ModelEvent.ModifyBakingResult event) -> {
			for (BlockState state : Pixels.BLOCK.get().getStateDefinition().getPossibleStates()) {
				ModelResourceLocation location = BlockModelShaper.stateToModelLocation(state);
				event.getModels().put(location, new PixelModel(event.getModels().get(location)));
			}
			for (Block block : BuiltInRegistries.BLOCK) {
				for (BlockState state : block.getStateDefinition().getPossibleStates()) {
					ModelResourceLocation location = BlockModelShaper.stateToModelLocation(state);
					// Thick first, so that holes are cut into the thick one.
					event.getModels().computeIfPresent(location, (key, model) -> {
						BakedModel thick = ThickModel.of(state, model);
						ModelResourceLocation cage = Cages.of(state);
						BakedModel detailed = cage != null ? event.getModels().get(cage) : ThickModel.closeUp(state, model);
						if (detailed != null) {
							return new CloseUp.Model(thick, detailed);
						}
						return Fixtures.is(state) ? new FixtureModel(thick) : thick;
					});
				}
			}
			ModelResourceLocation dug = ModelResourceLocation.inventory(DugBlock.ITEM.getId());
			event.getModels().put(dug, new DugModel(event.getModels().get(dug)));
		});
		MinecraftForge.EVENT_BUS.addListener((InputEvent.InteractionKeyMappingTriggered event) -> {
			if (event.isAttack() && PixelMining.onAttack(Minecraft.getInstance()) || event.isPickBlock() && PixelMining.onPick(Minecraft.getInstance())) {
				event.setCanceled(true);
				event.setSwingHand(false);
			}
		});
		MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn event) -> Brush.forgetOnClient());
		MinecraftForge.EVENT_BUS.addListener(HipKeys::zoom);
		MinecraftForge.EVENT_BUS.addListener((RenderLevelStageEvent event) -> {
			if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
				TravelView.drawSky(new Matrix4f().rotation(event.getCamera().rotation().conjugate(new Quaternionf())));
				PixelShader.prepare(event.getCamera(), DepthEffects.isInGap(), DepthEffects.haze(event.getCamera()));
			}
		});
		MinecraftForge.EVENT_BUS.addListener((RenderHandEvent event) -> {
			if (HoopView.hidesHand() || BlackHoleView.isPulling()) {
				event.setCanceled(true);
			}
		});
		MinecraftForge.EVENT_BUS.addListener((RenderHighlightEvent.Block event) -> PixelOutline.draw(event));
		MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent.Post event) -> {
			Minecraft client = Minecraft.getInstance();
			handleKeys(client);
			HipKeys.tick(client);
			HoopView.tick(client);
			TinyParticles.tick(client);
			TravelView.tick(client);
		});
	}

	/** Slowly changes from one spot to the next. */
	private static int rainbow(@Nullable BlockPos pos, float speed, float strength) {
		return Mth.hsvToRgb(pos == null ? 0.8F : Mth.positiveModulo((pos.getX() + pos.getY() + pos.getZ()) * speed, 1.0F), strength, 1.0F);
	}

	private static void handleKeys(Minecraft client) {
		while (SIZE_KEY.consumeClick()) {
			int size = Brush.next(Brush.of(client.player));
			Brush.set(client.player, size);
			Network.sendToServer(new Network.BrushSize(size));
			int dig = Brush.forDigging(client.player);
			client.player.displayClientMessage(
				dig == size ? Component.translatable("message.shrinkbeyond.size", size) : Component.translatable("message.shrinkbeyond.size_limited", size, dig), true
			);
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
		long window = Minecraft.getInstance().getWindow().getWindow();
		if (mapping.isUnbound()) {
			return false;
		}
		return switch (key.getType()) {
			case KEYSYM -> InputConstants.isKeyDown(window, key.getValue());
			case MOUSE -> GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS;
			case SCANCODE -> mapping.isDown();
		};
	}
}
