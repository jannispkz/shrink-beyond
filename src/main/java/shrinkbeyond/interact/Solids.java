package shrinkbeyond.interact;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.BambooSaplingBlock;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.BigDripleafStemBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.CeilingHangingSignBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.RedstoneWallTorchBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.WallHangingSignBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import shrinkbeyond.size.TinySize;

/**
 * Things everyone else walks straight through are in the way when you are tiny: torches, signs, levers, plants and the
 * like are solid where they are drawn. Standing on a flame burns like magma does.
 */
public final class Solids {
	/** Just low enough that a tiny jump gets you on. */
	private static final double BUTTON_HEIGHT = 1.2;

	private Solids() {
	}

	static void register() {
		TinyShapes.gaps(state -> state.getBlock() instanceof WallTorchBlock || state.getBlock() instanceof RedstoneWallTorchBlock,
			state -> TinyShapes.turn(wallTorch(), state.getValue(WallTorchBlock.FACING)));
		TinyShapes.gaps(state -> state.getBlock() instanceof TorchBlock || state.getBlock() instanceof RedstoneTorchBlock,
			state -> TinyShapes.box(7, 0, 7, 9, 10, 9));
		TinyShapes.gaps(state -> state.getBlock() instanceof LeverBlock, Solids::lever);
		TinyShapes.gaps(state -> state.getBlock() instanceof ButtonBlock, Solids::button);
		TinyShapes.gaps(state -> state.getBlock() instanceof BasePressurePlateBlock, state -> TinyShapes.box(1, 0, 1, 15, 1, 15));
		TinyShapes.gaps(state -> state.getBlock() instanceof TripWireHookBlock, TinyShapes::normal);
		TinyShapes.gaps(state -> state.getBlock() instanceof StandingSignBlock,
			state -> Shapes.or(TinyShapes.box(7, 0, 7, 9, 8, 9), board(state.getValue(StandingSignBlock.ROTATION), 8, 8, 16)));
		TinyShapes.gaps(state -> state.getBlock() instanceof WallSignBlock,
			state -> TinyShapes.turn(TinyShapes.box(0, 4, 14, 16, 12, 16), state.getValue(WallSignBlock.FACING)));
		TinyShapes.gaps(state -> state.getBlock() instanceof CeilingHangingSignBlock,
			state -> board(state.getValue(CeilingHangingSignBlock.ROTATION), 7, 0, 10));
		// The bar it hangs from is solid for everyone already.
		TinyShapes.gaps(state -> state.getBlock() instanceof WallHangingSignBlock, state -> Shapes.or(
			state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO),
			TinyShapes.turn(TinyShapes.box(1, 0, 7, 15, 10, 9), state.getValue(WallHangingSignBlock.FACING))
		));
		TinyShapes.gaps(state -> state.getBlock() instanceof BannerBlock,
			state -> Shapes.or(TinyShapes.box(7, 0, 7, 9, 16, 9), board(state.getValue(BannerBlock.ROTATION), 7, 3, 16)));
		TinyShapes.gaps(state -> state.getBlock() instanceof WallBannerBlock,
			state -> TinyShapes.turn(TinyShapes.box(1, 0, 14, 15, 13, 16), state.getValue(WallBannerBlock.FACING)));
		TinyShapes.gaps(state -> state.is(Blocks.BELL), Solids::bell);
		// Walk around the stalk. Anything flat, and anything solid already, stays as it is.
		TinyShapes.gaps(Solids::isStalk, state -> TinyShapes.box(7, 0, 7, 9, Math.min(16.0, TinyShapes.normal(state).max(Direction.Axis.Y) * 16.0), 9));

		MinecraftForge.EVENT_BUS.addListener((TickEvent.PlayerTickEvent.Post event) -> {
			if (event.player instanceof ServerPlayer player && TinySize.isTiny(player) && !player.isSpectator()) {
				scorch(player);
			}
		});
	}

	private static boolean isStalk(BlockState state) {
		boolean plant = state.getBlock() instanceof BushBlock
			|| state.getBlock() instanceof SugarCaneBlock
			|| state.getBlock() instanceof BambooSaplingBlock
			|| state.getBlock() instanceof BigDripleafStemBlock;
		if (!plant || !state.getFluidState().isEmpty() || !state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty()) {
			return false;
		}
		VoxelShape outline = TinyShapes.normal(state);
		return !outline.isEmpty() && outline.max(Direction.Axis.Y) > 3.0 / 16.0;
	}

	/** Leaning away from the wall at the south. */
	private static VoxelShape wallTorch() {
		return Shapes.or(TinyShapes.box(7, 3, 14, 9, 7, 16), TinyShapes.box(7, 7, 13, 9, 10, 15), TinyShapes.box(7, 10, 11, 9, 13, 13));
	}

	/** The stone it sits on and the stick, leaning one way or the other. */
	private static VoxelShape lever(BlockState state) {
		AttachFace face = state.getValue(LeverBlock.FACE);
		boolean on = state.getValue(LeverBlock.POWERED);
		List<VoxelShape> parts = new ArrayList<>();
		for (int i = 0; i < 6; i++) {
			// Drawn for a lever on the floor or ceiling that faces north, or on a wall to the south.
			if (face == AttachFace.WALL) {
				int lean = on ? 7 - i : 7 + i;
				parts.add(TinyShapes.box(7, lean, 12 - i, 9, lean + 2, 14 - i));
			} else {
				int lean = on ? 7 - i : 7 + i;
				int height = face == AttachFace.FLOOR ? 2 + i : 12 - i;
				parts.add(TinyShapes.box(7, height, lean, 9, height + 2, lean + 2));
			}
		}
		parts.add(switch (face) {
			case FLOOR -> TinyShapes.box(5, 0, 4, 11, 3, 12);
			case CEILING -> TinyShapes.box(5, 13, 4, 11, 16, 12);
			case WALL -> TinyShapes.box(5, 4, 13, 11, 12, 16);
		});
		return TinyShapes.turn(Shapes.or(Shapes.empty(), parts.toArray(VoxelShape[]::new)), state.getValue(LeverBlock.FACING));
	}

	/**
	 * The same whether it is pressed or not, so that nobody standing on one ends up inside it when it comes back up.
	 */
	private static VoxelShape button(BlockState state) {
		VoxelShape up = TinyShapes.normal(state.setValue(ButtonBlock.POWERED, false));
		if (state.getValue(ButtonBlock.FACE) != AttachFace.FLOOR) {
			return up;
		}
		AABB box = up.bounds();
		return Shapes.box(box.minX, 0.0, box.minZ, box.maxX, BUTTON_HEIGHT / 16.0, box.maxZ);
	}

	/**
	 * A thin flat thing standing in the middle, turned like signs are, in steps of a sixteenth of a circle.
	 *
	 * @param half how far it reaches to each side
	 */
	private static VoxelShape board(int rotation, double half, int bottom, int top) {
		double angle = rotation * Math.PI / 8.0;
		List<VoxelShape> parts = new ArrayList<>();
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				double dx = x + 0.5 - 8.0;
				double dz = z + 0.5 - 8.0;
				double along = dx * Math.cos(angle) + dz * Math.sin(angle);
				double across = dz * Math.cos(angle) - dx * Math.sin(angle);
				if (Math.abs(along) <= half && Math.abs(across) <= 0.75) {
					parts.add(TinyShapes.box(x, bottom, z, x + 1, top, z + 1));
				}
			}
		}
		return Shapes.or(Shapes.empty(), parts.toArray(VoxelShape[]::new));
	}

	/** The posts, the beam and the bell itself, which is hollow from below. There is room to walk under it. */
	private static VoxelShape bell(BlockState state) {
		BellAttachType attached = state.getValue(BellBlock.ATTACHMENT);
		VoxelShape frame = switch (attached) {
			case FLOOR -> Shapes.or(TinyShapes.box(0, 0, 6, 2, 16, 10), TinyShapes.box(14, 0, 6, 16, 16, 10), TinyShapes.box(2, 13, 7, 14, 15, 9));
			case CEILING -> TinyShapes.box(7, 13, 7, 9, 16, 9);
			case SINGLE_WALL -> TinyShapes.box(7, 13, 0, 9, 15, 13);
			case DOUBLE_WALL -> TinyShapes.box(7, 13, 0, 9, 15, 16);
		};
		VoxelShape bell = Shapes.or(TinyShapes.box(4, 4, 4, 12, 6, 12), TinyShapes.box(5, 6, 5, 11, 13, 11));
		bell = Shapes.join(bell, Shapes.or(TinyShapes.box(5, 4, 5, 11, 6, 11), TinyShapes.box(6, 4, 6, 10, 12, 10)), BooleanOp.ONLY_FIRST);
		return Shapes.or(TinyShapes.turn(frame, state.getValue(BellBlock.FACING)), bell);
	}

	private static boolean burns(BlockState state) {
		return state.getBlock() instanceof TorchBlock || state.getBlock() instanceof WallTorchBlock
			|| state.getBlock() instanceof CandleBlock && state.getValue(CandleBlock.LIT);
	}

	/** Standing on a flame is like standing on magma, and sneaking helps the same way. */
	private static void scorch(ServerPlayer player) {
		if (player.isSteppingCarefully()) {
			return;
		}
		AABB body = player.getBoundingBox();
		AABB feet = new AABB(body.minX, body.minY - 0.1 / 16.0, body.minZ, body.maxX, body.minY, body.maxZ);
		for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(feet.minX, feet.minY, feet.minZ), BlockPos.containing(feet.maxX, feet.maxY, feet.maxZ))) {
			BlockState state = player.level().getBlockState(pos);
			if (burns(state)) {
				VoxelShape shape = state.getCollisionShape(player.level(), pos, CollisionContext.of(player));
				// Only the top of it: leaning against the stick is fine.
				if (shape.toAabbs().stream().anyMatch(box -> box.move(pos).intersects(feet) && Math.abs(pos.getY() + box.maxY - body.minY) < 0.1 / 16.0)) {
					player.hurt(player.damageSources().hotFloor(), 1.0F);
					return;
				}
			}
		}
	}
}
