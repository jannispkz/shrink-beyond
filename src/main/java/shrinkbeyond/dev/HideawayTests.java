package shrinkbeyond.dev;

import static shrinkbeyond.dev.Testing.EMPTY;
import static shrinkbeyond.dev.Testing.pixel;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.VaultBlock;
import net.minecraft.world.level.block.WallSkullBlock;
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.PixelActions;

/** Spots are counted in pixels from the corner of the test area. Blocks under test stand on a floor, two blocks up. */
@GameTestHolder(ShrinkBeyond.ID)
public class HideawayTests {
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);
	private static final int GROUND = 32;

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 5; x++) {
			for (int z = 0; z < 5; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	private static BlockPos spot(BlockPos block, int x, int y, int z) {
		return new BlockPos(block.getX() * 16 + x, block.getY() * 16 + y, block.getZ() * 16 + z);
	}

	/** The middle of a spot just outside one side of the block under test, on the ground. */
	private static BlockPos outside(Direction side, int along) {
		int x = side == Direction.WEST ? -4 : side == Direction.EAST ? 19 : along;
		int z = side == Direction.NORTH ? -4 : side == Direction.SOUTH ? 19 : along;
		return spot(BLOCK, x, 0, z);
	}

	/**
	 * Everywhere a tiny player can get to on foot from a spot, jumping at most a pixel. Fails when there is a spot to
	 * get into but not back from.
	 */
	private static Set<BlockPos> walk(GameTestHelper helper, BlockPos start) {
		ServerPlayer player = Testing.tiny(helper, pixel(BlockPos.ZERO, start.getX(), start.getY(), start.getZ()), Items.AIR);
		Walker walker = new Walker(helper, player);
		helper.assertTrue(walker.isStanding(start), "the walk should start on solid ground at " + start);
		Map<BlockPos, List<BlockPos>> cameFrom = new HashMap<>();
		Set<BlockPos> reached = new HashSet<>(List.of(start));
		Deque<BlockPos> next = new ArrayDeque<>(reached);
		while (!next.isEmpty()) {
			BlockPos from = next.poll();
			for (BlockPos to : walker.steps(from)) {
				cameFrom.computeIfAbsent(to, key -> new ArrayList<>()).add(from);
				if (reached.add(to)) {
					next.add(to);
				}
			}
		}
		Set<BlockPos> back = new HashSet<>(List.of(start));
		next.add(start);
		while (!next.isEmpty()) {
			for (BlockPos from : cameFrom.getOrDefault(next.poll(), List.of())) {
				if (back.add(from)) {
					next.add(from);
				}
			}
		}
		for (BlockPos at : reached) {
			helper.assertTrue(back.contains(at), "no way back from " + at.getX() + " " + at.getY() + " " + at.getZ());
		}
		return reached;
	}

	private record Walker(GameTestHelper helper, ServerPlayer player) {
		private boolean isClear(BlockPos spot, double from, double to) {
			AABB box = new AABB(spot.getX() + 0.2, spot.getY() + from, spot.getZ() + 0.2, spot.getX() + 0.8, spot.getY() + to, spot.getZ() + 0.8);
			Vec3 corner = this.helper.absoluteVec(Vec3.ZERO);
			return this.helper.getLevel().noCollision(
				this.player, new AABB(box.getMinPosition().scale(1.0 / 16), box.getMaxPosition().scale(1.0 / 16)).move(corner).deflate(1.0E-6)
			);
		}

		boolean isFree(BlockPos spot) {
			return this.isClear(spot, 0.0, 1.8);
		}

		boolean isStanding(BlockPos spot) {
			return this.isFree(spot) && !this.isClear(spot, -0.5, 0.0);
		}

		List<BlockPos> steps(BlockPos from) {
			List<BlockPos> steps = new ArrayList<>();
			for (Direction direction : Direction.Plane.HORIZONTAL) {
				BlockPos next = from.relative(direction);
				if (next.getX() < 0 || next.getX() >= 80 || next.getZ() < 0 || next.getZ() >= 80) {
					continue;
				}
				if (this.isFree(from.above()) && this.isStanding(next.above())) {
					steps.add(next.above());
				}
				if (this.isFree(next)) {
					while (next.getY() > GROUND && !this.isStanding(next) && this.isFree(next.below())) {
						next = next.below();
					}
					if (this.isStanding(next)) {
						steps.add(next);
					}
				}
			}
			return steps;
		}
	}

	private static void assertReached(GameTestHelper helper, Set<BlockPos> reached, BlockPos spot, String what) {
		helper.assertTrue(reached.contains(spot), "should be able to walk to " + what);
	}

	/** Whether a tiny player at this spot of a block is clear of everything. */
	private static boolean fits(GameTestHelper helper, ServerPlayer player, BlockPos block, double x, double y, double z) {
		Testing.move(helper, player, pixel(block, x, y, z));
		return helper.getLevel().noCollision(player);
	}

	/** Builds little steps in the block north of the block under test, up against it. */
	private static void steps(GameTestHelper helper, int height) {
		PixelGrid.Editor editor = PixelGrid.EMPTY.edit();
		for (int x = 0; x < 16; x++) {
			for (int step = 1; step <= height; step++) {
				for (int y = 0; y < step; y++) {
					editor.set(PixelGrid.index(x, y, 15 - height + step), Blocks.STONE.defaultBlockState());
				}
			}
		}
		Pixels.write(helper.getLevel(), helper.absolutePos(BLOCK.north()), editor.build());
	}

	@GameTest(template = EMPTY)
	public static void bookshelvesInARowAreOneHideaway(GameTestHelper helper) {
		floor(helper);
		for (int x = 1; x <= 3; x++) {
			helper.setBlock(new BlockPos(x, 2, 2), Blocks.BOOKSHELF);
			helper.setBlock(new BlockPos(x, 2, 1), Blocks.STONE);
			helper.setBlock(new BlockPos(x, 2, 3), Blocks.STONE);
		}
		helper.setBlock(new BlockPos(0, 2, 2), Blocks.STONE);
		// The only way in is the east end.
		Set<BlockPos> reached = walk(helper, spot(new BlockPos(4, 2, 2), 8, 0, 7));
		for (int x = 1; x <= 3; x++) {
			assertReached(helper, reached, spot(new BlockPos(x, 2, 2), 4, 1, 4), "behind the books of shelf " + x);
		}
		ServerPlayer big = Testing.survivor(helper, pixel(BLOCK, 8, 1, 8), Items.AIR);
		helper.assertFalse(helper.getLevel().noCollision(big), "big players should still bump into a bookshelf");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void mazesConnectOnAllSides(GameTestHelper helper) {
		floor(helper);
		BlockPos above = BLOCK.above();
		BlockPos beside = BLOCK.east();
		helper.setBlock(BLOCK, Blocks.SPONGE);
		helper.setBlock(above, Blocks.WET_SPONGE);
		helper.setBlock(beside, Blocks.HONEYCOMB_BLOCK);
		Set<BlockPos> reached = walk(helper, outside(Direction.WEST, 7));
		assertReached(helper, reached, spot(BLOCK, 7, 1, 0), "the north opening");
		assertReached(helper, reached, spot(BLOCK, 8, 1, 15), "the south opening");
		assertReached(helper, reached, spot(BLOCK, 15, 1, 7), "the way into the honeycomb");
		assertReached(helper, reached, spot(beside, 15, 1, 7), "the far side of the honeycomb");
		assertReached(helper, reached, spot(BLOCK, 13, 9, 7), "upstairs");
		assertReached(helper, reached, spot(above, 7, 1, 1), "the block above");
		assertReached(helper, reached, spot(above, 13, 9, 7), "upstairs in the block above");
		assertReached(helper, reached, spot(above, 2, 16, 2), "out on top");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void mazesStayHollowInPixels(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.HONEYCOMB_BLOCK);
		PixelGrid hollow = TinyShapes.pixels(helper.getBlockState(BLOCK));
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 7.5, 1, -1), Items.AIR);
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(6, 2, 0), 1));
		helper.assertTrue(helper.getBlockState(BLOCK).getBlock() instanceof PixelBlock, "a dug maze turns into pixels");
		helper.assertValueEqual(Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK)).count(), hollow.count() - 1, "pixels left");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void loomsOpenAtTheFront(GameTestHelper helper) {
		floor(helper);
		for (Direction front : Direction.Plane.HORIZONTAL) {
			helper.setBlock(BLOCK, Blocks.LOOM.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, front));
			assertReached(helper, walk(helper, outside(front, 7)), spot(BLOCK, 7, 1, 7), "inside the loom facing " + front);
			ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8, 1, 8), Items.AIR);
			Vec3 back = new Vec3(8, 1, 8).relative(front.getOpposite(), 7.5);
			helper.assertFalse(fits(helper, player, BLOCK, back.x, back.y, back.z), "the back of a loom is shut");
		}
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void jukeboxesHaveStairsUnderTheSlot(GameTestHelper helper) {
		floor(helper);
		// Level with the top all around, so the only place to go down is the slot.
		for (int x = 0; x < 5; x++) {
			for (int z = 0; z < 5; z++) {
				helper.setBlock(new BlockPos(x, 2, z), Blocks.STONE);
			}
		}
		helper.setBlock(BLOCK, Blocks.JUKEBOX);
		Set<BlockPos> reached = walk(helper, spot(BLOCK, 6, 16, 12));
		assertReached(helper, reached, spot(BLOCK, 2, 1, 8), "the bottom of the jukebox");
		helper.succeed();
	}

	private static BlockState shelf(Direction front, int... books) {
		BlockState state = Blocks.CHISELED_BOOKSHELF.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, front);
		for (int slot : books) {
			state = state.setValue(ChiseledBookShelfBlock.SLOT_OCCUPIED_PROPERTIES.get(slot), true);
		}
		return state;
	}

	@GameTest(template = EMPTY)
	public static void emptySlotsAreBunks(GameTestHelper helper) {
		floor(helper);
		// Facing north, slot 0 is at the east end.
		helper.setBlock(BLOCK, shelf(Direction.NORTH, 3));
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8, 1, 8), Items.AIR);
		helper.assertTrue(fits(helper, player, BLOCK, 8, 1, 8), "slot 4 is empty");
		helper.assertFalse(fits(helper, player, BLOCK, 13, 1, 8), "slot 3 has a book");
		helper.assertTrue(fits(helper, player, BLOCK, 13, 9, 8), "slot 0 is empty");
		helper.assertFalse(fits(helper, player, BLOCK, 8, 7, 8), "the shelf between the rows is solid");
		assertReached(helper, walk(helper, outside(Direction.NORTH, 7)), spot(BLOCK, 7, 1, 8), "a bottom bunk");
		steps(helper, 9);
		assertReached(helper, walk(helper, spot(BLOCK.north(), 7, 0, 1)), spot(BLOCK, 7, 9, 8), "a top bunk, up little stairs");

		helper.setBlock(BLOCK, shelf(Direction.EAST, 3));
		helper.assertTrue(fits(helper, player, BLOCK, 8, 1, 8), "turned, the middle bunk still runs to the front");
		helper.assertFalse(fits(helper, player, BLOCK, 8, 1, 13), "and the book is now at the south end");
		helper.setBlock(BLOCK, shelf(Direction.NORTH, 0, 1, 2, 3, 4, 5));
		helper.assertTrue(TinyShapes.of(helper.getBlockState(BLOCK)) == null, "a full shelf is just a shelf");
		helper.succeed();
	}

	/** Midnight just long enough to try something. Other tests share this world. */
	private static void atNight(ServerLevel level, Runnable test) {
		long time = level.getDayTime();
		level.setDayTime(18000);
		level.updateSkyBrightness();
		try {
			test.run();
		} finally {
			level.setDayTime(time);
			level.updateSkyBrightness();
		}
	}

	@GameTest(template = EMPTY)
	public static void sleepingInABunk(GameTestHelper helper) {
		helper.setBlock(BLOCK, shelf(Direction.NORTH));
		ServerLevel level = helper.getLevel();
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8, 1, 6), Items.AIR);
		BlockPos shelf = helper.absolutePos(BLOCK);
		long time = level.getDayTime();
		level.setDayTime(6000);
		level.updateSkyBrightness();
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 8, 2, 15));
		level.setDayTime(time);
		level.updateSkyBrightness();
		helper.assertFalse(player.isSleeping(), "no sleeping by day");

		atNight(level, () -> {
			level.addNewPlayer(player);
			try {
				Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 8, 2, 15));
				helper.assertTrue(player.isSleeping(), "should sleep at night");
				helper.assertTrue(player.getRespawnPosition() == null, "a bunk is no home");
				Vec3 lying = player.position().subtract(Vec3.atLowerCornerOf(shelf)).scale(16);
				helper.assertTrue(Math.abs(lying.x - 8) < 0.01 && lying.y > 1 && lying.y < 2 && lying.z < 8, "should lie in the bunk, not at " + lying);
				helper.assertTrue(player.getBedOrientation() == Direction.SOUTH, "head to the back");
				player.doTick();
				helper.assertTrue(player.isSleeping(), "should stay asleep");

				ChiseledBookShelfBlockEntity books = (ChiseledBookShelfBlockEntity) level.getBlockEntity(shelf);
				books.setItem(3, new ItemStack(Items.BOOK));
				helper.assertTrue(player.isSleeping(), "a book in another slot changes nothing");
				books.setItem(4, new ItemStack(Items.BOOK));
				helper.assertFalse(player.isSleeping(), "a book in your bunk wakes you");
				helper.assertTrue(level.noCollision(player) && player.getZ() < shelf.getZ(), "and pushes you out in front");
			} finally {
				level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
			}
		});
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void booksStillGoIntoShelvesFromABunk(GameTestHelper helper) {
		helper.setBlock(BLOCK, shelf(Direction.NORTH));
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8, 1, 6), Items.BOOK);
		atNight(helper.getLevel(), () -> Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 8, 2, 15)));
		helper.assertFalse(player.isSleeping(), "holding a book is not going to sleep");
		helper.assertTrue(helper.getBlockState(BLOCK).getValue(ChiseledBookShelfBlock.SLOT_OCCUPIED_PROPERTIES.get(4)), "the book should be in");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void spawnerCagesHaveGaps(GameTestHelper helper) {
		floor(helper);
		for (Block cage : List.of(Blocks.SPAWNER, Blocks.TRIAL_SPAWNER)) {
			helper.setBlock(BLOCK, cage);
			for (Direction side : Direction.Plane.HORIZONTAL) {
				assertReached(helper, walk(helper, outside(side, 6)), spot(BLOCK, 8, 1, 8), "into " + cage + " from the " + side);
			}
			ServerPlayer big = Testing.survivor(helper, pixel(BLOCK, 8, 1, 8), Items.AIR);
			helper.assertFalse(helper.getLevel().noCollision(big), "big players should still bump into " + cage);
		}
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void vaultsHaveGapsAboveTheirBase(GameTestHelper helper) {
		floor(helper);
		for (boolean ominous : new boolean[] {false, true}) {
			helper.setBlock(BLOCK, Blocks.VAULT.defaultBlockState().setValue(VaultBlock.OMINOUS, ominous));
			steps(helper, 3);
			assertReached(helper, walk(helper, spot(BLOCK.north(), 7, 0, 1)), spot(BLOCK, 8, 3, 8), "into the vault, up little stairs");
		}
		helper.succeed();
	}

	/**
	 * Climbs a face to the south and walks into the eye at the given height. Under a head on a wall there is nothing to
	 * walk against, so the jump key does the climbing there.
	 */
	private static boolean climbSouth(GameTestHelper helper, ServerPlayer player, double sill, boolean jump, double depth) {
		BlockPos block = helper.absolutePos(BLOCK);
		player.setYRot(0.0F);
		player.setYHeadRot(0.0F);
		player.setDeltaMovement(Vec3.ZERO);
		for (int tick = 0; tick < 200; tick++) {
			boolean high = (player.getY() - block.getY()) * 16 >= sill;
			player.setJumping(jump && !high);
			player.zza = high || !jump ? 1.0F : 0.0F;
			player.doTick();
			if ((player.getZ() - block.getZ()) * 16 > depth) {
				return true;
			}
		}
		return false;
	}

	@GameTest(template = EMPTY)
	public static void headsAreEnteredThroughTheEyes(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.SKELETON_SKULL);
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8, 2, 8), Items.AIR);
		helper.assertTrue(fits(helper, player, BLOCK, 8, 2, 8), "a skull is hollow");
		helper.assertTrue(fits(helper, player, BLOCK, 6, 2, 4.5), "the eye is open");
		helper.assertFalse(fits(helper, player, BLOCK, 8, 2, 4.5), "between the eyes is bone");
		helper.assertFalse(fits(helper, player, BLOCK, 8, 2, 11.5), "the back is bone");

		Testing.move(helper, player, pixel(BLOCK, 6, 0, 1));
		helper.assertTrue(climbSouth(helper, player, 2, false, 7), "should climb in through the eye, got to " + player.position());
		helper.assertTrue(player.getY() > helper.absolutePos(BLOCK).getY() + 1.5 / 16, "and stand inside, level with the eyes");
		helper.assertFalse(player.isInWall(), "there is air inside");

		helper.setBlock(BLOCK, Blocks.SKELETON_SKULL.defaultBlockState().setValue(SkullBlock.ROTATION, 4));
		helper.assertTrue(fits(helper, player, BLOCK, 11.5, 2, 6), "turned, the eyes look east");
		helper.setBlock(BLOCK, Blocks.SKELETON_SKULL.defaultBlockState().setValue(SkullBlock.ROTATION, 2));
		helper.assertTrue(TinyShapes.of(helper.getBlockState(BLOCK)) == null, "a crooked head stays solid");
		helper.setBlock(BLOCK, Blocks.PLAYER_HEAD);
		helper.assertTrue(TinyShapes.of(helper.getBlockState(BLOCK)) == null, "player heads have no known eyes");

		helper.setBlock(BLOCK.south(), Blocks.STONE);
		helper.setBlock(BLOCK, Blocks.CREEPER_WALL_HEAD.defaultBlockState().setValue(WallSkullBlock.FACING, Direction.NORTH));
		helper.assertTrue(fits(helper, player, BLOCK, 6, 7, 8.5), "the eye of a head on a wall");
		Testing.move(helper, player, pixel(BLOCK, 6, 0, 7));
		helper.assertTrue(climbSouth(helper, player, 7, true, 10), "should climb into a head on a wall, got to " + player.position());
		helper.succeed();
	}
}
