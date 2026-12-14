package shrinkbeyond.home;

import net.minecraft.world.item.DyeColor;
import java.util.List;
import net.minecraft.util.Util;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import shrinkbeyond.home.HomeStyle.Wood;

/** Homes in the floor under a bed, where nobody ever looks. The way in is from above, close to the front. */
final class HomeDens {
	private HomeDens() {
	}

	static void build(HomePlan plan, HomeStyle style) {
		switch (style.random().nextInt(3)) {
			case 0 -> cellar(plan, style);
			case 1 -> borrowers(plan, style);
			default -> pillows(plan, style);
		}
	}

	/** Stairs from the front down to a floor, with a frame around the top of them. */
	private static void stairs(HomePlan plan, Wood wood, int floor) {
		plan.fill(5, 15, 10, 9, 15, 15, wood.log());
		plan.dig(6, floor + 1, 11, 8, 15, 14);
		for (int y = 15; y > floor; y--) {
			for (int x = 6; x <= 8; x++) {
				plan.stairs(x, y, y - 1, wood.stairs(), Direction.SOUTH);
				if (y - 1 > floor) {
					plan.fill(x, floor + 1, y - 1, x, y - 1, y - 1, wood.planks());
				}
			}
		}
	}

	/** A room to live in, and one to sleep in below it. */
	private static void cellar(HomePlan plan, HomeStyle style) {
		Wood wood = style.wood();
		plan.dig(1, 1, 1, 14, 6, 13);
		plan.dig(1, 8, 1, 14, 14, 13);
		plan.fill(1, 0, 1, 14, 0, 13, Blocks.STONE_BRICKS);
		plan.fill(1, 7, 1, 14, 7, 13, wood.planks());
		stairs(plan, wood, 7);
		plan.ladder(1, 1, 7, 3, Direction.EAST);

		plan.put(3, 8, 1, HomeRooms.barrel());
		plan.put(4, 8, 1, HomeRooms.front(Blocks.FURNACE));
		plan.put(5, 8, 1, Blocks.CRAFTING_TABLE);
		plan.put(6, 8, 1, HomeRooms.water());
		HomeRooms.table(plan, wood, 12, 8, 4);
		plan.fill(14, 8, 8, 14, 10, 11, Blocks.BOOKSHELF);
		plan.stairs(12, 8, 10, wood.stairs(), Direction.WEST);
		plan.fill(2, 8, 7, 4, 8, 10, style.rug());
		plan.put(1, 8, 12, wood.planks());
		plan.put(1, 9, 12, style.plant());
		plan.hang(3, 12, 8);
		plan.hang(11, 12, 7);
		plan.torch(8, 11, 1, Direction.SOUTH);

		plan.bed(5, 1, 1, Direction.NORTH, style.bed());
		plan.put(6, 1, 1, wood.planks());
		plan.put(6, 2, 1, Blocks.LANTERN);
		plan.bed(7, 1, 1, Direction.NORTH, style.otherBed());
		plan.chest(11, 1, 1, Direction.SOUTH);
		for (int x = 2; x <= 13; x += 2) {
			plan.put(x, 1, 13, HomeRooms.barrel());
			plan.lying(x + 1, 1, 13, wood.log(), Direction.Axis.Z);
		}
		plan.put(2, 2, 13, HomeRooms.barrel());
		plan.put(13, 1, 6, Blocks.HAY_BLOCK);
		plan.put(13, 2, 6, Blocks.HAY_BLOCK);
		plan.put(13, 1, 7, Blocks.HAY_BLOCK);
		plan.fill(5, 1, 5, 9, 1, 7, style.rug());
		plan.torch(14, 4, 9, Direction.WEST);
		plan.torch(1, 4, 9, Direction.EAST);
	}

	/** One high room by a long ladder, full of what has been borrowed upstairs. */
	private static void borrowers(HomePlan plan, HomeStyle style) {
		RandomSource random = style.random();
		Wood wood = style.wood();
		plan.dig(1, 1, 1, 14, 14, 13);
		plan.fill(1, 0, 1, 14, 0, 13, wood.planks());
		plan.fill(5, 15, 11, 10, 15, 15, wood.log());
		plan.dig(6, 1, 14, 9, 15, 14);
		plan.dig(6, 15, 12, 9, 15, 14);
		plan.ladder(7, 1, 15, 14, Direction.NORTH);
		plan.ladder(8, 1, 15, 14, Direction.NORTH);

		List<Block> borrowed = List.of(
			style.cloth(), Blocks.HAY_BLOCK, Blocks.BOOKSHELF, Blocks.BARREL, Blocks.MELON, Blocks.PUMPKIN, Blocks.CUT_COPPER.weathering().unaffected(), Blocks.HONEYCOMB_BLOCK, Blocks.NOTE_BLOCK,
			style.cloth(), Blocks.BARREL, Blocks.COAL_BLOCK, Blocks.DRIED_KELP_BLOCK
		);
		// The heaps are highest in the corners.
		for (int x = 1; x <= 14; x++) {
			for (int z = 1; z <= 6; z++) {
				int corner = Math.min(x - 1, 14 - x) + z - 1;
				int high = Math.max(0, 4 - corner - random.nextInt(2));
				for (int y = 1; y <= high; y++) {
					plan.put(x, y, z, Util.getRandom(borrowed, random));
				}
			}
		}
		plan.put(10, 1, 4, Blocks.CRAFTING_TABLE);
		HomeRooms.table(plan, wood, 4, 1, 9);
		plan.fill(7, 1, 7, 9, 1, 11, style.rug());

		plan.fill(1, 7, 1, 14, 7, 5, wood.planks());
		plan.fill(1, 7, 6, 3, 7, 9, wood.planks());
		for (int x = 4; x <= 14; x++) {
			plan.put(x, 8, 5, wood.fence());
		}
		for (int z = 6; z <= 9; z++) {
			plan.put(3, 8, z, wood.fence());
		}
		plan.put(4, 8, 5, wood.fence());
		plan.put(3, 8, 5, Blocks.AIR);
		plan.ladder(1, 1, 7, 10, Direction.EAST);
		plan.bed(13, 8, 1, Direction.NORTH, style.bed());
		plan.bed(11, 8, 1, Direction.NORTH, style.otherBed());
		plan.put(12, 8, 1, wood.planks());
		plan.put(12, 9, 1, Blocks.LANTERN);
		plan.chest(5, 8, 1, Direction.SOUTH);
		plan.put(7, 8, 1, Blocks.BOOKSHELF);
		plan.put(8, 8, 1, Blocks.BOOKSHELF);
		plan.put(8, 9, 1, style.plant());
		plan.hang(5, 10, 9);
		plan.hang(11, 11, 9);
		plan.torch(14, 4, 9, Direction.WEST);
	}

	/** A low room that is nearly all cushions, cloth and candles. */
	private static void pillows(HomePlan plan, HomeStyle style) {
		RandomSource random = style.random();
		Wood wood = style.wood();
		plan.dig(1, 9, 1, 14, 14, 13);
		List<Block> colours = List.of(style.cloth(), style.cloth(), Blocks.WOOL.pick(DyeColor.WHITE), Blocks.WOOL.pick(DyeColor.PINK), Blocks.WOOL.pick(DyeColor.YELLOW), Blocks.WOOL.pick(DyeColor.LIGHT_BLUE));
		for (int x = 1; x <= 14; x++) {
			for (int z = 1; z <= 13; z++) {
				plan.put(x, 8, z, Util.getRandom(colours, random));
			}
		}
		stairs(plan, wood, 8);
		// Cloth over the far corner, with the beds under it.
		for (int x = 9; x <= 14; x++) {
			plan.put(x, 12, 1, style.cloth());
			plan.put(x, 12, 2, style.cloth());
			plan.put(x, 12, 3, Blocks.WOOL.pick(DyeColor.WHITE));
			plan.put(x, 12, 4, style.cloth());
		}
		plan.fill(9, 9, 4, 9, 11, 4, wood.fence());
		plan.bed(11, 9, 1, Direction.NORTH, style.bed());
		plan.bed(13, 9, 1, Direction.NORTH, style.otherBed());
		plan.put(12, 9, 1, Blocks.BOOKSHELF);
		plan.candles(12, 10, 1, Blocks.CANDLE, 2);

		plan.fill(1, 9, 1, 5, 11, 1, Blocks.BOOKSHELF);
		plan.put(3, 10, 1, HomeRooms.barrel());
		plan.put(2, 12, 1, style.plant());
		plan.candles(4, 12, 1, Blocks.CANDLE, 3);
		plan.chest(1, 9, 5, Direction.EAST);
		plan.put(3, 9, 9, wood.planks());
		plan.put(3, 10, 9, Blocks.CAKE);
		plan.stairs(2, 9, 9, wood.stairs(), Direction.WEST);
		plan.stairs(3, 9, 10, wood.stairs(), Direction.SOUTH);
		plan.put(12, 9, 9, Blocks.NOTE_BLOCK);
		plan.put(13, 9, 11, style.cloth());
		plan.put(12, 9, 12, style.cloth());
		plan.put(13, 9, 12, style.cloth());
		plan.put(13, 10, 12, style.cloth());
		plan.hang(4, 13, 7);
		plan.hang(11, 13, 8);
	}
}
