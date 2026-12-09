package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraftforge.client.event.AddGuiOverlayLayersEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.gui.overlay.ForgeLayeredDraw;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.interact.Hideouts;
import shrinkbeyond.interact.InnerLadder;
import shrinkbeyond.size.TinySize;

/** What hiding looks like, and the little ladders inside cauldrons and such. */
public final class HideoutView {
	private static final int DARK = 0xFF0B0705;
	private static final int CRACK = 0xFF3A2814;

	private HideoutView() {
	}

	public static void register(IEventBus modBus) {
		modBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
			event.registerEntityRenderer(Hideouts.HIDEOUT.get(), NoopRenderer::new);
			event.registerEntityRenderer(Hideouts.LADDER.get(), Ladder::new);
		});
		// Under the hotbar, the chat and everything else you still want to see in there.
		modBus.addListener((AddGuiOverlayLayersEvent event) -> event.getLayeredDraw().addAbove(
			ForgeLayeredDraw.PRE_SLEEP_STACK, ShrinkBeyond.id("hideout"), ForgeLayeredDraw.CAMERA_OVERLAY, HideoutView::drawInside
		));
		MinecraftForge.EVENT_BUS.addListener((RenderPlayerEvent.Pre event) -> {
			if (Hideouts.isHidden(event.getEntity())) {
				event.setCanceled(true);
			}
		});
		MinecraftForge.EVENT_BUS.addListener((RenderHandEvent event) -> {
			if (isHidden()) {
				event.setCanceled(true);
			}
		});
		MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGH, (InputEvent.InteractionKeyMappingTriggered event) -> {
			if ((event.isAttack() || event.isPickBlock()) && isHidden()) {
				event.setCanceled(true);
				event.setSwingHand(false);
			}
		});
		InnerLadder.canPointAt = () -> {
			LocalPlayer player = Minecraft.getInstance().player;
			return player != null && TinySize.isTiny(player);
		};
	}

	private static boolean isHidden() {
		LocalPlayer player = Minecraft.getInstance().player;
		return player != null && Hideouts.isHidden(player);
	}

	/** It is dark inside, apart from the crack under the lid. */
	private static void drawInside(GuiGraphics graphics, DeltaTracker time) {
		if (isHidden()) {
			int width = graphics.guiWidth();
			int height = graphics.guiHeight();
			graphics.fill(0, 0, width, height, DARK);
			graphics.fill(width / 5, height / 3, width * 4 / 5, height / 3 + 1, CRACK);
		}
	}

	private static final class Ladder extends EntityRenderer<InnerLadder> {
		private final BlockRenderDispatcher blocks;

		Ladder(EntityRendererProvider.Context context) {
			super(context);
			this.blocks = context.getBlockRenderDispatcher();
		}

		@Override
		public void render(InnerLadder ladder, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
			pose.pushPose();
			pose.translate(-1.0F / 32.0F, 0.0F, -1.0F / 32.0F);
			pose.scale(1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);
			this.blocks.renderSingleBlock(
				Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, ladder.facing()),
				pose, buffers, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null
			);
			pose.popPose();
		}

		@Override
		public ResourceLocation getTextureLocation(InnerLadder ladder) {
			return InventoryMenu.BLOCK_ATLAS;
		}
	}
}
