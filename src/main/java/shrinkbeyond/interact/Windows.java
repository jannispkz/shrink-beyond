package shrinkbeyond.interact;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Doors with windows and trapdoors with holes. Tiny players climb through them, so the holes here are the see-through
 * pixels of the textures, drawn the way the textures are: '#' is a hole, top row first.
 */
public final class Windows {
	private static final String[] OAK_DOOR = {
		"................",
		"................",
		"................",
		"...####..####...",
		"...####..####...",
		"...####..####...",
		"................",
		"................",
		"...####..####...",
		"...####..####...",
		"...####..####...",
	};
	private static final String[] JUNGLE_DOOR = {
		"................",
		"................",
		"................",
		".......##.......",
		".....#.##.#.....",
		"....##.##.##....",
		"....##.##.##....",
		"....##.##.##....",
		"................",
		"................",
		"......####......",
		".......##.......",
	};
	private static final String[] BAMBOO_DOOR = {
		"................",
		"................",
		"................",
		"................",
		"....#.####.#....",
		"................",
		"....#.####.#....",
		"......####......",
		"....#.####.#....",
		"......####......",
		"....#.####.#....",
		"......####......",
		"....#.####.#....",
		"................",
		"....#.####.#....",
	};
	private static final String[] COPPER_DOOR = {
		"................",
		"................",
		"................",
		".....######.....",
		"......####......",
		"...#...##...#...",
		"...##......##...",
		"...###....###...",
		"...###....###...",
		"...##......##...",
		"...#...##...#...",
		"......####......",
		".....######.....",
	};
	private static final String[] ACACIA_DOOR_TOP = {
		"................",
		"................",
		"................",
		"...##..##..##...",
		"...##..##..##...",
		"...##..##..##...",
		"...##..##..##...",
		"...##..##..##...",
		"...##..##..##...",
		"...##..##..##...",
		"...##..##..##...",
		"...##..##..##...",
		"...##..##..##...",
		"...##..##..##...",
		"...##..##..##...",
	};
	private static final String[] ACACIA_DOOR_BOTTOM = {
		"................",
		"...##..##..##...",
		"...##..##..##...",
		"...##..##..##...",
		"...##..##..##...",
		"...##..##..##...",
		"...##..##..##...",
		"...##..##..##...",
		"...##..##..##...",
		"...##..##..##...",
		"...##..##..##...",
		"...##..##..##...",
		"...##..##..##...",
	};
	private static final String[] CHERRY_DOOR_TOP = {
		"................",
		"................",
		"................",
		"................",
		".....#....#.....",
		"....###..###....",
		".....#....#.....",
		".......##.......",
		".......##.......",
		".....#....#.....",
		"....###..###....",
		".....#....#.....",
		".......##.......",
		".......##.......",
		".....#....#.....",
		"....###..###....",
	};
	private static final String[] CHERRY_DOOR_BOTTOM = {
		".....#....#.....",
	};

	private static final String[] OAK_TRAPDOOR = {
		"................",
		"................",
		"................",
		"...###....###...",
		"...###....###...",
		"...###....###...",
		"................",
		"................",
		"................",
		"................",
		"...###....###...",
		"...###....###...",
		"...###....###...",
	};
	private static final String[] ACACIA_TRAPDOOR = {
		"................",
		"................",
		"................",
		"..##...##...##..",
		"..##...##...##..",
		"..##...##...##..",
		"..##...##...##..",
		"..##...##...##..",
		"..##...##...##..",
		"..##...##...##..",
		"..##...##...##..",
		"..##...##...##..",
		"..##...##...##..",
	};
	private static final String[] BAMBOO_TRAPDOOR = {
		"................",
		"................",
		"................",
		"...#.#.##.#.#...",
		"................",
		"...#.#.##.#.#...",
		".......##.......",
		"...#.######.#...",
		"...#.######.#...",
		".......##.......",
		"...#.#.##.#.#...",
		"................",
		"...#.#.##.#.#...",
	};
	private static final String[] CHERRY_TRAPDOOR = {
		"................",
		"................",
		"................",
		"................",
		"....##.##.##....",
		"....##.##.##....",
		"................",
		"....##.##.##....",
		"....##.##.##....",
		"................",
		"....##.##.##....",
		"....##.##.##....",
	};
	private static final String[] COPPER_TRAPDOOR = {
		"................",
		"................",
		"................",
		".....######.....",
		"......####......",
		"...#...##...#...",
		"...##......##...",
		"...###.##.###...",
		"...###.##.###...",
		"...##......##...",
		"...#...##...#...",
		"......####......",
		".....######.....",
	};
	private static final String[] CRIMSON_TRAPDOOR = {
		"................",
		"................",
		"................",
		"...##########...",
		"................",
		"................",
		"................",
		"...##########...",
		"...##########...",
		"................",
		"................",
		"................",
		"...##########...",
	};
	private static final String[] JUNGLE_TRAPDOOR = {
		"................",
		"................",
		"................",
		".....#.##.#.....",
		"....##.##.##....",
		"...###.##.###...",
		"...###.##.###...",
		"................",
		"................",
		"....##.##.##....",
		"....##.##.##....",
		".....#.##.#.....",
	};
	private static final String[] MANGROVE_TRAPDOOR = {
		"................",
		"................",
		"................",
		"................",
		"................",
		"......####......",
		".....######.....",
		".....######.....",
		".....######.....",
		".....######.....",
		"......####......",
	};
	private static final String[] WARPED_TRAPDOOR = {
		"................",
		"................",
		"................",
		"...#..##...##...",
		"...#...##.###...",
		"...##..##..#....",
		"....##.##..#....",
		"....##.###.#....",
		"...##..###.#....",
		"...#...###.#....",
		"...#..###..##...",
		"...#..###..##...",
		"...#...##.#.#...",
	};

	private record Door(String[] top, String[] bottom) {
	}

	private static final Map<Block, Door> DOORS = new HashMap<>();
	private static final Map<Block, String[]> TRAPDOORS = new HashMap<>();

	static {
		String[] none = {};
		DOORS.put(Blocks.OAK_DOOR, new Door(OAK_DOOR, none));
		DOORS.put(Blocks.IRON_DOOR, new Door(OAK_DOOR, none));
		DOORS.put(Blocks.JUNGLE_DOOR, new Door(JUNGLE_DOOR, none));
		DOORS.put(Blocks.BAMBOO_DOOR, new Door(BAMBOO_DOOR, none));
		DOORS.put(Blocks.ACACIA_DOOR, new Door(ACACIA_DOOR_TOP, ACACIA_DOOR_BOTTOM));
		DOORS.put(Blocks.CHERRY_DOOR, new Door(CHERRY_DOOR_TOP, CHERRY_DOOR_BOTTOM));
		for (Block copper : new Block[] {
			Blocks.COPPER_DOOR.weathering().unaffected(), Blocks.COPPER_DOOR.weathering().exposed(), Blocks.COPPER_DOOR.weathering().weathered(), Blocks.COPPER_DOOR.weathering().oxidized(),
			Blocks.COPPER_DOOR.waxed().unaffected(), Blocks.COPPER_DOOR.waxed().exposed(), Blocks.COPPER_DOOR.waxed().weathered(), Blocks.COPPER_DOOR.waxed().oxidized()
		}) {
			DOORS.put(copper, new Door(COPPER_DOOR, none));
		}

		TRAPDOORS.put(Blocks.OAK_TRAPDOOR, OAK_TRAPDOOR);
		TRAPDOORS.put(Blocks.IRON_TRAPDOOR, OAK_TRAPDOOR);
		TRAPDOORS.put(Blocks.ACACIA_TRAPDOOR, ACACIA_TRAPDOOR);
		TRAPDOORS.put(Blocks.BAMBOO_TRAPDOOR, BAMBOO_TRAPDOOR);
		TRAPDOORS.put(Blocks.CHERRY_TRAPDOOR, CHERRY_TRAPDOOR);
		TRAPDOORS.put(Blocks.CRIMSON_TRAPDOOR, CRIMSON_TRAPDOOR);
		TRAPDOORS.put(Blocks.JUNGLE_TRAPDOOR, JUNGLE_TRAPDOOR);
		TRAPDOORS.put(Blocks.MANGROVE_TRAPDOOR, MANGROVE_TRAPDOOR);
		TRAPDOORS.put(Blocks.WARPED_TRAPDOOR, WARPED_TRAPDOOR);
		for (Block copper : new Block[] {
			Blocks.COPPER_TRAPDOOR.weathering().unaffected(), Blocks.COPPER_TRAPDOOR.weathering().exposed(), Blocks.COPPER_TRAPDOOR.weathering().weathered(), Blocks.COPPER_TRAPDOOR.weathering().oxidized(),
			Blocks.COPPER_TRAPDOOR.waxed().unaffected(), Blocks.COPPER_TRAPDOOR.waxed().exposed(), Blocks.COPPER_TRAPDOOR.waxed().weathered(), Blocks.COPPER_TRAPDOOR.waxed().oxidized()
		}) {
			TRAPDOORS.put(copper, COPPER_TRAPDOOR);
		}
	}

	private Windows() {
	}

	/** Both halves of a door with windows, because the half without them is what you climb up to get there. */
	static boolean hasHoles(Block block) {
		return DOORS.containsKey(block) || TRAPDOORS.containsKey(block);
	}

	/** Whether there are holes to see through in this door half or trapdoor. */
	public static boolean hasWindows(BlockState state) {
		return isHoledDoor(state) || isHoledTrapdoor(state);
	}

	/** Whether this very half of a door has holes in it. */
	static boolean isHoledDoor(BlockState state) {
		Door door = DOORS.get(state.getBlock());
		return door != null && holes(door, state).length > 0;
	}

	static boolean isHoledTrapdoor(BlockState state) {
		return TRAPDOORS.containsKey(state.getBlock());
	}

	private static String[] holes(Door door, BlockState state) {
		return state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER ? door.top : door.bottom;
	}

	static VoxelShape door(BlockState state) {
		boolean open = state.getValue(DoorBlock.OPEN);
		boolean right = state.getValue(DoorBlock.HINGE) == DoorHingeSide.RIGHT;
		// A right hinge mirrors the texture, and opening the door mirrors it once more.
		boolean mirrored = right != open;
		// Drawn like the model, standing along the west side.
		VoxelShape panel = pierce(TinyShapes.box(0, 0, 0, 3, 16, 16), holes(DOORS.get(state.getBlock()), state), (column, row) -> {
			int z = mirrored ? 15 - column : column;
			return TinyShapes.box(0, 15 - row, z, 3, 16 - row, z + 1);
		});
		Direction facing = state.getValue(DoorBlock.FACING);
		Direction front = !open ? facing.getCounterClockWise() : right ? facing.getOpposite() : facing;
		return TinyShapes.turn(panel, front);
	}

	static VoxelShape trapdoor(BlockState state) {
		String[] holes = TRAPDOORS.get(state.getBlock());
		boolean top = state.getValue(TrapDoorBlock.HALF) == Half.TOP;
		VoxelShape drawn;
		if (state.getValue(TrapDoorBlock.OPEN)) {
			// Standing along the south side, upside down when it hangs from the bottom edge. Its two sides show the
			// texture mirrored, so only what is a hole on both goes all the way through.
			drawn = pierce(TinyShapes.box(0, 0, 13, 16, 16, 16), holes, (column, row) -> {
				int y = top ? 15 - row : row;
				return holes[row].charAt(15 - column) == '#' ? TinyShapes.box(column, y, 13, column + 1, y + 1, 16) : Shapes.empty();
			});
		} else {
			int bottom = top ? 13 : 0;
			drawn = pierce(
				TinyShapes.box(0, bottom, 0, 16, bottom + 3, 16), holes,
				(column, row) -> TinyShapes.box(column, bottom, 15 - row, column + 1, bottom + 3, 16 - row)
			);
		}
		return TinyShapes.turn(drawn, state.getValue(TrapDoorBlock.FACING));
	}

	private interface Hole {
		VoxelShape at(int column, int row);
	}

	private static VoxelShape pierce(VoxelShape panel, String[] holes, Hole hole) {
		VoxelShape taken = Shapes.empty();
		for (int row = 0; row < holes.length; row++) {
			for (int column = 0; column < holes[row].length(); column++) {
				if (holes[row].charAt(column) == '#') {
					taken = Shapes.joinUnoptimized(taken, hole.at(column, row), BooleanOp.OR);
				}
			}
		}
		return Shapes.join(panel, taken, BooleanOp.ONLY_FIRST);
	}
}
