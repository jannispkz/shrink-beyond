package shrinkbeyond.dev;

import net.minecraft.world.item.DyeColor;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraftforge.common.util.Result;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.giant.GiantHand;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.giant.Plowing;
import shrinkbeyond.giant.Stomping;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.Pixels;

/** What giants dig with their hands, what is spread over ticks, and what land claims keep them from taking. */
@GameTestNamespace(ShrinkBeyond.ID)
public class GiantDigTests {
	private static final String YARD = "shrinkbeyond:yard";
	private static final int GROUND = 3;
	private static final int MIDDLE = 12;

	/** What a stand-in for a land claim mod keeps anyone from breaking. */
	private static final List<BoundingBox> CLAIMS = new ArrayList<>();
	private static boolean listening;

	static void claim(GameTestHelper helper, BlockPos from, BlockPos to) {
		if (!listening) {
			listening = true;
			BlockEvent.BreakEvent.BUS.addListener(event -> {
				if (CLAIMS.stream().anyMatch(claim -> claim.isInside(event.getPos()))) {
					event.setResult(Result.DENY);
				}
			});
		}
		CLAIMS.add(BoundingBox.fromCorners(helper.absolutePos(from), helper.absolutePos(to)));
	}

	/** Ground to stand on, and a player of the given size in the middle of it. */
	private static ServerPlayer giant(GameTestHelper helper, double scale) {
		for (int x = 0; x < 24; x++) {
			for (int z = 0; z < 24; z++) {
				helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
				helper.setBlock(new BlockPos(x, 1, z), Blocks.DIRT);
				helper.setBlock(new BlockPos(x, 2, z), Blocks.GRASS_BLOCK);
			}
		}
		ServerPlayer player = Testing.survivor(helper, new Vec3(MIDDLE + 0.5, GROUND, MIDDLE + 0.5), Items.AIR);
		GiantSize.setScale(player, scale);
		player.refreshDimensions();
		return player;
	}

	/** A solid block of something, five wide, with its middle just in front of the giant. */
	private static BlockPos lump(GameTestHelper helper, Block block) {
		BlockPos middle = new BlockPos(MIDDLE, GROUND + 3, MIDDLE + 6);
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-3, -3, -3), middle.offset(3, 3, 3))) {
			helper.setBlock(pos, block);
		}
		return middle;
	}

	private static int missing(GameTestHelper helper, BlockPos middle) {
		int missing = 0;
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-3, -3, -3), middle.offset(3, 3, 3))) {
			missing += helper.getBlockState(pos).isAir() ? 1 : 0;
		}
		return missing;
	}

	private static List<ItemStack> items(GameTestHelper helper, BlockPos around, Item item) {
		return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(around)).inflate(6.0)).stream()
			.map(ItemEntity::getItem)
			.filter(stack -> stack.is(item))
			.toList();
	}

	private static int count(List<ItemStack> stacks) {
		return stacks.stream().mapToInt(ItemStack::getCount).sum();
	}

	/** Breaking a block the way the server does when a player's game says they have dug it. */
	private static void dig(GameTestHelper helper, ServerPlayer player, BlockPos pos) {
		player.gameMode.destroyBlock(helper.absolutePos(pos));
	}

	@GameTest(structure = YARD)
	public static void aGiantsHandDigsALumpOfCobblestone(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 4.0);
		BlockPos middle = lump(helper, Blocks.STONE);
		dig(helper, player, middle);
		helper.assertValueEqual(missing(helper, middle), 32, "four wide, four tall and two deep");
		helper.assertValueEqual(count(items(helper, middle, Items.COBBLESTONE)), 32, "cobblestone");
		helper.assertTrue(items(helper, middle, Items.COBBLESTONE).size() <= 2, "in a stack or two, got " + items(helper, middle, Items.COBBLESTONE));
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void whatIsNoToolDoesNotGetInTheWayOfAPunch(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 4.0);
		player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.WOOL.pick(DyeColor.WHITE), 3));
		BlockPos middle = lump(helper, Blocks.STONE);
		dig(helper, player, middle);
		helper.assertValueEqual(missing(helper, middle), 32, "as with an empty hand");
		helper.assertValueEqual(player.getMainHandItem().getCount(), 3, "wool");
		helper.succeed();
	}

	/** Or it would be left hanging in the air. */
	@GameTest(structure = YARD)
	public static void oreComesAlongWithTheRockAroundIt(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 4.0);
		BlockPos middle = lump(helper, Blocks.STONE);
		List<Block> ores = List.of(Blocks.DIAMOND_ORE, Blocks.IRON_ORE, Blocks.REDSTONE_ORE, Blocks.COAL_ORE);
		for (int i = 0; i < ores.size(); i++) {
			helper.setBlock(middle.offset(i % 2, i / 2, -3), ores.get(i));
		}
		dig(helper, player, middle.offset(0, 0, -3));
		for (int i = 0; i < ores.size(); i++) {
			helper.assertBlockPresent(Blocks.AIR, middle.offset(i % 2, i / 2, -3));
		}
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void aPunchIsAsBigAsABlockIsToThem(GameTestHelper helper) {
		BlockPos middle = new BlockPos(0, 100, 0);
		for (int width : new int[] {4, 16, 64}) {
			for (Direction face : Direction.values()) {
				List<BlockPos> hole = GiantHand.hole(middle, face, width, 0);
				BoundingBox box = BoundingBox.encapsulatingPositions(hole).orElseThrow();
				int[] spans = {box.getXSpan(), box.getYSpan(), box.getZSpan()};
				int deep = width / 2 + (face == Direction.UP ? width / 4 : 0);
				for (Direction.Axis axis : Direction.Axis.values()) {
					int span = spans[axis.ordinal()];
					helper.assertValueEqual(span, axis == face.getAxis() ? deep : width, "span of " + width + " hit from " + face);
				}
				helper.assertTrue(hole.contains(middle) && new java.util.HashSet<>(hole).size() == hole.size(), "the aimed one, and each block once");
			}
		}
		// Punching into a wall leaves the floor they stand on.
		List<BlockPos> wall = GiantHand.hole(middle, Direction.NORTH, 16, 99);
		helper.assertTrue(wall.stream().allMatch(pos -> pos.getY() >= 99), "nothing under their feet");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void aPunchAtGrassGoesIntoTheGround(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 4.0);
		BlockPos grass = new BlockPos(MIDDLE, GROUND, MIDDLE + 6);
		helper.setBlock(grass, Blocks.SHORT_GRASS);
		dig(helper, player, grass);
		helper.assertBlockPresent(Blocks.AIR, grass.below());
		helper.assertBlockPresent(Blocks.AIR, grass.below(2));
		helper.assertBlockPresent(Blocks.STONE, grass.below(3));
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void aPunchHurtsWhoeverIsUnderIt(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 16.0);
		BlockPos ground = new BlockPos(MIDDLE, GROUND - 1, MIDDLE + 6);
		Cow under = helper.spawnWithNoFreeWill(EntityTypes.COW, ground.above());
		Cow away = helper.spawnWithNoFreeWill(EntityTypes.COW, ground.above().offset(11, 0, 0));
		Wolf pet = helper.spawnWithNoFreeWill(EntityTypes.WOLF, ground.above().offset(1, 0, 0));
		pet.tame(player);
		float full = under.getHealth();
		float petFull = pet.getHealth();
		player.gameMode.handleBlockBreakAction(helper.absolutePos(ground), ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, Direction.UP,
			helper.getLevel().getMaxY() + 1, 1);
		player.gameMode.destroyBlock(helper.absolutePos(ground));
		helper.assertTrue(under.getHealth() < full, "the cow in the way");
		helper.assertValueEqual(away.getHealth(), full, "the cow further off");
		helper.assertValueEqual(pet.getHealth(), petFull, "their own wolf");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void aGiantsFistLandsOnTheOnesAround(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 4.0);
		BlockPos spot = new BlockPos(MIDDLE, GROUND, MIDDLE + 4);
		Cow target = helper.spawnWithNoFreeWill(EntityTypes.COW, spot);
		Cow next = helper.spawnWithNoFreeWill(EntityTypes.COW, spot.east());
		Cow away = helper.spawnWithNoFreeWill(EntityTypes.COW, spot.east(5));
		float full = next.getHealth();
		player.setShiftKeyDown(true);
		GiantHand.sweep(player, target);
		helper.assertValueEqual(next.getHealth(), full, "crouching hits only what they aim at");
		player.setShiftKeyDown(false);
		GiantHand.sweep(player, target);
		helper.assertTrue(next.getHealth() < full, "the one next to it");
		helper.assertValueEqual(away.getHealth(), full, "one further off");
		helper.assertValueEqual(target.getHealth(), full, "the one aimed at gets the hit itself, not a second one");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void theHandNeedsAMomentBetweenPunches(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 4.0);
		BlockPos middle = lump(helper, Blocks.STONE);
		dig(helper, player, middle);
		int first = missing(helper, middle);
		// Straight away again, the hand is not back yet.
		BlockPos next = middle.offset(-3, -3, 3);
		dig(helper, player, next);
		helper.assertValueEqual(missing(helper, middle), first + 1, "only the one block");
		helper.runAfterDelay(8, () -> {
			dig(helper, player, middle.offset(0, 0, 2));
			helper.assertTrue(missing(helper, middle) > first + 8, "a whole punch again");
			helper.succeed();
		});
	}

	@GameTest(structure = YARD)
	public static void aBiggerHandDigsABiggerLumpInOneSwing(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 16.0);
		BlockPos middle = lump(helper, Blocks.STONE);
		BlockPos at = helper.absolutePos(middle);
		// One click, all the way from the player's game.
		player.gameMode.handleBlockBreakAction(at, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, Direction.NORTH, helper.getLevel().getMaxY() + 1, 1);
		player.gameMode.handleBlockBreakAction(at, ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK, Direction.NORTH, helper.getLevel().getMaxY() + 1, 2);
		int gone = missing(helper, middle);
		helper.assertValueEqual(gone, 7 * 7 * 4, "all of the stone behind the side they hit");
		helper.assertValueEqual(count(items(helper, middle, Items.COBBLESTONE)), gone, "cobblestone");
		helper.assertTrue(items(helper, middle, Items.COBBLESTONE).size() <= 5, "in a few stacks, got " + items(helper, middle, Items.COBBLESTONE).size());
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void aCrouchingGiantDigsOneBlock(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 16.0);
		BlockPos middle = lump(helper, Blocks.STONE);
		player.setShiftKeyDown(true);
		dig(helper, player, middle);
		helper.assertValueEqual(missing(helper, middle), 1, "blocks gone");
		helper.assertValueEqual(count(items(helper, middle, Items.COBBLESTONE)), 1, "cobblestone");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void theBareHandIsOnlyABasicPickaxe(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 4.0);
		ServerPlayer normal = giant(helper, 1.0);
		BlockState stone = Blocks.STONE.defaultBlockState();
		helper.assertTrue(player.hasCorrectToolForDrops(stone), "a giant gets stone");
		helper.assertTrue(player.hasCorrectToolForDrops(Blocks.COAL_ORE.defaultBlockState()), "and coal, as a wooden pickaxe does");
		helper.assertFalse(player.hasCorrectToolForDrops(Blocks.IRON_ORE.defaultBlockState()), "but not iron ore");
		helper.assertFalse(player.hasCorrectToolForDrops(Blocks.OBSIDIAN.defaultBlockState()), "or obsidian");
		helper.assertFalse(normal.hasCorrectToolForDrops(stone), "a normal hand still gets nothing from stone");
		BlockPos at = helper.absolutePos(new BlockPos(MIDDLE, 0, MIDDLE));
		float fast = stone.getDestroyProgress(player, helper.getLevel(), at);
		float slow = stone.getDestroyProgress(normal, helper.getLevel(), at);
		helper.assertTrue(fast > slow * 20.0F, "and digs it as a pickaxe would, " + fast + " against " + slow);
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void aLumpLeavesChestsBuildsAndWhatTheHandCannotGet(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 16.0);
		BlockPos middle = lump(helper, Blocks.STONE);
		helper.setBlock(middle.east(), Blocks.CHEST);
		helper.getBlockEntity(middle.east(), ChestBlockEntity.class).setItem(0, new ItemStack(Items.APPLE, 3));
		helper.setBlock(middle.west(), Blocks.DIAMOND_ORE);
		helper.setBlock(middle.above(), Blocks.OBSIDIAN);
		PixelGrid.Editor editor = PixelGrid.EMPTY.edit();
		editor.set(PixelGrid.index(3, 0, 3), Pixel.built(Blocks.OAK_PLANKS.defaultBlockState()));
		Pixels.write(helper.getLevel(), helper.absolutePos(middle.below()), editor.build());
		dig(helper, player, middle);
		helper.assertBlockPresent(Blocks.CHEST, middle.east());
		helper.assertValueEqual(helper.getBlockEntity(middle.east(), ChestBlockEntity.class).getItem(0).getCount(), 3, "apples");
		helper.assertBlockPresent(Blocks.AIR, middle.west());
		helper.assertBlockPresent(Blocks.OBSIDIAN, middle.above());
		helper.assertTrue(helper.getBlockState(middle.below()).getBlock() instanceof PixelBlock, "the little build is still there");
		helper.assertTrue(helper.getBlockState(middle.south()).isAir(), "the stone next to them is gone");

		// Aimed at, a chest breaks as it does for anyone.
		dig(helper, player, middle.east());
		helper.assertBlockPresent(Blocks.AIR, middle.east());
		helper.assertValueEqual(count(items(helper, middle, Items.APPLE)), 3, "apples");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void swipingAtSomethingSoftLeavesTheStone(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 4.0);
		BlockPos middle = lump(helper, Blocks.OBSIDIAN);
		helper.setBlock(middle, Blocks.DIRT);
		helper.setBlock(middle.east(), Blocks.DIRT);
		helper.setBlock(middle.west(), Blocks.STONE);
		dig(helper, player, middle);
		helper.assertBlockPresent(Blocks.AIR, middle.east());
		helper.assertBlockPresent(Blocks.AIR, middle.west());
		helper.assertBlockPresent(Blocks.OBSIDIAN, middle.above());

		helper.runAfterDelay(8, () -> {
			helper.setBlock(middle, Blocks.DIRT);
			helper.setBlock(middle.above(), Blocks.TORCH);
			dig(helper, player, middle.above());
			helper.assertBlockPresent(Blocks.DIRT, middle);
			helper.succeed();
		});
	}

	@GameTest(structure = YARD)
	public static void aToolWearsByHowWideThePunchIs(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 4.0);
		player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
		BlockPos middle = lump(helper, Blocks.STONE);
		dig(helper, player, middle);
		helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 4, "wear");

		helper.runAfterDelay(8, () -> {
			// A tool with only a little left breaks, but the swing it breaks on still lands.
			ItemStack worn = new ItemStack(Items.IRON_PICKAXE);
			worn.setDamageValue(worn.getMaxDamage() - 3);
			player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, worn);
			int before = missing(helper, middle);
			dig(helper, player, middle.offset(0, 0, 2));
			helper.assertTrue(player.getMainHandItem().isEmpty(), "the pickaxe broke");
			helper.assertTrue(missing(helper, middle) - before > 8, "and the punch went through");
			helper.succeed();
		});
	}

	@GameTest(structure = YARD)
	public static void aLumpStopsAtAClaim(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 16.0);
		BlockPos middle = lump(helper, Blocks.STONE);
		claim(helper, middle.offset(1, -3, -3), middle.offset(3, 3, 3));
		dig(helper, player, middle);
		helper.assertBlockPresent(Blocks.STONE, middle.east());
		helper.assertBlockPresent(Blocks.AIR, middle.west());
		// Not even the one they aim at.
		dig(helper, player, middle.east());
		helper.assertBlockPresent(Blocks.STONE, middle.east());
		helper.succeed();
	}

	/** A little wooden house around a spot, with a roof. */
	private static void house(GameTestHelper helper, int centerX, int centerZ) {
		for (int x = -2; x <= 2; x++) {
			for (int z = -2; z <= 2; z++) {
				for (int y = 0; y < 4; y++) {
					if (y == 3 || Math.abs(x) == 2 || Math.abs(z) == 2) {
						helper.setBlock(new BlockPos(centerX + x, GROUND + y, centerZ + z), y == 3 ? Blocks.OAK_PLANKS : Blocks.COBBLESTONE);
					}
				}
			}
		}
	}

	private static int count(GameTestHelper helper, BlockPos from, BlockPos to, Block block) {
		int count = 0;
		for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
			count += helper.getBlockState(pos).is(block) ? 1 : 0;
		}
		return count;
	}

	@GameTest(structure = YARD, maxTicks = 100)
	public static void aLandingLeavesClaimedHousesAndGroundAlone(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 16.0);
		house(helper, MIDDLE + 6, MIDDLE);
		house(helper, MIDDLE - 6, MIDDLE);
		claim(helper, new BlockPos(MIDDLE + 3, 0, MIDDLE - 3), new BlockPos(MIDDLE + 9, GROUND + 6, MIDDLE + 3));
		BlockPos from = new BlockPos(MIDDLE + 4, GROUND, MIDDLE - 2);
		BlockPos to = new BlockPos(MIDDLE + 8, GROUND + 3, MIDDLE + 2);
		int walls = count(helper, from, to, Blocks.COBBLESTONE);
		Stomping.land(player, 8.0);
		helper.runAfterDelay(30, () -> {
			helper.assertValueEqual(count(helper, from, to, Blocks.COBBLESTONE), walls, "walls of the claimed house");
			helper.assertValueEqual(count(helper, new BlockPos(MIDDLE + 3, GROUND - 1, MIDDLE - 3), new BlockPos(MIDDLE + 9, GROUND - 1, MIDDLE + 3), Blocks.GRASS_BLOCK),
				49, "claimed grass");
			helper.assertTrue(count(helper, from.offset(-12, 0, 0), to.offset(-12, 0, 0), Blocks.COBBLESTONE) < walls / 2, "the other house came down");
			helper.assertTrue(helper.getBlockState(new BlockPos(MIDDLE - 2, GROUND - 1, MIDDLE)).isAir(), "and there is a crater outside the claim");
			helper.succeed();
		});
	}

	@GameTest(structure = YARD)
	public static void aJumpLeavesNoPrintsOnClaimedSand(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 4.0);
		for (BlockPos pos : BlockPos.betweenClosed(0, 2, 0, 23, 2, 23)) {
			helper.setBlock(pos, Blocks.SAND);
		}
		claim(helper, new BlockPos(0, 0, 0), new BlockPos(23, 5, 23));
		Stomping.land(player, 2.5);
		helper.assertValueEqual(count(helper, new BlockPos(0, 2, 0), new BlockPos(23, 2, 23), Blocks.SAND), 24 * 24, "sand");
		helper.succeed();
	}

	private static boolean isSolidFor(GameTestHelper helper, ServerPlayer player, BlockPos pos) {
		BlockPos at = helper.absolutePos(pos);
		return !helper.getLevel().getBlockState(at).getCollisionShape(helper.getLevel(), at, CollisionContext.of(player)).isEmpty();
	}

	@GameTest(structure = YARD)
	public static void aGiantCannotWalkIntoAClaimedWall(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 16.0);
		// Walls ahead of them, the one on the left claimed and the one on the right not.
		for (BlockPos pos : BlockPos.betweenClosed(0, GROUND, MIDDLE + 7, 23, GROUND + 6, MIDDLE + 7)) {
			helper.setBlock(pos, Blocks.OAK_PLANKS);
		}
		claim(helper, new BlockPos(0, GROUND, MIDDLE + 7), new BlockPos(MIDDLE, GROUND + 6, MIDDLE + 7));
		Vec3 start = player.position();
		Stomping.tick(player);
		// A step towards it.
		player.setPos(start.add(0.0, 0.0, 1.0));
		Stomping.tick(player);
		BlockPos claimed = new BlockPos(MIDDLE - 2, GROUND + 2, MIDDLE + 7);
		helper.assertTrue(isSolidFor(helper, player, claimed), "the claimed wall stays solid to them");
		helper.assertBlockPresent(Blocks.OAK_PLANKS, claimed);

		// Even if their game let them in before it knew, they are put back.
		Vec3 before = player.position();
		player.setPos(start.add(0.0, 0.0, 4.0));
		Stomping.tick(player);
		helper.assertTrue(player.position().distanceTo(before) < 0.1, "back out of the wall, at " + player.position().subtract(start));
		helper.succeed();
	}

	@GameTest(structure = YARD, maxTicks = 100)
	public static void nobodyGrowsIntoAClaimedHouse(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 1.0);
		house(helper, MIDDLE, MIDDLE);
		BlockPos from = new BlockPos(MIDDLE - 2, GROUND, MIDDLE - 2);
		BlockPos to = new BlockPos(MIDDLE + 2, GROUND + 3, MIDDLE + 2);
		int walls = count(helper, from, to, Blocks.COBBLESTONE);
		claim(helper, from, to);
		if (GiantSize.grow(player)) {
			while (GiantSize.isChanging(player)) {
				GiantSize.advance(player);
				player.refreshDimensions();
				Stomping.tick(player);
			}
			AABB body = player.getBoundingBox().deflate(0.05);
			AABB claimed = AABB.encapsulatingFullBlocks(helper.absolutePos(from), helper.absolutePos(to));
			helper.assertFalse(body.intersects(claimed), "not standing inside the claimed house");
		}
		helper.assertValueEqual(count(helper, from, to, Blocks.COBBLESTONE), walls, "walls");
		helper.succeed();
	}

	@GameTest(structure = YARD, maxTicks = 200)
	public static void aHugeCraterOpensOverSeveralTicks(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 16.0);
		int top = GROUND + 11;
		for (BlockPos pos : BlockPos.betweenClosed(0, GROUND, 0, 23, top, 23)) {
			helper.setBlock(pos, Blocks.STONE);
		}
		player.setPos(player.position().add(0.0, 12.0, 0.0));
		Stomping.land(player, 100.0);
		helper.assertTrue(helper.getBlockState(new BlockPos(MIDDLE, top, MIDDLE)).isAir(), "the middle goes at once");
		BlockPos corner = new BlockPos(0, top, 0);
		helper.assertBlockPresent(Blocks.STONE, corner);
		ServerLevel level = helper.getLevel();
		helper.succeedWhen(() -> helper.assertTrue(level.getBlockState(helper.absolutePos(corner)).isAir(), "the edge follows"));
	}

	@GameTest(structure = YARD, maxTicks = 200, skyAccess = true)
	public static void aMountainGivesWayOverSeveralTicks(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 16.0);
		BlockPos from = new BlockPos(0, GROUND, MIDDLE + 5);
		BlockPos to = new BlockPos(23, GROUND + 59, MIDDLE + 11);
		for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
			helper.setBlock(pos, Blocks.STONE);
		}
		int all = count(helper, from, to, Blocks.STONE);
		Plowing.shove(player, 0.0, 1.0);
		int once = count(helper, from, to, Blocks.STONE);
		helper.assertTrue(once < all, "it starts giving way at once");
		helper.assertTrue(all - once <= 3100, "but not all in one tick, " + (all - once) + " gone");
		helper.succeedWhen(() -> helper.assertTrue(count(helper, from, to, Blocks.STONE) < once - 500, "the rest follows, " + (all - once) + " gone at first"));
	}
}
