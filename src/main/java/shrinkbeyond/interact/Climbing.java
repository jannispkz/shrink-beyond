package shrinkbeyond.interact;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.size.TinySize;

/**
 * What tiny players can climb besides ladders: foliage they are in, and chains, string and doors or trapdoors with
 * holes that they are right next to.
 */
public final class Climbing {
	/** String from the middle of a block to its north side, as thick as a tiny player can keep their balance on. */
	private static final VoxelShape STRING = TinyShapes.box(7.5, 1, 0, 8.5, 1.5, 8.5);
	/** String with only one end tied to something is drawn reaching past the middle. */
	private static final VoxelShape LOOSE_STRING = TinyShapes.box(7.5, 1, 0, 8.5, 1.5, 12);
	private static final Map<BlockState, VoxelShape> WIRES = new ConcurrentHashMap<>();

	private Climbing() {
	}

	public static boolean canClimb(LivingEntity entity) {
		return entity instanceof Player player
			&& TinySize.isTiny(player)
			&& !player.isSpectator()
			&& !player.getAbilities().flying
			&& (Foliage.isInside(player) || canHold(player, false));
	}

	/** String is not climbed like a ladder: whoever grabs it swings themselves up. */
	public static boolean isAtString(LivingEntity entity) {
		return entity instanceof Player player && TinySize.isTiny(player) && canHold(player, true);
	}

	private static boolean canHold(Player player, boolean onlyString) {
		// No further away than half their own width.
		double reach = player.getBbWidth() / 2.0;
		AABB close = player.getBoundingBox().inflate(reach, -1.0E-7, reach);
		for (BlockPos pos : BlockPos.betweenClosed(
			BlockPos.containing(close.minX, close.minY, close.minZ), BlockPos.containing(close.maxX, close.maxY, close.maxZ)
		)) {
			BlockState state = player.level().getBlockState(pos);
			VoxelShape hold = onlyString && !state.is(Blocks.TRIPWIRE) ? null : hold(state);
			if (hold != null && hold.toAabbs().stream().anyMatch(box -> box.move(pos).intersects(close))) {
				return true;
			}
		}
		return false;
	}

	@Nullable
	private static VoxelShape hold(BlockState state) {
		if (state.getBlock() instanceof ChainBlock || Windows.hasHoles(state.getBlock())) {
			return TinyShapes.normal(state);
		}
		// Grabbing the string is how you get up on it: it is a little higher than a tiny jump.
		return state.is(Blocks.TRIPWIRE) ? wire(state) : null;
	}

	/** The string you see, to walk along. */
	public static VoxelShape wire(BlockState state) {
		return WIRES.computeIfAbsent(state, Climbing::stringShape);
	}

	private static VoxelShape stringShape(BlockState state) {
		long tied = Direction.Plane.HORIZONTAL.stream().filter(side -> state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side))).count();
		if (tied == 0) {
			return Shapes.or(STRING, TinyShapes.turn(STRING, Direction.SOUTH));
		}
		VoxelShape shape = Shapes.empty();
		for (Direction side : Direction.Plane.HORIZONTAL) {
			if (state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side))) {
				shape = Shapes.or(shape, TinyShapes.turn(tied == 1 ? LOOSE_STRING : STRING, side));
			}
		}
		return shape;
	}
}
