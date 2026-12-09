package shrinkbeyond.interact;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.size.TinySize;

/** Blocks you can already see through, like leaves and fences, where tiny players fit through the gaps. */
public final class Openings {
	/** The two rails of a fence, from the post to the north side. */
	private static final VoxelShape RAILS = Shapes.or(TinyShapes.box(7, 6, 0, 9, 9, 9), TinyShapes.box(7, 12, 0, 9, 15, 9));
	/** A closed fence gate across the block from west to east: the two ends, the middle and the bars between them. */
	private static final VoxelShape GATE = Shapes.or(
		TinyShapes.box(0, 5, 7, 2, 16, 9), TinyShapes.box(14, 5, 7, 16, 16, 9), TinyShapes.box(6, 6, 7, 10, 15, 9),
		TinyShapes.box(2, 6, 7, 6, 9, 9), TinyShapes.box(2, 12, 7, 6, 15, 9), TinyShapes.box(10, 6, 7, 14, 9, 9), TinyShapes.box(10, 12, 7, 14, 15, 9)
	);
	/** The holes of the iron bars texture, top row first. */
	private static final String[] BARS = {
		"##..###..###..##",
		"##..###..###..##",
		"##.......###..##",
		"##.......###..##",
		"##..###..###..##",
		"##..###..###..##",
		"##..###..###..##",
		"....###..###....",
		"....###..###....",
		"##..###..###..##",
		"##..###..###..##",
		"##..###..###..##",
		"##..###.......##",
		"##..###.......##",
		"##..###..###..##",
		"##..###..###..##",
	};

	private Openings() {
	}

	public static void register(IEventBus bus) {
		TinyShapes.gaps(state -> state.getBlock() instanceof FenceBlock, Openings::fence);
		// An open gate is already no obstacle at all.
		TinyShapes.gaps(state -> state.getBlock() instanceof FenceGateBlock && !state.getValue(FenceGateBlock.OPEN), Openings::gate);
		TinyShapes.gaps(state -> state.is(Blocks.IRON_BARS), Openings::bars);
		TinyShapes.gaps(Windows::isHoledDoor, Windows::door);
		TinyShapes.gaps(Windows::isHoledTrapdoor, Windows::trapdoor);
		// None of these ever choke anyone, also not when a door swings into someone tiny.
		MinecraftForge.EVENT_BUS.addListener((LivingAttackEvent event) -> {
			Entity entity = event.getEntity();
			if (event.getSource().is(DamageTypes.IN_WALL) && TinySize.isTiny(entity) && isGap(entity.level().getBlockState(BlockPos.containing(entity.getEyePosition())))) {
				event.setCanceled(true);
			}
		});
	}

	private static boolean isGap(BlockState state) {
		return state.getBlock() instanceof FenceBlock
			|| state.getBlock() instanceof FenceGateBlock
			|| state.is(Blocks.IRON_BARS)
			|| Windows.isHoledDoor(state)
			|| Windows.isHoledTrapdoor(state);
	}

	/**
	 * What a tiny player bumps into when that depends on where they come from, or null for blocks that are the same
	 * from everywhere.
	 */
	@Nullable
	public static VoxelShape collision(BlockGetter level, BlockPos pos, BlockState state, CollisionContext context) {
		if (state.is(Blocks.TRIPWIRE)) {
			// A tightrope: only there for whoever is on top of it.
			VoxelShape wire = Climbing.wire(state);
			return context.isAbove(wire, pos, false) ? wire : Shapes.empty();
		}
		VoxelShape foliage = Foliage.shape(level, pos, state);
		if (foliage == null) {
			return null;
		}
		return !context.isDescending() && context.isAbove(foliage, pos, false) ? foliage : Shapes.empty();
	}

	/** The post and rails you see. The normal shape closes the gaps between them. */
	private static VoxelShape fence(BlockState state) {
		VoxelShape shape = TinyShapes.box(6, 0, 6, 10, 16, 10);
		for (Direction side : Direction.Plane.HORIZONTAL) {
			if (state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side))) {
				shape = Shapes.or(shape, TinyShapes.turn(RAILS, side));
			}
		}
		return shape;
	}

	private static VoxelShape gate(BlockState state) {
		VoxelShape shape = state.getValue(FenceGateBlock.IN_WALL) ? GATE.move(0, -3.0 / 16, 0) : GATE;
		return TinyShapes.turn(shape, state.getValue(FenceGateBlock.FACING));
	}

	/** Panes of two pixels thick with the gaps of the texture between the bars. */
	private static VoxelShape bars(BlockState state) {
		VoxelShape shape = TinyShapes.box(7, 0, 7, 9, 16, 9);
		for (int along = 0; along < 16; along++) {
			boolean eastWest = state.getValue(along < 8 ? PipeBlock.WEST : PipeBlock.EAST);
			boolean northSouth = state.getValue(along < 8 ? PipeBlock.NORTH : PipeBlock.SOUTH);
			for (int y = 0; y < 16; y++) {
				// From west to east the texture runs along, from north to south it runs backwards.
				if (eastWest && BARS[15 - y].charAt(along) != '#') {
					shape = Shapes.joinUnoptimized(shape, TinyShapes.box(along, y, 7, along + 1, y + 1, 9), BooleanOp.OR);
				}
				if (northSouth && BARS[15 - y].charAt(15 - along) != '#') {
					shape = Shapes.joinUnoptimized(shape, TinyShapes.box(7, y, along, 9, y + 1, along + 1), BooleanOp.OR);
				}
			}
		}
		return shape;
	}
}
