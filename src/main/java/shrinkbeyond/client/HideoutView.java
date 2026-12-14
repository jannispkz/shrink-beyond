package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;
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

	public static void register() {
		ClientObjects.entity(Hideouts.HIDEOUT, Inside::new);
		ClientObjects.entity(Hideouts.LADDER, Ladder::new);
		InnerLadder.canPointAt = () -> {
			LocalPlayer player = Minecraft.getInstance().player;
			return player != null && TinySize.isTiny(player);
		};
	}

	/** What there is to see in one, worked out anew every time it is drawn. */
	private static final class InsideState extends EntityRenderState {
		@Nullable
		private ItemQuads walls;
		private final List<Thing> things = new ArrayList<>();
	}

	/** @param height how far above the bottom of the block it lies, in pixels */
	private record Thing(ItemStackRenderState item, double x, double height, double z, float turn, boolean block, int light) {
	}

	private static final class Inside extends EntityRenderer<Hideout, InsideState> {
		private static final int[] NO_TINTS = {};

		private final ItemModelResolver items;
		/** Worked out once for each shape and light the walls have had. */
		private final Map<ShellLight, ItemQuads> walls = new WeakHashMap<>();

		Inside(EntityRendererProvider.Context context) {
			super(context);
			this.items = context.getItemModelResolver();
		}

		@Override
		public boolean shouldRender(Hideout view, Frustum frustum, double x, double y, double z, float partialTick) {
			// Further than it matters to see in, or a hole would open into nothing.
			return view.distanceToSqr(x, y, z) < 32.0 * 32.0;
		}

		@Override
		public InsideState createRenderState() {
			return new InsideState();
		}

		@Override
		public void extractRenderState(Hideout view, InsideState seen, float partialTick) {
			super.extractRenderState(view, seen, partialTick);
			seen.walls = null;
			seen.things.clear();
			ClientLevel level = (ClientLevel) view.level();
			BlockPos pos = view.blockPosition();
			BlockState state = level.getBlockState(pos);
			if (!Hideouts.isHidingPlace(state)) {
				return;
			}
			PixelGrid left = Shells.pixels(level, pos, state);
			ShellLight light = ShellLight.of(level, pos, left);
			// A barrel with holes or an open lid is drawn with its walls as part of the chunk.
			if (Hideouts.isDrawnAlone(state) || !Shells.isChanged(level, pos, state)) {
				// The inside of what is left of the walls, holes and all.
				seen.walls = this.walls.computeIfAbsent(light, lit ->
					ItemQuads.split(PixelModel.insideOf(level, pos, left, PixelGrid.of(Shells.material(state), TinyShapes.normal(state)), lit)));
			}
			AABB room = Hideouts.inside(state);
			view.items().forEach((slot, stack) -> {
				if (slot < COLUMNS * ROWS) {
					this.item(level, room, slot, stack, light, seen.things);
				}
			});
		}

		/** Things lie around on the floor, in the order of their slots. More of them make a little pile. */
		private void item(Level level, AABB room, int slot, ItemStack stack, ShellLight lit, List<Thing> things) {
			double x = room.minX + (slot % COLUMNS + 0.5) * (room.maxX - room.minX) / COLUMNS;
			double z = room.minZ + (slot / COLUMNS + 0.5) * (room.maxZ - room.minZ) / ROWS;
			int light = lit.at(PixelGrid.index((int) x, (int) room.minY, (int) z));
			ItemStackRenderState item = new ItemStackRenderState();
			this.items.updateForTopItem(item, stack, ItemDisplayContext.FIXED, level, null, slot);
			boolean block = item.usesBlockLight();
			int pile = stack.getCount() > 32 ? 3 : stack.getCount() > 1 ? 2 : 1;
			for (int i = 0; i < pile; i++) {
				// A block stands on the floor, a flat thing lies on it.
				double height = room.minY + (block ? 0.45 + i * 0.9 : 0.1 + i * 0.12);
				things.add(new Thing(item, x, height, z, slot * 47 % 40 - 20 + i * 25, block, light));
			}
		}

		@Override
		public void submit(InsideState seen, PoseStack pose, SubmitNodeCollector drawing, CameraRenderState camera) {
			pose.pushPose();
			// From the middle of the block to its corner.
			pose.translate(-0.5F, -0.5F, -0.5F);
			if (seen.walls != null) {
				// The faces carry their own light.
				drawing.submitItem(pose, ItemDisplayContext.NONE, 0, OverlayTexture.NO_OVERLAY, 0, NO_TINTS, seen.walls, ItemStackRenderState.FoilType.NONE);
			}
			for (Thing thing : seen.things) {
				pose.pushPose();
				pose.translate(thing.x() / 16.0, thing.height() / 16.0, thing.z() / 16.0);
				pose.rotateDegrees(Axis.YP, thing.turn());
				if (!thing.block()) {
					pose.rotateDegrees(Axis.XP, 90.0F);
				}
				float size = 1.8F / 16.0F;
				pose.scale(size, size, size);
				thing.item().submit(pose, drawing, thing.light(), OverlayTexture.NO_OVERLAY, 0);
				pose.popPose();
			}
			pose.popPose();
		}
	}

	private static final class LadderState extends EntityRenderState {
		private final BlockModelRenderState ladder = new BlockModelRenderState();
	}

	private static final class Ladder extends EntityRenderer<InnerLadder, LadderState> {
		private static final BlockDisplayContext SHOWN = BlockDisplayContext.create();

		private final BlockModelResolver blocks;

		Ladder(EntityRendererProvider.Context context) {
			super(context);
			this.blocks = context.getBlockModelResolver();
		}

		@Override
		public LadderState createRenderState() {
			return new LadderState();
		}

		@Override
		public void extractRenderState(InnerLadder ladder, LadderState state, float partialTick) {
			super.extractRenderState(ladder, state, partialTick);
			this.blocks.update(state.ladder, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, ladder.facing()), SHOWN);
		}

		@Override
		public void submit(LadderState state, PoseStack pose, SubmitNodeCollector drawing, CameraRenderState camera) {
			pose.pushPose();
			pose.translate(-1.0F / 32.0F, 0.0F, -1.0F / 32.0F);
			pose.scale(1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);
			state.ladder.submit(pose, drawing, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
			pose.popPose();
		}
	}
}
