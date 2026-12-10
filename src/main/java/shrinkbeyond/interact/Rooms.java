package shrinkbeyond.interact;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.TrialSpawnerBlock;
import net.minecraft.world.level.block.WaterloggedTransparentBlock;
import net.minecraft.world.level.block.VaultBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Blocks with a hole to walk or climb into. */
public final class Rooms {
	/** The holes of a carved face as seen from the front, top row first. Everything below the mouth is floor. */
	private static final String[] FACE = {
		"................",
		"................",
		"....##....#.....",
		"....###..###....",
		"...####..####...",
		"...####..####...",
		"...####..#####..",
		"....##....####..",
		"................",
		"...#.#..#..#.#..",
		"..############..",
		"..#############.",
	};

	/**
	 * The ground floor of a maze seen from above, north first, with a way out in the middle of each side. Dots are
	 * open, three pixels high.
	 */
	private static final String[] DOWNSTAIRS = {
		"#######..#######",
		"#.........#....#",
		"#.........#....#",
		"#..##########..#",
		"#....########..#",
		"#....########..#",
		"#..##########..#",
		".........#......",
		".........#......",
		"#..##########..#",
		"#....########..#",
		"#....########..#",
		"#..##########..#",
		"#..............#",
		"#..............#",
		"#######..#######",
	};

	/** The floor half way up. Two flights of stairs lead here, one from below and one on to the block above. */
	private static final String[] UPSTAIRS = {
		"################",
		"#.......#......#",
		"#.......#......#",
		"####..#######..#",
		"###...######...#",
		"###...######...#",
		"####..#######..#",
		"#..............#",
		"#..............#",
		"#..##########..#",
		"#......#####...#",
		"#......#####...#",
		"#..##########..#",
		"#..............#",
		"#..............#",
		"################",
	};

	/** One wall of a monster spawner as its texture shows it. Dots are the gaps. */
	private static final String[] CAGE = {
		"################",
		"#.#..##..##..#.#",
		"#.#...#..#...#.#",
		"################",
		"####..#..#..####",
		"####..#..#..####",
		"#.#..######..#.#",
		"################",
		"#.#..######..#.#",
		"#.##.######.##.#",
		"#.#...####...#.#",
		"################",
		"#.#...#..#...#.#",
		"###..##..##..###",
		"#.#...#..#...#.#",
		"################",
	};

	/** The holes of a copper grate, with two of them near the floor opened up into doorways. */
	private static final String[] GRATE = {
		"################",
		"###.##.##.##.###",
		"##...###...###.#",
		"###.##.##.##.###",
		"#.###...###...##",
		"###.##.##.##.###",
		"##...###...###.#",
		"###.##.##.##.###",
		"#.###...###...##",
		"###.##.##.##.###",
		"##...###...###.#",
		"###.##.##.##.###",
		"#.......###...##",
		"##...#.##.#...##",
		"##...###.......#",
		"################",
	};

	/** The gaps near the floor are only a pixel high, so the bars above and below two of them give way. */
	private static final String[] TRIAL_CAGE = {
		"################",
		"################",
		"#.#....##....#.#",
		"################",
		"#...#..##..#...#",
		"##....####....##",
		"###..######..###",
		"################",
		"###..######..###",
		"################",
		"##..#.####.#..##",
		"#.#....##....#.#",
		"#####..##..#####",
		"#...#..##..#...#",
		"#####..##..#####",
		"################",
	};

	/** A vault stands on a base of three pixels. The lowest gaps reach down to the floor of its cage. */
	private static final String[] VAULT_FRONT = {
		"################",
		"################",
		"################",
		"################",
		"##...######...##",
		"##...######...##",
		"################",
		"##...######...##",
		"##...######...##",
		"################",
		"##...######...##",
		"##...######...##",
		"##...######...##",
		"################",
		"################",
		"################",
	};

	private static final String[] OMINOUS_VAULT_FRONT = {
		"################",
		"################",
		"################",
		"################",
		"################",
		"################",
		"################",
		"################",
		"##.##########.##",
		"################",
		"##...######...##",
		"##...######...##",
		"##...######...##",
		"################",
		"################",
		"################",
	};

	private static final String[] VAULT_SIDE = {
		"################",
		"################",
		"################",
		"################",
		"###..#....#..###",
		"###..#....#..###",
		"################",
		"###..#....#..###",
		"###..#....#..###",
		"################",
		"###..#....#..###",
		"###..#....#..###",
		"###..#....#..###",
		"################",
		"################",
		"################",
	};

	private Rooms() {
	}

	public static void register() {
		TinyShapes.room(state -> state.is(Blocks.CARVED_PUMPKIN), Rooms::pumpkin, state -> Blocks.PUMPKIN.defaultBlockState());
		// The inside of a lantern glows.
		TinyShapes.room(state -> state.is(Blocks.JACK_O_LANTERN), Rooms::pumpkin, state -> Blocks.OCHRE_FROGLIGHT.defaultBlockState());
		TinyShapes.room(state -> state.is(Blocks.BOOKSHELF), state -> bookshelf(), state -> Blocks.OAK_PLANKS.defaultBlockState());
		TinyShapes.room(state -> state.is(Blocks.HONEYCOMB_BLOCK) || state.is(Blocks.SPONGE) || state.is(Blocks.WET_SPONGE), state -> maze());
		TinyShapes.room(state -> state.is(Blocks.LOOM), Rooms::loom, state -> Blocks.OAK_PLANKS.defaultBlockState());
		TinyShapes.room(state -> state.is(Blocks.JUKEBOX), state -> jukebox(), state -> Blocks.JUNGLE_PLANKS.defaultBlockState());
		TinyShapes.room(Bunks::hasBunks, Bunks::shape, state -> Blocks.SPRUCE_PLANKS.defaultBlockState());
		// Cages look the part already.
		TinyShapes.gaps(state -> state.is(Blocks.SPAWNER), state -> cage(CAGE, CAGE, 1));
		// The only blocks of this class are the copper grates.
		TinyShapes.gaps(state -> state.getBlock() instanceof WaterloggedTransparentBlock, state -> cage(GRATE, GRATE, 1));
		TinyShapes.gaps(state -> state.getBlock() instanceof TrialSpawnerBlock, state -> cage(TRIAL_CAGE, TRIAL_CAGE, 1));
		TinyShapes.gaps(state -> state.getBlock() instanceof VaultBlock, Rooms::vault);
		Bunks.register();
	}

	private static VoxelShape pumpkin(BlockState state) {
		List<VoxelShape> holes = new ArrayList<>();
		holes.add(TinyShapes.box(2, 4, 2, 14, 14, 14));
		for (int row = 0; row < FACE.length; row++) {
			for (int column = 0; column < FACE[row].length(); column++) {
				if (FACE[row].charAt(column) == '#') {
					// Seen from the front, the left side is the east.
					holes.add(TinyShapes.box(15 - column, 15 - row, 0, 16 - column, 16 - row, 2));
				}
			}
		}
		return TinyShapes.turn(TinyShapes.carve(holes.toArray(VoxelShape[]::new)), state.getValue(HorizontalDirectionalBlock.FACING));
	}

	/** A missing book on every side leads behind the books. Bookshelves in a row line up. */
	private static VoxelShape bookshelf() {
		VoxelShape gap = TinyShapes.box(7, 1, 0, 9, 6, 2);
		return TinyShapes.carve(
			TinyShapes.box(2, 1, 2, 14, 7, 14),
			gap, TinyShapes.turn(gap, Direction.SOUTH), TinyShapes.turn(gap, Direction.EAST), TinyShapes.turn(gap, Direction.WEST)
		);
	}

	/**
	 * Two floors and the stairs between them. Every block of it is the same, so openings meet on all sides: the second
	 * flight leaves through the top and comes in through the floor of the block above.
	 */
	private static VoxelShape maze() {
		List<VoxelShape> holes = new ArrayList<>();
		for (int z = 0; z < 16; z++) {
			for (int x = 0; x < 16; x++) {
				if (DOWNSTAIRS[z].charAt(x) == '.') {
					holes.add(TinyShapes.box(x, 1, z, x + 1, 4, z + 1));
				}
				if (UPSTAIRS[z].charAt(x) == '.') {
					holes.add(TinyShapes.box(x, 9, z, x + 1, 12, z + 1));
				}
			}
		}
		for (int x = 5; x <= 11; x++) {
			step(holes, x, x - 3, 4);
			step(holes, x, 21 - x, 10);
		}
		return TinyShapes.carve(all(holes));
	}

	/** One step of a flight: a pixel long, two wide, with room to jump on it. Above the block it goes on at the bottom. */
	private static void step(List<VoxelShape> holes, int x, int floor, int z) {
		for (int y = floor; y < floor + 3; y++) {
			holes.add(TinyShapes.box(x, y % 16, z, x + 1, y % 16 + 1, z + 2));
		}
	}

	/** A low door where the front is dark. */
	private static VoxelShape loom(BlockState state) {
		VoxelShape shape = TinyShapes.carve(TinyShapes.box(2, 1, 0, 14, 5, 1), TinyShapes.box(2, 1, 1, 14, 8, 14));
		return TinyShapes.turn(shape, state.getValue(HorizontalDirectionalBlock.FACING));
	}

	/**
	 * In through the slot for the discs, with stairs under it to get down and up again. Only the back part of the slot
	 * is open, where the stairs are high enough that dropping in does not hurt.
	 */
	private static VoxelShape jukebox() {
		List<VoxelShape> stairs = new ArrayList<>();
		stairs.add(TinyShapes.box(3, 1, 1, 5, 2, 3));
		stairs.add(TinyShapes.box(5, 1, 1, 7, 3, 3));
		for (int z = 1; z <= 12; z++) {
			stairs.add(TinyShapes.box(7, 1, z, 9, z + 3, z + 1));
		}
		VoxelShape hollow = TinyShapes.carve(TinyShapes.box(1, 1, 1, 15, 15, 15), TinyShapes.box(7, 15, 9, 9, 16, 13));
		return Shapes.or(hollow, stairs.toArray(VoxelShape[]::new));
	}

	/** A hollow block with the gaps of its textures in the four walls. The floor and the top stay closed. */
	private static VoxelShape cage(String[] front, String[] side, int floor) {
		VoxelShape inside = TinyShapes.box(1, floor, 1, 15, 15, 15);
		VoxelShape sideGaps = gaps(side);
		return TinyShapes.carve(
			inside, gaps(front),
			TinyShapes.turn(sideGaps, Direction.SOUTH), TinyShapes.turn(sideGaps, Direction.EAST), TinyShapes.turn(sideGaps, Direction.WEST)
		);
	}

	/** The gaps in the north wall. */
	private static VoxelShape gaps(String[] wall) {
		List<VoxelShape> holes = new ArrayList<>();
		for (int row = 0; row < 16; row++) {
			for (int column = 0; column < 16; column++) {
				if (wall[row].charAt(column) == '.') {
					holes.add(TinyShapes.box(15 - column, 15 - row, 0, 16 - column, 16 - row, 1));
				}
			}
		}
		return all(holes);
	}

	private static VoxelShape vault(BlockState state) {
		String[] front = state.getValue(VaultBlock.OMINOUS) ? OMINOUS_VAULT_FRONT : VAULT_FRONT;
		return TinyShapes.turn(cage(front, VAULT_SIDE, 3), state.getValue(VaultBlock.FACING));
	}

	/** Many small boxes as one shape, much faster than taking them out one by one. */
	private static VoxelShape all(List<VoxelShape> boxes) {
		VoxelShape shape = Shapes.empty();
		for (VoxelShape box : boxes) {
			shape = Shapes.joinUnoptimized(shape, box, BooleanOp.OR);
		}
		return shape;
	}
}
