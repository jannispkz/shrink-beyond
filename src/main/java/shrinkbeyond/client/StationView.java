package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.object.book.BookModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.EnchantTableRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.sprite.SpriteGetter;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.phys.Vec3;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.play.TinyItem;

/** What a little station shows apart from its block: the food on a campfire and the book on an enchanting table. */
final class StationView {
	private static final float PIXEL = 1.0F / PixelGrid.SIZE;
	/** Nobody can make out a pixel's worth of food from further off. */
	private static final double FAR = 16.0;

	private final ItemModelResolver items;
	private final SpriteGetter sprites;
	private final BookModel book;

	/** One of these things, where it is, and in which light. */
	sealed interface Shown {
		int index();

		int light();
	}

	/** @param turn which way it lies on the fire */
	private record Food(int index, int light, ItemStackRenderState item, Direction turn) implements Shown {
	}

	/** Closed, until someone comes near: then it opens and turns to them. */
	private record Book(int index, int light, float time, boolean open, float turn) implements Shown {
	}

	StationView(BlockEntityRendererProvider.Context context) {
		this.items = context.itemModelResolver();
		this.sprites = context.sprites();
		this.book = new BookModel(context.bakeLayer(ModelLayers.BOOK));
	}

	/** Called by the one renderer that blocks of pixels have, see LittleEntityBlocks. */
	void find(PixelBlockEntity pixels, float partialTick, Vec3 camera, int light, List<Shown> shown) {
		PixelGrid grid = pixels.grid();
		if (camera.distanceToSqr(Vec3.atCenterOf(pixels.getBlockPos())) > FAR * FAR) {
			return;
		}
		pixels.stations().forEachFood((index, food) -> {
			if (!(grid.get(index).getBlock() instanceof CampfireBlock)) {
				return;
			}
			int facing = grid.get(index).getValue(CampfireBlock.FACING).get2DDataValue();
			for (int i = 0; i < food.size(); i++) {
				ItemStack stack = food.get(i);
				if (!stack.isEmpty()) {
					ItemStackRenderState item = new ItemStackRenderState();
					this.items.updateForTopItem(item, TinyItem.grow(stack), ItemDisplayContext.FIXED, pixels.getLevel(), null, index + i);
					shown.add(new Food(index, light, item, Direction.from2DDataValue((i + facing) % 4)));
				}
			}
		});
		if (grid.hasBuilt(Blocks.ENCHANTING_TABLE)) {
			float time = pixels.getLevel().getGameTime() % 24000L + partialTick;
			for (int index = 0; index < PixelGrid.VOLUME; index++) {
				if (grid.pixel(index).isBuilt() && grid.get(index).is(Blocks.ENCHANTING_TABLE)) {
					Vec3 centre = new PixelRegion(pixels.getBlockPos(), index, 1).box().getCenter();
					Player near = pixels.getLevel().getNearestPlayer(centre.x, centre.y, centre.z, 3.0 * PIXEL, false);
					float turn = near == null ? 0.0F : (float) -Mth.atan2(near.getZ() - centre.z, near.getX() - centre.x);
					shown.add(new Book(index, light, time, near != null, turn));
				}
			}
		}
	}

	/** Draws one, with its pixel as big as a block. */
	void submit(Shown shown, PoseStack pose, SubmitNodeCollector drawing) {
		switch (shown) {
			case Food food -> {
				// As the big campfire lays them out.
				pose.translate(0.5F, 0.44921875F, 0.5F);
				pose.rotateDegrees(Axis.YP, -food.turn().toYRot());
				pose.rotateDegrees(Axis.XP, 90.0F);
				pose.translate(-0.3125F, -0.3125F, 0.0F);
				pose.scale(0.375F, 0.375F, 0.375F);
				food.item().submit(pose, drawing, food.light(), OverlayTexture.NO_OVERLAY, 0);
			}
			case Book book -> {
				pose.translate(0.5F, 0.85F + Mth.sin(book.time() * 0.1F) * 0.01F, 0.5F);
				pose.rotate(Axis.YP, book.turn());
				pose.rotateDegrees(Axis.ZP, 80.0F);
				drawing.submitModel(
					this.book, BookModel.State.forAnimation(book.time(), 0.1F, 0.9F, book.open() ? 1.0F : 0.0F), pose, book.light(), OverlayTexture.NO_OVERLAY, -1,
					EnchantTableRenderer.BOOK_TEXTURE, this.sprites, 0
				);
			}
		}
	}
}
