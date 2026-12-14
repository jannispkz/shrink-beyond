package shrinkbeyond.home;

import net.minecraft.world.item.DyeColor;
import java.util.List;
import net.minecraft.util.Util;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import shrinkbeyond.home.HomeStyle.Wood;

/** Homes that stand out in a meadow by themselves. */
final class HomeCamps {
	private HomeCamps() {
	}

	static void build(HomePlan plan, HomeStyle style) {
		switch (style.random().nextInt(3)) {
			case 0 -> tent(plan, style);
			case 1 -> toadstool(plan, style);
			default -> hut(plan, style);
		}
	}

	/** A tent, and a fire with something to sit on around it. */
	private static void tent(HomePlan plan, HomeStyle style) {
		Wood wood = style.wood();
		for (int z = 1; z <= 7; z++) {
			for (int up = 0; up < 4; up++) {
				Block cloth = up == 1 && z > 1 && z < 7 ? Blocks.WOOL.pick(DyeColor.WHITE) : style.cloth();
				plan.put(1 + up, up, z, cloth);
				plan.put(7 - up, up, z, cloth);
			}
		}
		// The back of it is closed.
		for (int up = 0; up < 3; up++) {
			plan.fill(2 + up, up, 1, 6 - up, up, 1, style.cloth());
		}
		plan.bed(4, 0, 2, Direction.NORTH, style.bed());
		plan.put(2, 0, 2, HomeRooms.barrel());

		plan.put(11, 0, 10, Blocks.CAMPFIRE);
		for (int i = 0; i < 3; i++) {
			plan.lying(9 + i, 0, 13, wood.log(), Direction.Axis.X);
			plan.lying(14, 0, 9 + i, wood.log(), Direction.Axis.Z);
		}
		plan.chest(10, 0, 3, Direction.SOUTH);
		plan.put(11, 0, 3, Blocks.CRAFTING_TABLE);
		plan.put(13, 0, 3, Blocks.HAY_BLOCK);
		plan.put(9, 0, 7, wood.fence());
		plan.put(9, 1, 7, wood.fence());
		plan.put(9, 2, 7, Blocks.LANTERN);
	}

	/** A toadstool with a door in it, and the bed up in the cap. */
	private static void toadstool(HomePlan plan, HomeStyle style) {
		RandomSource random = style.random();
		Wood wood = style.wood();
		for (int x = 0; x <= 15; x++) {
			for (int z = 0; z <= 13; z++) {
				double far = Math.hypot(x - 7.5, z - 6.5);
				if (far < 4.3) {
					plan.put(x, 0, z, wood.planks());
					for (int y = 1; y <= 6; y++) {
						if (far > 3.2) {
							plan.put(x, y, z, Blocks.MUSHROOM_STEM);
						}
					}
				}
				for (int y = 6; y <= 12; y++) {
					double up = (y - 6) / 6.3;
					double wide = 7.4 * Math.sqrt(1.0 - up * up);
					double room = y > 10 ? 0.0 : 6.0 * Math.sqrt(1.0 - (y - 6) / 4.9 * (y - 6) / 4.9);
					if (far < wide && (y == 6 ? far > 4.2 : far >= room)) {
						plan.put(x, y, z, random.nextInt(9) == 0 ? Blocks.WOOL.pick(DyeColor.WHITE) : Blocks.RED_MUSHROOM_BLOCK);
					} else if (y == 6 && far <= 4.2) {
						plan.put(x, y, z, wood.planks());
					}
				}
			}
		}
		plan.ladder(7, 1, 6, 4, Direction.SOUTH);
		plan.chest(6, 1, 4, Direction.SOUTH);
		plan.put(9, 1, 4, Blocks.CRAFTING_TABLE);
		plan.put(10, 1, 8, wood.planks());
		plan.put(10, 2, 8, style.plant());
		plan.put(5, 1, 8, HomeRooms.barrel());
		plan.fill(7, 1, 6, 8, 1, 7, style.rug());
		plan.fill(4, 2, 6, 4, 3, 7, Blocks.GLASS_PANE);
		plan.fill(11, 2, 6, 11, 3, 7, Blocks.GLASS_PANE);
		plan.dig(7, 1, 10, 7, 2, 10);
		plan.door(7, 1, 10, wood.door(), Direction.NORTH);
		plan.hang(8, 5, 7);

		plan.bed(10, 7, 5, Direction.NORTH, style.bed());
		plan.put(11, 7, 5, wood.planks());
		plan.put(11, 8, 5, Blocks.LANTERN);
		plan.put(4, 7, 6, Blocks.BOOKSHELF);
		plan.put(4, 7, 7, Blocks.BOOKSHELF);
		plan.fill(6, 7, 7, 8, 7, 8, style.rug());

		plan.put(9, 5, 11, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
		for (int z = 11; z <= 14; z++) {
			plan.put(7, 0, z, Blocks.GRAVEL);
		}
		plan.stairs(7, 0, 15, wood.stairs(), Direction.NORTH);
		yard(plan, style, 1, 12, 5, 15);
		yard(plan, style, 9, 12, 14, 15);
	}

	/** A bit of grass with flowers and a low fence on two sides. */
	private static void yard(HomePlan plan, HomeStyle style, int fromX, int fromZ, int toX, int toZ) {
		RandomSource random = style.random();
		for (int x = fromX; x <= toX; x++) {
			for (int z = fromZ; z <= toZ; z++) {
				if (!plan.isFree(x, 0, z)) {
					continue;
				}
				plan.put(x, 0, z, Blocks.GRASS_BLOCK);
				if (z == toZ) {
					plan.put(x, 1, z, style.wood().fence());
				} else if (random.nextInt(3) > 0) {
					plan.put(x, 1, z, random.nextInt(3) == 0 ? Blocks.SHORT_GRASS : style.flower());
				}
			}
		}
	}

	/** A little house of its own, with a loft under the roof and something growing next to it. */
	private static void hut(HomePlan plan, HomeStyle style) {
		RandomSource random = style.random();
		Wood wood = style.wood();
		Block wall = Util.getRandom(List.of(Blocks.DYED_TERRACOTTA.pick(DyeColor.WHITE), Blocks.CALCITE, wood.planks(), Blocks.COBBLESTONE, Blocks.BRICKS), random);
		Wood roof = Util.getRandom(HomeStyle.WOODS, random);
		plan.fill(1, 0, 2, 10, 0, 9, wood.planks());
		plan.fill(1, 1, 2, 10, 4, 9, wall);
		for (int x : new int[] {1, 10}) {
			plan.fill(x, 1, 2, x, 4, 2, wood.log());
			plan.fill(x, 1, 9, x, 4, 9, wood.log());
			for (int up = 0; up < 5; up++) {
				plan.fill(x, 5 + up, 2 + up, x, 5 + up, 9 - up, wall);
			}
		}
		plan.dig(2, 1, 3, 9, 4, 8);
		plan.fill(2, 5, 3, 5, 5, 8, wood.planks());
		for (int up = 0; up < 5; up++) {
			for (int x = 0; x <= 11; x++) {
				plan.stairs(x, 5 + up, 1 + up, roof.stairs(), Direction.SOUTH);
				plan.stairs(x, 5 + up, 10 - up, roof.stairs(), Direction.NORTH);
			}
		}
		plan.fill(5, 1, 5, 5, 4, 5, wood.log());
		plan.ladder(6, 1, 5, 5, Direction.EAST);

		plan.put(2, 1, 3, HomeRooms.barrel());
		plan.put(3, 1, 3, Blocks.CRAFTING_TABLE);
		plan.put(9, 1, 3, HomeRooms.front(Blocks.FURNACE));
		plan.put(8, 1, 3, HomeRooms.water());
		plan.put(9, 1, 4, Blocks.BOOKSHELF);
		HomeRooms.table(plan, wood, 8, 1, 6);
		plan.put(2, 1, 8, wood.planks());
		plan.put(2, 2, 8, style.plant());
		plan.fill(3, 1, 5, 4, 1, 7, style.rug());
		plan.bed(2, 6, 5, Direction.NORTH, style.bed());
		plan.chest(3, 6, 4, Direction.SOUTH);
		plan.torch(2, 3, 5, Direction.EAST);
		plan.put(8, 4, 3, Blocks.WALL_TORCH.defaultBlockState());
		plan.hang(7, 6, 5);

		plan.dig(6, 1, 9, 6, 2, 9);
		plan.door(6, 1, 9, wood.door(), Direction.NORTH);
		plan.fill(3, 2, 9, 4, 3, 9, Blocks.GLASS_PANE);
		plan.fill(8, 2, 9, 9, 3, 9, Blocks.GLASS_PANE);
		plan.fill(10, 2, 5, 10, 3, 6, Blocks.GLASS_PANE);
		plan.fill(1, 7, 5, 1, 7, 6, Blocks.GLASS_PANE);
		plan.fill(9, 5, 3, 9, 10, 3, Blocks.BRICKS);
		plan.put(9, 11, 3, Blocks.CAMPFIRE);

		for (int z = 10; z <= 14; z++) {
			plan.put(6, 0, z, Blocks.GRAVEL);
		}
		plan.stairs(6, 0, 15, wood.stairs(), Direction.NORTH);
		for (int x = 0; x <= 14; x++) {
			for (int z = 2; z <= 14; z++) {
				if (z >= 10 || x >= 11) {
					if (plan.isFree(x, 0, z)) {
						plan.put(x, 0, z, Blocks.GRASS_BLOCK);
					}
					if (x == 0 || x == 14 || z == 14 || z == 2) {
						plan.put(x, 1, z, wood.fence());
					} else if (x != 6 && random.nextInt(3) == 0) {
						plan.put(x, 1, z, random.nextBoolean() ? style.flower() : Blocks.SHORT_GRASS);
					}
				}
			}
		}
		for (int z = 4; z <= 9; z++) {
			for (int x = 12; x <= 13; x++) {
				BlockState crop = (x == 12 ? Blocks.CARROTS : Blocks.WHEAT).defaultBlockState().setValue(BlockStateProperties.AGE_7, 3 + random.nextInt(5));
				plan.put(x, 0, z, Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7));
				plan.put(x, 1, z, crop);
			}
		}
		plan.put(6, 1, 14, wood.gate().defaultBlockState().setValue(FenceGateBlock.FACING, Direction.NORTH).setValue(FenceGateBlock.OPEN, true));
		plan.put(7, 2, 14, Blocks.LANTERN);
	}
}
