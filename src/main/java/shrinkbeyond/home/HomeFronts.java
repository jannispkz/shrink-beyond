package shrinkbeyond.home;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Util;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.BeetrootBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import shrinkbeyond.home.HomeStyle.Wood;

/** How homes look from outside: a mouse hole in a room, and a front door with a garden out in the open. */
final class HomeFronts {
	/** One bed of a garden, next to its path. */
	private interface Plot {
		/** @param x the side that is nearest to the path, going away from it by {@code out} */
		void plant(HomePlan plan, HomeStyle style, int x, int out, int z);
	}

	private static final List<Plot> PLOTS = List.of(
		HomeFronts::flowers, HomeFronts::flowers, HomeFronts::vegetables, HomeFronts::vegetables, HomeFronts::woodpile, HomeFronts::bench, HomeFronts::tree,
		HomeFronts::pumpkins, HomeFronts::well, HomeFronts::fire
	);

	private HomeFronts() {
	}

	/** Just big enough to slip in by, and round at the top. */
	static void hole(HomePlan plan, HomeStyle style) {
		plan.dig(7, 0, 14, 9, 2, 15);
		plan.dig(8, 3, 14, 8, 3, 15);
		for (int x = 7; x <= 9; x++) {
			plan.put(x, 0, 14, style.wood().planks());
			plan.stairs(x, 0, 15, style.wood().stairs(), Direction.NORTH);
		}
	}

	/** A door, windows where there is a room behind them, and a step when there is no garden to come from. */
	static void door(HomePlan plan, HomeStyle style, boolean garden) {
		Wood wood = style.wood();
		plan.dig(8, 1, 14, 8, 2, 15);
		plan.put(8, 0, 14, wood.planks());
		if (garden) {
			plan.put(8, 0, 15, wood.planks());
		} else {
			plan.dig(8, 0, 15, 8, 0, 15);
			plan.stairs(8, 0, 15, wood.stairs(), Direction.NORTH);
		}
		plan.fill(7, 1, 15, 7, 3, 15, wood.log());
		plan.fill(9, 1, 15, 9, 3, 15, wood.log());
		plan.put(8, 3, 15, wood.log());
		plan.door(8, 1, 14, wood.door(), Direction.NORTH);
		boolean upper = window(plan, style, 3, 8, garden) | window(plan, style, 11, 8, garden);
		if (!upper) {
			window(plan, style, 7, 8, garden);
		}
		window(plan, style, 3, 2, garden);
		window(plan, style, 12, 2, garden);
	}

	private static boolean window(HomePlan plan, HomeStyle style, int x, int y, boolean garden) {
		for (int i = 0; i < 4; i++) {
			if (!plan.isFree(x + (i & 1), y + (i >> 1), 13)) {
				return false;
			}
		}
		plan.dig(x, y, 14, x + 1, y + 1, 15);
		plan.fill(x, y, 14, x + 1, y + 1, 14, Blocks.GLASS_PANE);
		if (garden) {
			shutter(plan, style, x - 1, y, Direction.SOUTH);
			shutter(plan, style, x + 2, y, Direction.SOUTH);
			if (y < 5) {
				for (int i = 0; i < 2; i++) {
					plan.put(x + i, y - 1, 16, Blocks.ROOTED_DIRT);
					plan.put(x + i, y, 16, style.flower());
					plan.put(x + i, y - 1, 17, open(style, Direction.SOUTH));
				}
			}
		}
		return true;
	}

	private static void shutter(HomePlan plan, HomeStyle style, int x, int y, Direction away) {
		plan.put(x, y, 16, open(style, away));
		plan.put(x, y + 1, 16, open(style, away));
	}

	private static BlockState open(HomeStyle style, Direction away) {
		return style.wood().trapdoor().defaultBlockState().setValue(TrapDoorBlock.OPEN, true).setValue(TrapDoorBlock.FACING, away);
	}

	/** A path from the door to a gate, with something growing on both sides of it and a fence around it all. */
	static void garden(HomePlan plan, HomeStyle style) {
		RandomSource random = style.random();
		Wood wood = style.wood();
		for (int x = 1; x <= 14; x++) {
			for (int z = 16; z <= 28; z++) {
				plan.put(x, 0, z, Blocks.GRASS_BLOCK);
			}
		}
		Block path = Util.getRandom(List.of(Blocks.GRAVEL, Blocks.COBBLESTONE, Blocks.DIRT_PATH, Blocks.STONE_BRICKS, wood.planks()), random);
		boolean wide = random.nextBoolean();
		for (int z = 16; z <= 28; z++) {
			plan.put(8, 0, z, path);
			if (wide && z < 28) {
				plan.put(7, 0, z, path);
			}
		}
		plan.stairs(8, 0, 29, wood.stairs(), Direction.NORTH);

		for (int z = 17; z <= 28; z++) {
			plan.put(1, 1, z, wood.fence());
			plan.put(14, 1, z, wood.fence());
		}
		for (int x = 1; x <= 14; x++) {
			plan.put(x, 1, 28, wood.fence());
		}
		plan.put(8, 1, 28, wood.gate().defaultBlockState().setValue(FenceGateBlock.FACING, Direction.NORTH).setValue(FenceGateBlock.OPEN, true));
		plan.put(7, 2, 28, Blocks.LANTERN);
		plan.put(9, 2, 28, Blocks.LANTERN);

		porch(plan, style);
		List<Plot> plots = new ArrayList<>(PLOTS);
		Util.shuffle(plots, random);
		Plot left = plots.get(0);
		Plot right = plots.get(1) == left ? plots.get(2) : plots.get(1);
		left.plant(plan, style, 5, -1, 19);
		right.plant(plan, style, 10, 1, 19);
		for (int i = 0; i < 16; i++) {
			int x = 2 + random.nextInt(12);
			int z = 18 + random.nextInt(10);
			if (x != 7 && x != 8 && plan.isFree(x, 1, z) && plan.get(x, 0, z).is(Blocks.GRASS_BLOCK)) {
				plan.put(x, 1, z, random.nextInt(3) == 0 ? style.flower() : Blocks.SHORT_GRASS);
			}
		}
	}

	private static void porch(HomePlan plan, HomeStyle style) {
		Wood wood = style.wood();
		if (style.chance(2)) {
			// Two posts and a little roof.
			for (int x : new int[] {6, 10}) {
				plan.fill(x, 1, 18, x, 3, 18, wood.fence());
			}
			for (int x = 6; x <= 10; x++) {
				plan.stairs(x, 4, 18, wood.stairs(), Direction.NORTH);
				plan.put(x, 4, 17, wood.planks());
				plan.put(x, 4, 16, wood.planks());
			}
			plan.put(7, 3, 17, hanging());
		} else {
			for (int x = 6; x <= 10; x++) {
				plan.stairs(x, 4, 16, wood.stairs(), Direction.NORTH);
			}
			plan.put(6, 3, 16, hanging());
			plan.put(10, 3, 16, hanging());
		}
		plan.put(8, 1, 16, style.rug());
	}

	private static BlockState hanging() {
		return Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true);
	}

	// What can be next to the path, in 4 across and 8 along

	private static void flowers(HomePlan plan, HomeStyle style, int x, int out, int z) {
		RandomSource random = style.random();
		Block one = style.flower();
		Block other = style.flower();
		for (int i = 0; i < 4; i++) {
			for (int along = 0; along < 8; along++) {
				if (random.nextInt(4) > 0) {
					plan.put(x + i * out, 1, z + along, (along & 2) == 0 ? one : other);
				}
			}
		}
		Block tall = Util.getRandom(List.of(Blocks.ROSE_BUSH, Blocks.PEONY, Blocks.LILAC, Blocks.SUNFLOWER), random);
		for (int along = 0; along < 8; along += 2) {
			plan.put(x + 3 * out, 1, z + along, tall.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER));
			plan.put(x + 3 * out, 2, z + along, tall.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
		}
	}

	private static void vegetables(HomePlan plan, HomeStyle style, int x, int out, int z) {
		RandomSource random = style.random();
		List<Block> crops = new ArrayList<>(List.of(Blocks.WHEAT, Blocks.CARROTS, Blocks.POTATOES, Blocks.BEETROOTS));
		Util.shuffle(crops, random);
		for (int i = 0; i < 4; i++) {
			CropBlock crop = (CropBlock) crops.get(i);
			for (int along = 0; along < 8; along++) {
				plan.put(x + i * out, 0, z + along, Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE, FarmlandBlock.MAX_MOISTURE));
				int most = crop instanceof BeetrootBlock ? BeetrootBlock.MAX_AGE : CropBlock.MAX_AGE;
				plan.put(x + i * out, 1, z + along, crop.getStateForAge(most - random.nextInt(most)));
			}
		}
		if (random.nextBoolean()) {
			int at = x + 2 * out;
			plan.put(at, 1, z + 4, style.wood().fence());
			plan.put(at, 2, z + 4, Blocks.HAY_BLOCK);
			plan.put(at, 3, z + 4, Blocks.CARVED_PUMPKIN);
		}
	}

	private static void woodpile(HomePlan plan, HomeStyle style, int x, int out, int z) {
		Block log = style.wood().log();
		for (int along = 0; along < 4; along++) {
			int far = x + 3 * out;
			plan.lying(far, 1, z + along, log, Direction.Axis.X);
			plan.lying(far - out, 1, z + along, log, Direction.Axis.X);
			if (along > 0) {
				plan.lying(far, 2, z + along, log, Direction.Axis.X);
			}
		}
		plan.put(x + out, 1, z + 6, log);
		plan.put(x + 3 * out, 1, z + 6, Blocks.CRAFTING_TABLE);
		plan.put(x, 0, z + 6, Blocks.COARSE_DIRT);
		plan.put(x + out, 0, z + 5, Blocks.COARSE_DIRT);
		plan.put(x + 2 * out, 0, z + 6, Blocks.COARSE_DIRT);
	}

	private static void bench(HomePlan plan, HomeStyle style, int x, int out, int z) {
		Wood wood = style.wood();
		Direction away = out < 0 ? Direction.WEST : Direction.EAST;
		for (int along = 1; along <= 3; along++) {
			plan.stairs(x + 3 * out, 1, z + along, wood.stairs(), away);
		}
		plan.put(x + out, 1, z + 2, wood.fence());
		plan.put(x + out, 2, z + 2, wood.plate());
		plan.put(x + 3 * out, 1, z + 5, Blocks.COMPOSTER);
		for (int i = 0; i < 4; i++) {
			plan.put(x + i * out, 1, z + 7, style.flower());
		}
	}

	private static void tree(HomePlan plan, HomeStyle style, int x, int out, int z) {
		BlockState leaves = style.wood().leaves().defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
		int middle = x + out;
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				for (int up = 3; up <= 6; up++) {
					int far = Math.abs(dx) + Math.abs(dz) + (up > 4 ? up - 3 : 0);
					if (far <= 3) {
						plan.put(middle + dx, up, z + 4 + dz, leaves);
					}
				}
			}
		}
		plan.fill(middle, 1, z + 4, middle, 4, z + 4, style.wood().log());
		plan.stairs(middle, 1, z + 2, style.wood().stairs(), Direction.SOUTH);
	}

	private static void pumpkins(HomePlan plan, HomeStyle style, int x, int out, int z) {
		RandomSource random = style.random();
		Block fruit = random.nextBoolean() ? Blocks.PUMPKIN : Blocks.MELON;
		for (int i = 0; i < 4; i++) {
			for (int along = 0; along < 8; along++) {
				boolean row = (along & 1) == 0;
				plan.put(x + i * out, 0, z + along, row ? Blocks.COARSE_DIRT : Blocks.ROOTED_DIRT);
				if (random.nextInt(4) == 0) {
					plan.put(x + i * out, 1, z + along, fruit);
				} else if (random.nextInt(4) == 0) {
					plan.put(x + i * out, 1, z + along, Blocks.FERN);
				}
			}
		}
		plan.facing(x + out, 1, z + 5, Blocks.JACK_O_LANTERN, Direction.SOUTH);
	}

	private static void well(HomePlan plan, HomeStyle style, int x, int out, int z) {
		Wood wood = style.wood();
		int middle = x + out;
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				plan.put(middle + dx, 1, z + 3 + dz, Blocks.COBBLESTONE);
				plan.put(middle + dx, 4, z + 3 + dz, wood.slab());
			}
		}
		plan.put(middle, 1, z + 3, HomeRooms.water());
		for (int dx : new int[] {-1, 1}) {
			plan.fill(middle + dx, 2, z + 3, middle + dx, 3, z + 3, wood.fence());
		}
		plan.put(middle, 3, z + 3, Blocks.IRON_CHAIN);
		plan.put(middle + out, 1, z + 6, HomeRooms.barrel());
	}

	private static void fire(HomePlan plan, HomeStyle style, int x, int out, int z) {
		Block log = style.wood().log();
		int middle = x + out;
		plan.fill(Math.min(middle - 1, middle + 1), 0, z + 2, middle + 1, 0, z + 4, Blocks.COARSE_DIRT);
		plan.put(middle, 1, z + 3, Blocks.CAMPFIRE);
		for (int i = -1; i <= 1; i++) {
			plan.lying(middle + i, 1, z + 1, log, Direction.Axis.X);
			plan.lying(middle + i, 1, z + 6, log, Direction.Axis.X);
		}
		plan.put(x + 3 * out, 1, z + 7, Blocks.HAY_BLOCK);
	}
}
