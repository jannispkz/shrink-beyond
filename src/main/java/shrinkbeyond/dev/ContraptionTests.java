package shrinkbeyond.dev;

import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.tags.BlockTags;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.DetectorRailBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.circuit.Hidden;
import shrinkbeyond.depth.Depth;
import shrinkbeyond.little.LittleArrow;
import shrinkbeyond.little.LittleCart;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.LittleContainer;
import shrinkbeyond.play.TinyItem;

/** Little containers and rails, swimming in drops of water, and little pistons moving pieces of big blocks. */
@GameTestHolder(ShrinkBeyond.ID)
public class ContraptionTests {
	private static final String EMPTY = Testing.EMPTY;
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);
	private static final int TIMEOUT = 300;

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 5; x++) {
			for (int z = 0; z < 5; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	private static BlockPos first(GameTestHelper helper, BlockPos block) {
		BlockPos origin = helper.absolutePos(block);
		return new BlockPos(origin.getX() * 16, origin.getY() * 16, origin.getZ() * 16);
	}

	/** Puts a pixel in, in a row along the middle of a block, and lets it take its shape as when placed. */
	private static void set(GameTestHelper helper, BlockPos block, int x, int y, int z, Pixel pixel) {
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		pixels.set(first(helper, block).offset(x, y, z), pixel);
		pixels.updateNeighbours();
		helper.assertTrue(pixels.write(), "could not build");
	}

	private static void build(GameTestHelper helper, int x, BlockState state) {
		set(helper, BLOCK, x, 0, 8, Pixel.built(state));
	}

	private static Pixel pixel(GameTestHelper helper, BlockPos block, int x, int y, int z) {
		return Pixels.read(helper.getLevel(), helper.absolutePos(block)).pixel(PixelGrid.index(x, y, z));
	}

	private static BlockState at(GameTestHelper helper, int x) {
		return pixel(helper, BLOCK, x, 0, 8).state();
	}

	private static LittleContainer inside(GameTestHelper helper, int x) {
		PixelBlockEntity pixels = (PixelBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(BLOCK));
		return pixels.container(PixelGrid.index(x, 0, 8));
	}

	private static ItemStack tiny(net.minecraft.world.item.Item item, int count) {
		return TinyItem.shrink(new ItemStack(item, count));
	}

	private static List<ItemEntity> items(GameTestHelper helper) {
		return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(1.0));
	}

	private static ItemEntity drop(GameTestHelper helper, double x, double y, ItemStack stack) {
		Vec3 at = helper.absoluteVec(Testing.pixel(BLOCK, x, y, 8.5));
		ItemEntity item = new ItemEntity(helper.getLevel(), at.x, at.y, at.z, stack, 0.0, 0.0, 0.0);
		helper.getLevel().addFreshEntity(item);
		return item;
	}

	private static BlockState hopper(Direction facing) {
		return Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, facing);
	}

	private static BlockState dispenser(Direction facing) {
		return Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, facing);
	}

	// Containers

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleHopperPicksUpAndPassesOn(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, hopper(Direction.EAST));
		build(helper, 5, Blocks.DROPPER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.UP));
		helper.startSequence()
			.thenExecute(() -> drop(helper, 4.5, 1.5, tiny(Items.STICK, 3)))
			.thenIdle(60)
			.thenExecute(() -> helper.assertValueEqual(inside(helper, 5).countItem(tiny(Items.STICK, 1).getItem()), 3, "sticks in the dropper"))
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void redstoneStopsALittleHopper(GameTestHelper helper) {
		floor(helper);
		build(helper, 3, Blocks.REDSTONE_BLOCK.defaultBlockState());
		build(helper, 4, hopper(Direction.EAST));
		ItemEntity[] stick = new ItemEntity[1];
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> {
				helper.assertFalse(at(helper, 4).getValue(HopperBlock.ENABLED), "still switched on");
				stick[0] = drop(helper, 4.5, 1.5, tiny(Items.STICK, 1));
			})
			.thenIdle(30)
			.thenExecute(() -> helper.assertTrue(stick[0].isAlive() && inside(helper, 4).isEmpty(), "picked it up"))
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleDispenserThrowsWhatIsInIt(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, dispenser(Direction.EAST));
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> inside(helper, 4).setItem(0, tiny(Items.STICK, 1)))
			.thenExecute(() -> build(helper, 3, Blocks.REDSTONE_BLOCK.defaultBlockState()))
			.thenIdle(20)
			.thenExecute(() -> {
				helper.assertTrue(inside(helper, 4).isEmpty(), "still inside");
				helper.assertTrue(items(helper).stream().anyMatch(item -> TinyItem.isTiny(item.getItem())), "nothing came out");
			})
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleDispenserShootsLittleArrows(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, dispenser(Direction.EAST));
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> inside(helper, 4).setItem(0, tiny(Items.ARROW, 1)))
			.thenExecute(() -> build(helper, 3, Blocks.REDSTONE_BLOCK.defaultBlockState()))
			.thenWaitUntil(() -> helper.assertFalse(
				helper.getLevel().getEntitiesOfClass(LittleArrow.class, new AABB(helper.absolutePos(BLOCK)).inflate(2.0)).isEmpty(), "no arrow"
			))
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleDispenserPoursAndScoopsWater(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, dispenser(Direction.EAST));
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> inside(helper, 4).setItem(0, tiny(Items.WATER_BUCKET, 1)))
			.thenExecute(() -> build(helper, 3, Blocks.REDSTONE_BLOCK.defaultBlockState()))
			.thenWaitUntil(() -> helper.assertTrue(
				at(helper, 5).is(Blocks.WATER), "no water in front: " + at(helper, 5) + ", inside " + inside(helper, 4).getItem(0) + " " + at(helper, 4)
			))
			.thenExecute(() -> {
				helper.assertTrue(TinyItem.grow(inside(helper, 4).getItem(0)).is(Items.BUCKET), "bucket still full");
				set(helper, BLOCK, 3, 0, 8, Pixel.AIR);
			})
			.thenIdle(10)
			.thenExecute(() -> build(helper, 3, Blocks.REDSTONE_BLOCK.defaultBlockState()))
			.thenWaitUntil(() -> helper.assertTrue(
				at(helper, 5).isAir(), "water still there: inside " + inside(helper, 4).getItem(0) + " " + at(helper, 4) + " " + at(helper, 3)
			))
			.thenExecute(() -> {
				helper.assertTrue(TinyItem.grow(inside(helper, 4).getItem(0)).is(Items.WATER_BUCKET), "bucket still empty");
			})
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleComparatorReadsAHopper(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, hopper(Direction.DOWN));
		build(helper, 5, Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING, Direction.WEST));
		build(helper, 6, Blocks.REDSTONE_LAMP.defaultBlockState());
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> {
				helper.assertFalse(at(helper, 6).getValue(RedstoneLampBlock.LIT), "lit by an empty hopper");
				inside(helper, 4).setItem(0, tiny(Items.STICK, 64));
			})
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 6).getValue(RedstoneLampBlock.LIT), "lamp dark"))
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void tinyPlayersPlaceAndOpenLittleContainers(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 4.5, 0, 6.0), Items.AIR);
		Testing.hold(player, Items.HOPPER, 1);
		Testing.rightClick(player, Testing.hit(helper, BLOCK.below(), Direction.UP, 4.5, 16, 8.5));
		helper.assertTrue(at(helper, 4).is(Blocks.HOPPER), "no hopper");
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 4.5, 0.8, 8.5));
		helper.assertTrue(player.containerMenu != player.inventoryMenu, "it did not open");
		helper.assertTrue(player.containerMenu.getSlot(0).mayPlace(tiny(Items.STICK, 1)), "no tiny things");
		helper.assertFalse(player.containerMenu.getSlot(0).mayPlace(new ItemStack(Items.STICK)), "took a big thing");
		helper.succeed();
	}

	// Anvils

	@GameTest(template = EMPTY)
	public static void tinyPlayersMendAtALittleAnvil(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 4.5, 0, 6.0), Items.AIR);
		Testing.hold(player, Items.ANVIL, 1);
		Testing.rightClick(player, Testing.hit(helper, BLOCK.below(), Direction.UP, 4.5, 16, 8.5));
		helper.assertTrue(at(helper, 4).is(BlockTags.ANVIL), "no anvil");
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 4.5, 0.8, 8.5));
		helper.assertTrue(player.containerMenu instanceof AnvilMenu && player.containerMenu.stillValid(player), "it did not open");

		player.giveExperienceLevels(30);
		ItemStack worn = tiny(Items.DIAMOND_PICKAXE, 1);
		worn.setDamageValue(1000);
		AnvilMenu anvil = (AnvilMenu) player.containerMenu;
		anvil.getSlot(0).set(worn.copy());
		anvil.getSlot(1).set(tiny(Items.DIAMOND, 1));
		anvil.createResult();
		anvil.clicked(2, 0, ClickType.PICKUP, player);
		helper.assertTrue(TinyItem.isTiny(anvil.getCarried()) && anvil.getCarried().getDamageValue() < 1000, "not mended: " + anvil.getCarried());

		anvil.setCarried(ItemStack.EMPTY);
		anvil.getSlot(0).set(tiny(Items.STICK, 3));
		player.closeContainer();
		helper.assertValueEqual(Testing.tinyCount(player, Items.STICK), 3, "what was left in it");
		helper.succeed();
	}

	// Rails

	private static BlockState rail() {
		return Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, RailShape.EAST_WEST);
	}

	private static List<LittleCart> carts(GameTestHelper helper) {
		return helper.getLevel().getEntitiesOfClass(LittleCart.class, new AABB(helper.absolutePos(BLOCK)).inflate(2.0));
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleRailsJoinIntoCorners(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, rail());
		build(helper, 5, rail());
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> set(helper, BLOCK, 5, 0, 9, Pixel.built(Blocks.RAIL.defaultBlockState())))
			.thenWaitUntil(() -> helper.assertValueEqual(at(helper, 5).getValue(RailBlock.SHAPE), RailShape.SOUTH_WEST, "the corner"))
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleCartRollsAndIsDetected(GameTestHelper helper) {
		floor(helper);
		build(helper, 1, Blocks.STONE.defaultBlockState());
		for (int x = 2; x <= 12; x++) {
			build(helper, x, x < 4
				? Blocks.POWERED_RAIL.defaultBlockState().setValue(PoweredRailBlock.SHAPE, RailShape.EAST_WEST)
				: x == 6 ? Blocks.DETECTOR_RAIL.defaultBlockState().setValue(DetectorRailBlock.SHAPE, RailShape.EAST_WEST) : rail());
		}
		set(helper, BLOCK, 6, 0, 9, Pixel.built(Blocks.REDSTONE_LAMP.defaultBlockState()));
		build(helper, 13, Blocks.STONE.defaultBlockState());
		double start = helper.absoluteVec(Testing.pixel(BLOCK, 3.0, 0, 8)).x;
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> helper.assertTrue(LittleCart.place(helper.getLevel(), first(helper, BLOCK).offset(2, 0, 8), LittleCart.Kind.PLAIN), "no cart"))
			.thenIdle(5)
			.thenExecute(() -> {
				set(helper, BLOCK, 2, 0, 9, Pixel.built(Blocks.REDSTONE_BLOCK.defaultBlockState()));
				set(helper, BLOCK, 3, 0, 9, Pixel.built(Blocks.REDSTONE_BLOCK.defaultBlockState()));
			})
			.thenWaitUntil(() -> helper.assertTrue(pixel(helper, BLOCK, 6, 0, 9).state().getValue(RedstoneLampBlock.LIT), "detector rail did not notice"))
			.thenExecute(() -> helper.assertTrue(carts(helper).getFirst().getX() > start, "did not roll"))
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void tinyPlayersSetDownAndRideLittleCarts(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, rail());
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 4.5, 0, 6.0), Items.AIR);
		Testing.hold(player, Items.MINECART, 1);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 4.5, 0.1, 8.5));
		helper.assertValueEqual(carts(helper).size(), 1, "carts");
		helper.assertTrue(player.getMainHandItem().isEmpty(), "still holding it");
		carts(helper).getFirst().interact(player, InteractionHand.MAIN_HAND);
		helper.assertTrue(player.getVehicle() instanceof LittleCart, "not riding");
		player.stopRiding();
		LittleCart cart = carts(helper).getFirst();
		for (int i = 0; i < 40 && cart.isAlive(); i++) {
			player.attack(cart);
		}
		helper.assertFalse(cart.isAlive(), "would not break");
		helper.assertTrue(items(helper).stream().anyMatch(item -> TinyItem.isTiny(item.getItem())), "no cart back");
		helper.succeed();
	}

	// Swimming

	private static void pool(GameTestHelper helper) {
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		for (int x = 4; x < 10; x++) {
			for (int y = 0; y < 6; y++) {
				for (int z = 6; z < 11; z++) {
					pixels.set(first(helper, BLOCK).offset(x, y, z), Pixel.built(Blocks.WATER.defaultBlockState()));
				}
			}
		}
		// Walls around it, or it would run all over the floor.
		for (int x = 3; x <= 10; x++) {
			for (int y = 0; y < 6; y++) {
				for (int z = 5; z <= 11; z++) {
					if (x == 3 || x == 10 || z == 5 || z == 11) {
						pixels.set(first(helper, BLOCK).offset(x, y, z), Pixel.built(Blocks.STONE.defaultBlockState()));
					}
				}
			}
		}
		helper.assertTrue(pixels.write(), "could not pour");
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void tinyPlayersSwimInDropsOfWater(GameTestHelper helper) {
		floor(helper);
		pool(helper);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 7.0, 0.0, 8.5), Items.AIR);
		for (int i = 0; i < 5; i++) {
			player.doTick();
		}
		helper.assertTrue(player.isInWater(), "not in the water");
		helper.assertTrue(player.isEyeInFluid(FluidTags.WATER), "head above water");
		helper.assertTrue(player.getAirSupply() < player.getMaxAirSupply(), "does not run out of breath");
		double before = player.getY();
		player.setJumping(true);
		for (int i = 0; i < 40; i++) {
			player.doTick();
		}
		helper.assertTrue(player.getY() > before + 1.0 / 16, "did not swim up: " + (player.getY() - before) * 16);
		helper.succeed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void tinyThingsFloatUp(GameTestHelper helper) {
		floor(helper);
		pool(helper);
		ItemEntity item = drop(helper, 7.0, 0.5, tiny(Items.STICK, 1));
		item.setNeverPickUp();
		double before = item.getY();
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(item.getY() > before + 3.0 / 16, "did not float up"))
			.thenSucceed();
	}

	// Pistons

	private static BlockState piston(Direction facing) {
		return Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, facing);
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littlePistonPushesPiecesOfBigBlocks(GameTestHelper helper) {
		floor(helper);
		build(helper, 5, piston(Direction.EAST));
		set(helper, BLOCK, 6, 0, 8, Pixel.natural(Blocks.STONE.defaultBlockState()));
		set(helper, BLOCK, 7, 0, 8, Pixel.natural(Blocks.DIRT.defaultBlockState()));
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> build(helper, 4, Blocks.REDSTONE_BLOCK.defaultBlockState()))
			.thenIdle(20)
			.thenExecute(() -> {
				helper.assertTrue(at(helper, 6).is(Blocks.PISTON_HEAD), "did not push");
				helper.assertTrue(pixel(helper, BLOCK, 7, 0, 8) == Pixel.natural(Blocks.STONE.defaultBlockState()), "the stone: " + at(helper, 7));
				helper.assertTrue(pixel(helper, BLOCK, 8, 0, 8) == Pixel.natural(Blocks.DIRT.defaultBlockState()), "the dirt: " + at(helper, 8));
				helper.assertTrue(items(helper).isEmpty(), "pieces fell off");
			})
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littlePistonPushesAPieceIntoTheNextBlock(GameTestHelper helper) {
		floor(helper);
		build(helper, 14, piston(Direction.EAST));
		set(helper, BLOCK, 15, 0, 8, Pixel.natural(Blocks.STONE.defaultBlockState()));
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> build(helper, 13, Blocks.REDSTONE_BLOCK.defaultBlockState()))
			.thenIdle(20)
			.thenExecute(() -> helper.assertTrue(
				pixel(helper, BLOCK.east(), 0, 0, 8) == Pixel.natural(Blocks.STONE.defaultBlockState()), "not next door"
			))
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littlePistonCannotPushObsidian(GameTestHelper helper) {
		floor(helper);
		build(helper, 5, piston(Direction.EAST));
		set(helper, BLOCK, 6, 0, 8, Pixel.natural(Blocks.OBSIDIAN.defaultBlockState()));
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> build(helper, 4, Blocks.REDSTONE_BLOCK.defaultBlockState()))
			.thenIdle(20)
			.thenExecute(() -> helper.assertFalse(at(helper, 5).getValue(PistonBaseBlock.EXTENDED), "pushed obsidian"))
			.thenSucceed();
	}

	// Other worlds

	@GameTest(template = EMPTY)
	public static void everyWorldHasItsOwnPlaceInTheHiddenOne(GameTestHelper helper) {
		BlockPos block = new BlockPos(12, 70, -30);
		BlockPos overworld = Hidden.of(Level.OVERWORLD, block);
		for (Depth depth : Depth.values()) {
			BlockPos there = Hidden.of(depth.level, block);
			helper.assertFalse(there.equals(overworld), depth + " is on top of the overworld");
			helper.assertTrue(Math.abs(there.getX()) < 30_000_000 && Math.abs(there.getZ()) < 30_000_000, depth + " is off the map");
		}
		helper.succeed();
	}
}
