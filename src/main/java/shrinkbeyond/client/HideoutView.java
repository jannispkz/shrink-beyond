package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.IEventBus;
import shrinkbeyond.interact.Hideout;
import shrinkbeyond.interact.Hideouts;
import shrinkbeyond.interact.InnerLadder;
import shrinkbeyond.interact.Shells;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.size.TinySize;

/** What it looks like inside a chest or the like, and the little ladders inside cauldrons and such. */
public final class HideoutView {
	private static final int COLUMNS = 6;
	private static final int ROWS = 5;

	private HideoutView() {
	}

	public static void register(IEventBus modBus) {
		modBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
			event.registerEntityRenderer(Hideouts.HIDEOUT.get(), Inside::new);
			event.registerEntityRenderer(Hideouts.LADDER.get(), Ladder::new);
		});
		// A name floating over the chest would give them away.
		MinecraftForge.EVENT_BUS.addListener((RenderNameTagEvent event) -> {
			if (Hideouts.isHidden(event.getEntity())) {
				event.setResult(Event.Result.DENY);
			}
		});
		InnerLadder.canPointAt = () -> {
			LocalPlayer player = Minecraft.getInstance().player;
			return player != null && TinySize.isTiny(player);
		};
	}

	private static final class Inside extends EntityRenderer<Hideout> {
		private final ItemRenderer items;
		/** Worked out once for each shape and light the walls have had. */
		private final Map<ShellLight, List<BakedQuad>> walls = new WeakHashMap<>();

		Inside(EntityRendererProvider.Context context) {
			super(context);
			this.items = context.getItemRenderer();
		}

		@Override
		public boolean shouldRender(Hideout view, Frustum frustum, double x, double y, double z) {
			// Further than it matters to see in, or a hole would open into nothing.
			return view.distanceToSqr(x, y, z) < 32.0 * 32.0;
		}

		@Override
		public void render(Hideout view, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int unused) {
			Level level = view.level();
			BlockPos pos = view.blockPosition();
			BlockState state = level.getBlockState(pos);
			if (!Hideouts.isHidingPlace(state)) {
				return;
			}
			PixelGrid left = Shells.pixels(level, pos, state);
			ShellLight light = ShellLight.of(level, pos, left);
			AABB room = Hideouts.inside(state);
			pose.pushPose();
			// From the middle of the block to its corner.
			pose.translate(-0.5F, -0.5F, -0.5F);
			// A barrel with holes or an open lid is drawn with its walls as part of the chunk.
			if (state.getRenderShape() != RenderShape.MODEL || !Shells.isChanged(level, pos, state)) {
				this.walls(level, pos, state, left, light, pose, buffers);
			}
			view.items().forEach((slot, stack) -> {
				if (slot < COLUMNS * ROWS) {
					this.item(level, room, slot, stack, pose, buffers, light);
				}
			});
			pose.popPose();
		}

		/** The inside of what is left of the walls, holes and all. */
		private void walls(Level level, BlockPos pos, BlockState state, PixelGrid left, ShellLight light, PoseStack pose, MultiBufferSource buffers) {
			List<BakedQuad> walls = this.walls.computeIfAbsent(light, lit -> PixelModel.insideOf(
				level, pos, left, PixelGrid.of(Shells.material(state), TinyShapes.normal(state)), lit
			).values().stream().flatMap(List::stream).toList());
			VertexConsumer out = buffers.getBuffer(RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS));
			float[] shade = {1.0F, 1.0F, 1.0F, 1.0F};
			// The faces carry their own light.
			int[] lights = new int[4];
			for (BakedQuad quad : walls) {
				out.putBulkData(pose.last(), quad, shade, 1.0F, 1.0F, 1.0F, 1.0F, lights, OverlayTexture.NO_OVERLAY, true);
			}
		}

		/** Things lie around on the floor, in the order of their slots. More of them make a little pile. */
		private void item(Level level, AABB room, int slot, ItemStack stack, PoseStack pose, MultiBufferSource buffers, ShellLight lit) {
			double x = room.minX + (slot % COLUMNS + 0.5) * (room.maxX - room.minX) / COLUMNS;
			double z = room.minZ + (slot / COLUMNS + 0.5) * (room.maxZ - room.minZ) / ROWS;
			int light = lit.at(PixelGrid.index((int) x, (int) room.minY, (int) z));
			boolean block = this.items.getModel(stack, level, null, 0).isGui3d();
			int pile = stack.getCount() > 32 ? 3 : stack.getCount() > 1 ? 2 : 1;
			for (int i = 0; i < pile; i++) {
				pose.pushPose();
				// A block stands on the floor, a flat thing lies on it.
				double y = room.minY + (block ? 0.45 + i * 0.9 : 0.1 + i * 0.12);
				pose.translate(x / 16.0, y / 16.0, z / 16.0);
				pose.mulPose(Axis.YP.rotationDegrees(slot * 47 % 40 - 20 + i * 25));
				if (!block) {
					pose.mulPose(Axis.XP.rotationDegrees(90.0F));
				}
				float size = 1.8F / 16.0F;
				pose.scale(size, size, size);
				this.items.renderStatic(stack, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, pose, buffers, level, slot);
				pose.popPose();
			}
		}

		@Override
		public ResourceLocation getTextureLocation(Hideout view) {
			return InventoryMenu.BLOCK_ATLAS;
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
