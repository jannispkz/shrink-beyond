package shrinkbeyond.home;

import net.minecraft.world.item.DyeColor;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Util;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.GrindstoneBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import shrinkbeyond.home.HomeStyle.Wood;

/**
 * What homes look like inside that are dug into a block. The way in is at the front, at 8 across and 1 up, so nothing
 * stands from 7 to 9 there.
 */
final class HomeRooms {
	private interface Room {
		/** @param hole whether the way in is an open hole, instead of a door */
		void build(HomePlan plan, HomeStyle style, boolean hole);
	}

	private static final List<Room> ROOMS = List.of(
		HomeRooms::cottage, HomeRooms::library, HomeRooms::smithy, HomeRooms::mushrooms, HomeRooms::brewery, HomeRooms::family, HomeRooms::hall,
		HomeRooms::burrow, HomeRooms::mine
	);

	private HomeRooms() {
	}

	static void build(HomePlan plan, HomeStyle style, boolean hole) {
		Util.getRandom(ROOMS, style.random()).build(plan, style, hole);
	}

	/** A kitchen with a bedroom above it. */
	private static void cottage(HomePlan plan, HomeStyle style, boolean hole) {
		RandomSource random = style.random();
		Wood wood = style.wood();
		plan.dig(2, 1, 2, 13, 11, 13);
		plan.fill(2, 0, 2, 13, 0, 13, wood.planks());
		plan.fill(2, 6, 2, 13, 6, hole ? 7 : 13, wood.planks());
		if (hole) {
			// Half a floor, to look down from.
			for (int x = 2; x <= 12; x++) {
				plan.put(x, 7, 7, wood.fence());
			}
		}
		plan.ladder(13, 1, 6, 7, Direction.WEST);

		List<BlockState> work = new ArrayList<>(List.of(
			Blocks.CRAFTING_TABLE.defaultBlockState(), front(Blocks.FURNACE), Blocks.BOOKSHELF.defaultBlockState(), barrel(), water(), front(Blocks.SMOKER),
			Blocks.CARTOGRAPHY_TABLE.defaultBlockState(), Blocks.COMPOSTER.defaultBlockState()
		));
		Util.shuffle(work, random);
		for (int i = 0; i < 5; i++) {
			plan.put(2 + i, 1, 2, work.get(i));
		}
		table(plan, wood, 10, 1, 4);
		plan.put(2, 1, 12, wood.planks());
		plan.put(2, 2, 12, style.plant());
		plan.fill(6, 1, 7, 9, 1, 10, style.rug());

		plan.bed(3, 7, 2, Direction.NORTH, style.bed());
		if (style.chance(2)) {
			plan.bed(5, 7, 2, Direction.NORTH, style.otherBed());
		}
		plan.put(4, 7, 2, wood.planks());
		plan.put(4, 8, 2, Blocks.LANTERN);
		plan.chest(9, 7, 2, Direction.SOUTH);
		plan.fill(11, 7, 2, 12, 7, 2, Blocks.BOOKSHELF);
		plan.torch(2, 3, 8, Direction.EAST);
		plan.torch(13, 3, 4, Direction.WEST);
		plan.hang(8, 10, 5);
	}

	/** Books from the floor to the ceiling, with a way along them halfway up. */
	private static void library(HomePlan plan, HomeStyle style, boolean hole) {
		Wood wood = style.wood();
		plan.dig(1, 1, 1, 14, 14, 13);
		plan.fill(1, 0, 1, 14, 0, 13, wood.planks());
		plan.fill(1, 6, 1, 14, 6, 4, wood.planks());
		plan.fill(1, 6, 5, 3, 6, 11, wood.planks());
		plan.fill(12, 6, 5, 14, 6, 11, wood.planks());
		for (int x = 3; x <= 12; x++) {
			plan.put(x, 7, 4, wood.fence());
		}
		for (int z = 5; z <= 11; z++) {
			plan.put(3, 7, z, wood.fence());
			plan.put(12, 7, z, wood.fence());
		}
		for (int x : new int[] {1, 2, 13, 14}) {
			plan.put(x, 7, 11, wood.fence());
		}

		for (int floor : new int[] {1, 7}) {
			plan.fill(1, floor, 1, 14, floor + 4, 1, Blocks.BOOKSHELF);
			plan.fill(1, floor, 2, 1, floor + 4, 9, Blocks.BOOKSHELF);
			plan.fill(14, floor, 2, 14, floor + 4, 9, Blocks.BOOKSHELF);
		}
		for (int x : new int[] {1, 5, 10, 14}) {
			plan.fill(x, 1, 1, x, 13, 1, wood.log());
		}
		for (int z : new int[] {5, 9}) {
			plan.fill(1, 1, z, 1, 12, z, wood.log());
			plan.fill(14, 1, z, 14, 12, z, wood.log());
		}
		plan.ladder(8, 1, 6, 2, Direction.SOUTH);

		// A desk with the light on.
		for (int x = 4; x <= 6; x++) {
			plan.board(x, 1, 7, wood.slab());
		}
		plan.candles(4, 2, 7, Blocks.CANDLE, 3);
		plan.put(6, 2, 7, style.plant());
		plan.stairs(5, 1, 8, wood.stairs(), Direction.SOUTH);
		plan.put(11, 1, 7, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.SOUTH));
		plan.put(13, 1, 2, Blocks.CARTOGRAPHY_TABLE);
		plan.fill(7, 1, 4, 10, 1, 5, style.rug());
		plan.bed(14, 1, 11, Direction.NORTH, style.bed());
		plan.put(1, 1, 12, barrel());
		plan.put(1, 2, 12, style.plant());

		plan.chest(2, 7, 10, Direction.NORTH);
		plan.torch(5, 4, 2, Direction.SOUTH);
		plan.torch(10, 4, 2, Direction.SOUTH);
		plan.torch(2, 10, 5, Direction.EAST);
		plan.torch(13, 10, 5, Direction.WEST);
		plan.hang(7, 9, 8);
		plan.hang(8, 10, 8);
	}

	/** A workshop with a big fire, and somewhere to sleep up by the roof where it is warm. */
	private static void smithy(HomePlan plan, HomeStyle style, boolean hole) {
		RandomSource random = style.random();
		Wood wood = style.wood();
		plan.dig(1, 1, 1, 14, 13, 13);
		List<Block> stones = List.of(Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.COBBLESTONE, Blocks.ANDESITE);
		for (int x = 1; x <= 14; x++) {
			for (int z = 1; z <= 13; z++) {
				plan.put(x, 0, z, Util.getRandom(stones, random));
			}
		}

		plan.fill(4, 1, 1, 9, 4, 2, Blocks.BRICKS);
		plan.fill(5, 5, 1, 8, 6, 1, Blocks.BRICKS);
		plan.fill(6, 7, 1, 7, 13, 1, Blocks.BRICKS);
		plan.dig(5, 1, 2, 8, 2, 2);
		plan.dig(6, 1, 1, 7, 3, 1);
		plan.put(6, 1, 1, Blocks.CAMPFIRE);
		plan.put(7, 1, 1, Blocks.CAMPFIRE);
		plan.put(5, 1, 1, front(Blocks.BLAST_FURNACE));
		plan.put(8, 1, 1, front(Blocks.FURNACE));
		plan.put(3, 1, 1, Blocks.COAL_BLOCK);
		plan.fill(1, 1, 1, 2, 1, 2, Blocks.COAL_BLOCK);
		plan.put(1, 2, 1, Blocks.COAL_BLOCK);

		plan.facing(6, 1, 6, Blocks.ANVIL, Direction.EAST);
		plan.put(4, 1, 7, Blocks.GRINDSTONE.defaultBlockState().setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.FLOOR).setValue(GrindstoneBlock.FACING, Direction.EAST));
		plan.put(10, 1, 2, water());
		plan.put(12, 1, 1, Blocks.SMITHING_TABLE);
		plan.put(13, 1, 1, Blocks.CRAFTING_TABLE);
		plan.put(14, 1, 1, barrel());
		plan.put(14, 2, 1, barrel());
		plan.put(1, 1, 6, Blocks.CUT_COPPER.weathering().unaffected());
		plan.put(1, 1, 7, Blocks.CUT_COPPER.weathering().unaffected());
		plan.put(1, 2, 7, Blocks.COPPER_BLOCK.weathering().unaffected());
		for (int i = 0; i < 3; i++) {
			plan.lying(1, 1, 9 + i, wood.log(), Direction.Axis.X);
		}
		plan.lying(1, 2, 10, wood.log(), Direction.Axis.X);

		plan.fill(10, 7, 6, 14, 7, 13, wood.planks());
		plan.fill(10, 1, 6, 10, 6, 6, wood.log());
		plan.fill(10, 1, 13, 10, 6, 13, wood.log());
		for (int z = 6; z <= 13; z++) {
			plan.put(10, 8, z, wood.fence());
		}
		plan.put(11, 8, 6, wood.fence());
		plan.put(12, 8, 6, wood.fence());
		plan.ladder(14, 1, 7, 5, Direction.WEST);
		plan.bed(14, 8, 13, Direction.SOUTH, style.bed());
		plan.chest(14, 8, 9, Direction.WEST);
		plan.fill(12, 8, 10, 12, 8, 12, style.rug());
		plan.put(11, 8, 13, wood.planks());
		plan.put(11, 9, 13, Blocks.LANTERN);
		plan.torch(14, 4, 9, Direction.WEST);
		plan.torch(1, 4, 9, Direction.EAST);
		plan.hang(4, 8, 8);
	}

	/** A cave with moss on the floor, where the mushrooms have grown big. The bed is on top of one. */
	private static void mushrooms(HomePlan plan, HomeStyle style, boolean hole) {
		RandomSource random = style.random();
		for (int x = 1; x <= 14; x++) {
			for (int z = 1; z <= 13; z++) {
				for (int y = 0; y <= 13; y++) {
					double across = (x - 7.5) / 7.0;
					double deep = (z - 7.0) / 6.8;
					double up = Math.max(0, y - 1) / 12.5;
					if (across * across + deep * deep + up * up < 1.05 || x >= 7 && x <= 9 && y <= 3 && z > 7) {
						if (y > 0) {
							plan.dig(x, y, z, x, y, z);
						} else {
							plan.put(x, 0, z, random.nextInt(4) == 0 ? Blocks.PODZOL : random.nextInt(6) == 0 ? Blocks.MYCELIUM : Blocks.MOSS_BLOCK);
						}
					}
				}
			}
		}

		cap(plan, 4, 6, 5, Blocks.RED_MUSHROOM_BLOCK, true);
		plan.ladder(5, 1, 6, 5, Direction.EAST);
		plan.bed(3, 7, 4, Direction.NORTH, style.bed());
		plan.put(5, 7, 3, Blocks.LANTERN);
		cap(plan, 11, 4, 4, Blocks.BROWN_MUSHROOM_BLOCK, false);

		plan.put(7, 1, 1, Blocks.CRAFTING_TABLE);
		plan.put(8, 1, 1, barrel());
		plan.put(8, 2, 1, Util.getRandom(List.of(Blocks.POTTED_RED_MUSHROOM, Blocks.POTTED_BROWN_MUSHROOM), random));
		plan.put(9, 1, 1, Blocks.BOOKSHELF);
		plan.put(2, 1, 9, Blocks.COMPOSTER);
		plan.chest(13, 1, 7, Direction.WEST);
		plan.board(10, 1, 5, style.wood().slab());
		plan.candles(10, 2, 5, Blocks.CANDLE, 3);
		plan.stairs(9, 1, 5, style.wood().stairs(), Direction.WEST);
		plan.hang(8, 9, 8);
		for (int i = 0; i < 26; i++) {
			int x = 2 + random.nextInt(12);
			int z = 2 + random.nextInt(11);
			boolean way = x >= 7 && x <= 9 && z > 8 || x >= 5 && x <= 7 && z >= 4 && z <= 6;
			if (!way && plan.isFree(x, 1, z) && !plan.isFree(x, 0, z)) {
				// Only podzol and mycelium keep mushrooms happy with a light on.
				if (random.nextBoolean()) {
					plan.put(x, 0, z, Blocks.PODZOL);
					plan.put(x, 1, z, random.nextBoolean() ? Blocks.RED_MUSHROOM : Blocks.BROWN_MUSHROOM);
				} else {
					plan.put(x, 1, z, random.nextInt(3) == 0 ? Blocks.FERN : Blocks.MOSS_CARPET);
				}
			}
		}
	}

	private static void cap(HomePlan plan, int x, int top, int z, Block cap, boolean round) {
		plan.fill(x, 1, z, x, top - 1, z, Blocks.MUSHROOM_STEM);
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
				boolean corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
				if (!corner) {
					plan.put(x + dx, top, z + dz, cap);
					if (round && edge) {
						plan.put(x + dx, top - 1, z + dz, cap);
					}
				}
			}
		}
	}

	/** A dark room with a pot on the fire and shelves full of odd things. */
	private static void brewery(HomePlan plan, HomeStyle style, boolean hole) {
		RandomSource random = style.random();
		Wood wood = style.wood();
		plan.dig(1, 1, 1, 14, 13, 13);
		plan.fill(1, 0, 1, 14, 0, 13, Blocks.DARK_OAK_PLANKS);
		plan.fill(1, 6, 1, 14, 6, 5, Blocks.DARK_OAK_PLANKS);
		for (int x = 1; x <= 12; x++) {
			plan.put(x, 7, 5, Blocks.DARK_OAK_FENCE);
		}
		for (int i = 0; i < 6; i++) {
			if (i > 0) {
				plan.fill(13, 1, 11 - i, 14, i, 11 - i, Blocks.DARK_OAK_PLANKS);
			}
			plan.stairs(13, 1 + i, 11 - i, Blocks.DARK_OAK_STAIRS, Direction.NORTH);
			plan.stairs(14, 1 + i, 11 - i, Blocks.DARK_OAK_STAIRS, Direction.NORTH);
		}

		plan.put(5, 1, 8, Blocks.CAMPFIRE);
		plan.put(5, 2, 8, water());
		plan.fill(1, 1, 1, 10, 1, 1, wood.planks());
		plan.put(4, 1, 1, barrel());
		plan.put(8, 1, 1, Blocks.BOOKSHELF);
		plan.put(2, 2, 1, Blocks.BREWING_STAND);
		plan.put(6, 2, 1, Blocks.BREWING_STAND);
		plan.candles(4, 2, 1, Blocks.DYED_CANDLE.pick(DyeColor.PURPLE), 4);
		plan.candles(9, 2, 1, Blocks.DYED_CANDLE.pick(DyeColor.PURPLE), 2);
		List<Block> odd = List.of(
			Blocks.POTTED_RED_MUSHROOM, Blocks.POTTED_BROWN_MUSHROOM, Blocks.POTTED_ALLIUM, Blocks.POTTED_FERN, Blocks.POTTED_DEAD_BUSH, Blocks.POTTED_WITHER_ROSE,
			Blocks.AMETHYST_CLUSTER, Blocks.POTTED_CRIMSON_FUNGUS, Blocks.POTTED_WARPED_FUNGUS
		);
		for (int x = 1; x <= 10; x++) {
			plan.board(x, 3, 1, Blocks.DARK_OAK_SLAB);
			if (random.nextInt(3) > 0) {
				plan.put(x, 4, 1, Util.getRandom(odd, random));
			}
		}
		plan.fill(1, 1, 4, 1, 3, 7, Blocks.BOOKSHELF);
		plan.put(1, 4, 5, style.plant());
		plan.put(1, 1, 9, Blocks.PUMPKIN);
		plan.put(1, 1, 10, Blocks.COMPOSTER);
		plan.fill(7, 1, 7, 10, 1, 9, Blocks.CARPET.pick(DyeColor.PURPLE));

		plan.bed(2, 7, 1, Direction.NORTH, Blocks.BED.pick(DyeColor.PURPLE));
		plan.put(3, 7, 1, wood.planks());
		plan.candles(3, 8, 1, Blocks.DYED_CANDLE.pick(DyeColor.PURPLE), 3);
		plan.fill(5, 7, 2, 7, 7, 3, style.rug());
		plan.chest(8, 7, 1, Direction.SOUTH);
		plan.fill(10, 7, 1, 11, 8, 1, Blocks.BOOKSHELF);
		plan.put(1, 13, 1, Blocks.COBWEB);
		plan.hang(9, 9, 8);
		plan.hang(4, 8, 11);
		plan.torch(1, 10, 3, Direction.EAST);
	}

	/** Three floors, with beds for four and one long table. */
	private static void family(HomePlan plan, HomeStyle style, boolean hole) {
		RandomSource random = style.random();
		Wood wood = style.wood();
		plan.dig(1, 1, 1, 14, 14, 13);
		for (int floor : new int[] {0, 5, 10}) {
			plan.fill(1, floor, 1, 14, floor, 13, wood.planks());
		}
		plan.ladder(14, 1, 10, 8, Direction.WEST);

		plan.put(1, 1, 1, barrel());
		plan.put(2, 1, 1, front(Blocks.FURNACE));
		plan.put(3, 1, 1, front(Blocks.SMOKER));
		plan.put(4, 1, 1, Blocks.CRAFTING_TABLE);
		plan.put(5, 1, 1, water());
		plan.board(6, 1, 1, wood.slab());
		plan.put(6, 2, 1, style.plant());
		for (int x = 1; x <= 5; x++) {
			plan.board(x, 3, 1, wood.slab());
		}
		for (int x = 3; x <= 8; x++) {
			plan.board(x, 1, 6, wood.slab());
			plan.stairs(x, 1, 5, wood.stairs(), Direction.NORTH);
			plan.stairs(x, 1, 7, wood.stairs(), Direction.SOUTH);
		}
		plan.put(4, 2, 6, Blocks.CAKE);
		plan.candles(6, 2, 6, Blocks.CANDLE, 2);
		plan.put(12, 1, 1, Blocks.LOOM);
		plan.put(13, 1, 1, Blocks.BOOKSHELF);
		plan.put(14, 1, 1, Blocks.BOOKSHELF);
		plan.hang(5, 4, 3);
		plan.hang(11, 4, 8);

		for (int i = 0; i < 4; i++) {
			plan.bed(1, 6, 2 + 3 * i, Direction.WEST, Util.getRandom(List.of(style.bed(), style.otherBed(), Blocks.BED.pick(DyeColor.LIME), Blocks.BED.pick(DyeColor.MAGENTA)), random));
			if (i < 3) {
				plan.put(1, 6, 3 + 3 * i, wood.planks());
			}
		}
		plan.candles(1, 7, 6, Blocks.CANDLE, 1);
		plan.put(1, 7, 3, style.plant());
		plan.fill(5, 6, 4, 9, 6, 9, style.rug());
		plan.put(7, 6, 1, style.cloth());
		plan.put(8, 6, 1, Blocks.BOOKSHELF);
		plan.put(9, 6, 1, Blocks.NOTE_BLOCK);
		plan.hang(8, 9, 6);

		plan.chest(4, 11, 1, Direction.SOUTH);
		for (int i = 0; i < 12; i++) {
			int x = 1 + random.nextInt(12);
			int z = random.nextBoolean() ? 1 : 12 + random.nextInt(2);
			if (plan.isFree(x, 11, z) && (x < 3 || x > 5)) {
				plan.put(x, 11, z, Util.getRandom(List.of(barrel(), Blocks.HAY_BLOCK.defaultBlockState(), style.cloth().defaultBlockState(), Blocks.BOOKSHELF.defaultBlockState()), random));
			}
		}
		plan.put(1, 14, 1, Blocks.COBWEB);
		plan.hang(7, 13, 7);
	}

	/** A hall for someone who has done well, with wide stairs and a chandelier. */
	private static void hall(HomePlan plan, HomeStyle style, boolean hole) {
		Wood wood = style.wood();
		plan.dig(1, 1, 1, 14, 14, 13);
		plan.checkered(1, 0, 1, 14, 13, Blocks.POLISHED_ANDESITE, Blocks.POLISHED_DIORITE);
		plan.fill(1, 6, 1, 14, 6, 3, wood.planks());
		plan.fill(1, 6, 4, 4, 6, 11, wood.planks());
		plan.fill(11, 6, 4, 14, 6, 11, wood.planks());
		for (int x : new int[] {4, 11}) {
			for (int z = 4; z <= 11; z++) {
				plan.put(x, 7, z, wood.fence());
			}
			plan.fill(x, 1, 11, x, 5, 11, wood.log());
			plan.fill(x, 1, 4, x, 5, 4, wood.log());
		}
		for (int i = 0; i < 3; i++) {
			plan.put(4 + i, 7, 3, wood.fence());
			plan.put(11 - i, 7, 3, wood.fence());
			plan.put(1 + i, 7, 11, wood.fence());
			plan.put(12 + i, 7, 11, wood.fence());
		}
		plan.put(10, 7, 3, wood.fence());
		for (int i = 0; i < 6; i++) {
			for (int x = 7; x <= 9; x++) {
				if (i > 0) {
					plan.fill(x, 1, 9 - i, x, i, 9 - i, wood.planks());
				}
				plan.stairs(x, 1 + i, 9 - i, wood.stairs(), Direction.NORTH);
			}
		}
		plan.dig(9, 7, 3, 9, 7, 3);
		plan.fill(hole ? 7 : 8, 1, 10, hole ? 9 : 8, 1, 13, style.rug());

		// Under the galleries: a table on the one side, something to read on the other.
		for (int z = 6; z <= 8; z++) {
			plan.board(2, 1, z, wood.slab());
			plan.stairs(3, 1, z, wood.stairs(), Direction.EAST);
			plan.stairs(1, 1, z, wood.stairs(), Direction.WEST);
		}
		plan.candles(2, 2, 7, Blocks.CANDLE, 3);
		plan.put(1, 1, 1, front(Blocks.SMOKER));
		plan.put(2, 1, 1, Blocks.CRAFTING_TABLE);
		plan.put(3, 1, 1, barrel());
		plan.put(4, 1, 1, water());
		plan.fill(14, 1, 5, 14, 3, 9, Blocks.BOOKSHELF);
		plan.stairs(12, 1, 6, wood.stairs(), Direction.SOUTH);
		plan.put(14, 1, 12, wood.planks());
		plan.put(14, 2, 12, style.plant());
		plan.put(1, 1, 12, wood.planks());
		plan.put(1, 2, 12, style.plant());

		plan.bed(1, 7, 5, Direction.WEST, style.bed());
		plan.bed(1, 7, 7, Direction.WEST, style.bed());
		plan.put(1, 7, 6, wood.planks());
		plan.candles(1, 8, 6, Blocks.CANDLE, 2);
		plan.chest(14, 7, 5, Direction.WEST);
		plan.fill(14, 7, 8, 14, 8, 9, Blocks.BOOKSHELF);
		plan.put(5, 7, 1, style.plant());
		plan.put(10, 7, 1, style.plant());

		plan.put(8, 11, 9, wood.fence());
		for (int up = 12; up <= 14; up++) {
			plan.put(8, up, 9, Blocks.IRON_CHAIN);
		}
		for (Direction side : Direction.Plane.HORIZONTAL) {
			plan.put(8 + side.getStepX(), 11, 9 + side.getStepZ(), wood.fence());
			plan.hang(8 + side.getStepX(), 10, 9 + side.getStepZ());
		}
		plan.torch(5, 4, 4, Direction.EAST);
		plan.torch(13, 4, 11, Direction.WEST);
	}

	/** Round all over and low, with a fire in the parlour and the beds behind a round door. */
	private static void burrow(HomePlan plan, HomeStyle style, boolean hole) {
		RandomSource random = style.random();
		Wood wood = style.wood();
		for (int x = 1; x <= 14; x++) {
			for (int y = 0; y <= 9; y++) {
				if (!isRound(x, y)) {
					continue;
				}
				for (int z = 1; z <= 13; z++) {
					boolean beam = y > 0 && (z == 3 || z == 9 || z == 13) && !isRound(x, y + 1) | !isRound(x - 1, y) | !isRound(x + 1, y);
					if (y == 0) {
						plan.put(x, y, z, wood.planks());
					} else if (beam) {
						plan.put(x, y, z, wood.log());
					} else if (z == 6) {
						plan.put(x, y, z, wood.planks());
					} else {
						plan.dig(x, y, z, x, y, z);
					}
				}
			}
		}
		plan.dig(7, 1, 6, 9, 3, 6);
		plan.dig(8, 4, 6, 8, 4, 6);

		// The parlour.
		plan.fill(3, 1, 7, 5, 4, 7, Blocks.BRICKS);
		plan.fill(4, 5, 7, 4, 7, 7, Blocks.BRICKS);
		plan.dig(4, 1, 7, 4, 2, 7);
		plan.put(4, 1, 7, Blocks.CAMPFIRE);
		plan.fill(3, 1, 8, 5, 1, 9, style.rug());
		plan.stairs(3, 1, 10, wood.stairs(), Direction.SOUTH);
		plan.stairs(5, 1, 10, wood.stairs(), Direction.SOUTH);
		plan.put(4, 1, 11, wood.planks());
		plan.put(4, 2, 11, style.plant());
		plan.put(12, 1, 7, barrel());
		plan.put(13, 1, 7, barrel());
		plan.put(13, 2, 7, barrel());
		plan.put(11, 1, 7, Blocks.CRAFTING_TABLE);
		plan.put(13, 1, 8, front(Blocks.SMOKER, Direction.WEST));
		plan.put(13, 1, 10, Blocks.BOOKSHELF);
		plan.put(13, 1, 11, Blocks.BOOKSHELF);
		plan.hang(8, 6, 10);

		// The room behind it.
		plan.bed(4, 1, 1, Direction.NORTH, style.bed());
		plan.put(5, 1, 1, wood.planks());
		plan.put(5, 2, 1, style.plant());
		plan.bed(11, 1, 1, Direction.NORTH, style.otherBed());
		plan.chest(8, 1, 1, Direction.SOUTH);
		plan.fill(6, 1, 3, 10, 1, 4, style.rug());
		plan.put(2, 1, 2, Blocks.BOOKSHELF);
		plan.put(13, 1, 2, barrel());
		plan.hang(8, 6, 4);
		for (int i = 0; i < 14; i++) {
			int x = 3 + random.nextInt(10);
			int z = 1 + random.nextInt(13);
			int top = plan.ceiling(x, 3, z) - 1;
			if (plan.isFree(x, 3, z) && plan.isFree(x, top, z) && !plan.isBuilt(x, top + 1, z)) {
				plan.put(x, top, z, Blocks.HANGING_ROOTS);
			}
		}
	}

	private static boolean isRound(int x, int y) {
		double across = (x - 7.5) / 6.9;
		double up = Math.max(0, y - 1) / 8.3;
		return across * across + up * up < 1.0;
	}

	/** Dug by somebody who hoped for more: props, rails, and a little ore in the walls. */
	private static void mine(HomePlan plan, HomeStyle style, boolean hole) {
		RandomSource random = style.random();
		Wood wood = style.wood();
		plan.dig(2, 1, 2, 13, 5, 13);
		plan.dig(4, 6, 2, 11, 6, 12);
		plan.fill(2, 0, 2, 13, 0, 13, Blocks.COARSE_DIRT);
		plan.fill(6, 0, 1, 10, 0, 13, Blocks.GRAVEL);
		plan.dig(2, 7, 2, 13, 12, 8);
		plan.fill(2, 7, 2, 13, 7, 8, wood.planks());
		List<Block> found = List.of(Blocks.COAL_ORE, Blocks.COAL_ORE, Blocks.COPPER_ORE, Blocks.IRON_ORE, Blocks.STONE, Blocks.STONE, Blocks.COBBLESTONE, Blocks.COBBLESTONE, Blocks.TUFF);
		for (int y = 1; y <= 5; y++) {
			for (int along = 2; along <= 13; along++) {
				plan.put(along, y, 1, Util.getRandom(found, random));
				plan.put(1, y, along, Util.getRandom(found, random));
				plan.put(14, y, along, Util.getRandom(found, random));
			}
		}
		plan.dig(7, 1, 1, 9, 2, 1);

		for (int z : new int[] {4, 10}) {
			plan.fill(4, 1, z, 4, 4, z, wood.fence());
			plan.fill(11, 1, z, 11, 4, z, wood.fence());
			plan.fill(4, 5, z, 11, 5, z, wood.planks());
			plan.torch(4, 3, z + 1, Direction.SOUTH);
		}
		for (int z = 1; z <= 12; z++) {
			plan.put(8, 1, z, Blocks.RAIL);
		}
		plan.put(2, 1, 2, barrel());
		plan.put(3, 1, 2, barrel());
		plan.put(2, 2, 2, barrel());
		plan.put(2, 1, 5, Blocks.CRAFTING_TABLE);
		plan.put(2, 1, 6, front(Blocks.FURNACE, Direction.EAST));
		plan.put(2, 1, 7, Blocks.STONECUTTER);
		plan.put(13, 1, 11, Blocks.RAW_COPPER_BLOCK);
		plan.put(13, 1, 12, Blocks.COBBLESTONE);
		plan.put(13, 2, 12, Blocks.COBBLESTONE);
		plan.put(12, 1, 12, Blocks.COAL_BLOCK);

		plan.ladder(13, 1, 7, 7, Direction.WEST);
		plan.bed(3, 8, 2, Direction.NORTH, style.bed());
		plan.put(4, 8, 2, wood.planks());
		plan.put(4, 9, 2, Blocks.LANTERN);
		plan.chest(7, 8, 2, Direction.SOUTH);
		plan.put(9, 8, 2, Blocks.BOOKSHELF);
		plan.put(10, 8, 2, Blocks.CARTOGRAPHY_TABLE);
		table(plan, wood, 6, 8, 6);
		plan.fill(4, 8, 4, 8, 8, 4, style.rug());
		plan.hang(9, 10, 6);
		plan.hang(6, 5, 7);
	}

	/** Something small to eat at, with two chairs. */
	static void table(HomePlan plan, Wood wood, int x, int y, int z) {
		plan.put(x, y, z, wood.fence());
		plan.put(x, y + 1, z, wood.plate());
		plan.stairs(x - 1, y, z, wood.stairs(), Direction.WEST);
		plan.stairs(x + 1, y, z, wood.stairs(), Direction.EAST);
	}

	static BlockState front(Block block) {
		return front(block, Direction.SOUTH);
	}

	static BlockState front(Block block, Direction front) {
		return block.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, front);
	}

	static BlockState barrel() {
		return Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP);
	}

	static BlockState water() {
		return Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3);
	}
}
