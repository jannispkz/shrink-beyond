package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.BookModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.EnchantTableRenderer;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.TinyItem;

/** What a little station shows apart from its block: the food on a campfire and the book on an enchanting table. */
final class StationView implements BlockEntityRenderer<PixelBlockEntity> {
	private static final float PIXEL = 1.0F / PixelGrid.SIZE;

	private final ItemRenderer items;
	private final BookModel book;

	private StationView(BlockEntityRendererProvider.Context context) {
		this.items = context.getItemRenderer();
		this.book = new BookModel(context.bakeLayer(ModelLayers.BOOK));
	}

	static void register(IEventBus modBus) {
		modBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> event.registerBlockEntityRenderer(Pixels.BLOCK_ENTITY.get(), StationView::new));
	}

	/** Nobody can make out a pixel's worth of food from further off. */
	@Override
	public int getViewDistance() {
		return 16;
	}

	@Override
	public void render(PixelBlockEntity pixels, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
		PixelGrid grid = pixels.grid();
		pixels.stations().forEachFood((index, food) -> {
			if (!(grid.get(index).getBlock() instanceof CampfireBlock)) {
				return;
			}
			int facing = grid.get(index).getValue(CampfireBlock.FACING).get2DDataValue();
			for (int i = 0; i < food.size(); i++) {
				ItemStack stack = food.get(i);
				if (stack.isEmpty()) {
					continue;
				}
				pose.pushPose();
				shrinkTo(pose, pixels, index);
				// As the big campfire lays them out.
				pose.translate(0.5F, 0.44921875F, 0.5F);
				pose.mulPose(Axis.YP.rotationDegrees(-Direction.from2DDataValue((i + facing) % 4).toYRot()));
				pose.mulPose(Axis.XP.rotationDegrees(90.0F));
				pose.translate(-0.3125F, -0.3125F, 0.0F);
				pose.scale(0.375F, 0.375F, 0.375F);
				this.items.renderStatic(TinyItem.grow(stack), ItemDisplayContext.FIXED, light, overlay, pose, buffers, pixels.getLevel(), index + i);
				pose.popPose();
			}
		});
		if (grid.hasBuilt(Blocks.ENCHANTING_TABLE)) {
			for (int index = 0; index < PixelGrid.VOLUME; index++) {
				if (grid.pixel(index).isBuilt() && grid.get(index).is(Blocks.ENCHANTING_TABLE)) {
					this.drawBook(pixels, index, partialTick, pose, buffers, light, overlay);
				}
			}
		}
	}

	private static void shrinkTo(PoseStack pose, PixelBlockEntity pixels, int index) {
		PixelRegion at = new PixelRegion(pixels.getBlockPos(), index, 1);
		pose.translate(at.x() * PIXEL, at.y() * PIXEL, at.z() * PIXEL);
		pose.scale(PIXEL, PIXEL, PIXEL);
	}

	/** Closed, until someone comes near: then it opens and turns to them. */
	private void drawBook(PixelBlockEntity pixels, int index, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
		Vec3 centre = new PixelRegion(pixels.getBlockPos(), index, 1).box().getCenter();
		Player near = pixels.getLevel().getNearestPlayer(centre.x, centre.y, centre.z, 3.0 * PIXEL, false);
		float time = pixels.getLevel().getGameTime() % 24000L + partialTick;

		pose.pushPose();
		shrinkTo(pose, pixels, index);
		pose.translate(0.5F, 0.85F + Mth.sin(time * 0.1F) * 0.01F, 0.5F);
		if (near != null) {
			pose.mulPose(Axis.YP.rotation((float) -Mth.atan2(near.getZ() - centre.z, near.getX() - centre.x)));
		}
		pose.mulPose(Axis.ZP.rotationDegrees(80.0F));
		this.book.setupAnim(time, 0.1F, 0.9F, near == null ? 0.0F : 1.0F);
		this.book.render(pose, EnchantTableRenderer.BOOK_LOCATION.buffer(buffers, RenderType::entitySolid), light, overlay, -1);
		pose.popPose();
	}
}
