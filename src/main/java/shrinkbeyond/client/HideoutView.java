package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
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

		Inside(EntityRendererProvider.Context context) {
			super(context);
			this.items = context.getItemRenderer();
		}

		@Override
		public boolean shouldRender(Hideout view, Frustum frustum, double x, double y, double z) {
			return view.distanceToSqr(x, y, z) < 64.0;
		}

		@Override
		public void render(Hideout view, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int unused) {
			Level level = view.level();
			BlockPos pos = view.blockPosition();
			BlockState state = level.getBlockState(pos);
			if (!Hideouts.isHidingPlace(state)) {
				return;
			}
			int light = RoomLight.at(level, pos);
			AABB room = Hideouts.inside(state);
			pose.pushPose();
			// From the middle of the block to its corner.
			pose.translate(-0.5F, -0.5F, -0.5F);
			this.walls(room, lining(state), pose, buffers, light);
			view.items().forEach((slot, stack) -> {
				if (slot < COLUMNS * ROWS) {
					this.item(level, room, slot, stack, pose, buffers, light);
				}
			});
			pose.popPose();
		}

		private static BlockState lining(BlockState state) {
			if (state.getBlock() instanceof ShulkerBoxBlock) {
				return state;
			}
			if (state.is(Blocks.ENDER_CHEST)) {
				return Blocks.OBSIDIAN.defaultBlockState();
			}
			if (state.is(Blocks.BARREL)) {
				return Blocks.SPRUCE_PLANKS.defaultBlockState();
			}
			if (state.is(Blocks.DECORATED_POT)) {
				return Blocks.TERRACOTTA.defaultBlockState();
			}
			if (state.is(Blocks.CRAFTER)) {
				return Blocks.COBBLESTONE.defaultBlockState();
			}
			return Blocks.OAK_PLANKS.defaultBlockState();
		}

		/** The six faces of the room, with texture pixels as big as block pixels. */
		private void walls(AABB room, BlockState lining, PoseStack pose, MultiBufferSource buffers, int light) {
			TextureAtlasSprite sprite = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(lining);
			VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
			for (Direction side : Direction.values()) {
				Direction.Axis axis = side.getAxis();
				double at = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? room.max(axis) : room.min(axis);
				// No wall where a double chest goes on.
				if (axis.isHorizontal() && (at <= 0.0 || at >= 16.0)) {
					continue;
				}
				Direction.Axis across = axis == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
				Direction.Axis along = axis == Direction.Axis.Y ? Direction.Axis.Z : Direction.Axis.Y;
				double[][] corners = {
					{room.min(across), room.min(along)}, {room.max(across), room.min(along)},
					{room.max(across), room.max(along)}, {room.min(across), room.max(along)},
				};
				for (double[] corner : corners) {
					double[] point = new double[3];
					point[axis.ordinal()] = at;
					point[across.ordinal()] = corner[0];
					point[along.ordinal()] = corner[1];
					out.addVertex(pose.last(), (float) point[0] / 16.0F, (float) point[1] / 16.0F, (float) point[2] / 16.0F)
						.setColor(-1)
						.setUv(sprite.getU((float) corner[0] / 16.0F), sprite.getV(1.0F - (float) corner[1] / 16.0F))
						.setOverlay(OverlayTexture.NO_OVERLAY)
						.setLight(light)
						// Walls are looked at from inside.
						.setNormal(pose.last(), -side.getStepX(), side == Direction.DOWN ? 1.0F : -side.getStepY(), -side.getStepZ());
				}
			}
		}

		/** Things lie around on the floor, in the order of their slots. More of them make a little pile. */
		private void item(Level level, AABB room, int slot, ItemStack stack, PoseStack pose, MultiBufferSource buffers, int light) {
			double x = room.minX + (slot % COLUMNS + 0.5) * (room.maxX - room.minX) / COLUMNS;
			double z = room.minZ + (slot / COLUMNS + 0.5) * (room.maxZ - room.minZ) / ROWS;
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
