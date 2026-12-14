package shrinkbeyond.dev;

import net.minecraft.world.item.DyeColor;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.tags.BlockTags;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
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
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.circuit.Hidden;
import shrinkbeyond.depth.Depth;
import shrinkbeyond.little.LittleArrow;
import shrinkbeyond.little.LittleCart;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.LittleContainer;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;

/** Little containers and rails, swimming in drops of water, and little pistons moving pieces of big blocks. */
@GameTestNamespace(ShrinkBeyond.ID)
public class ContraptionTests {
	private static final String EMPTY = Testing.EMPTY;
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);
	private static final int TIMEOUT = 3000;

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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleDispenserThrowsWhatIsInIt(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, dispenser(Direction.EAST));
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> inside(helper, 4).setItem(0, tiny(Items.STICK, 1)))
			.thenExecute(() -> build(helper, 3, Blocks.REDSTONE_BLOCK.defaultBlockState()))
			.thenWaitUntil(() -> {
				helper.assertTrue(inside(helper, 4).isEmpty(), "still inside");
				helper.assertTrue(items(helper).stream().anyMatch(item -> TinyItem.isTiny(item.getItem())), "nothing came out");
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleDispenserPoursAndScoopsWater(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, dispenser(Direction.EAST));
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> inside(helper, 4).setItem(0, tiny(Items.WATER_BUCKET, 1)))
			.thenExecute(() -> build(helper, 3, Blocks.REDSTONE_BLOCK.defaultBlockState()))
			.thenWaitUntil(() -> helper.assertTrue(
				at(helper, 5).is(Blocks.WATER), "no water in front: " + at(helper, 5) + ", inside " + TinyItem.grow(inside(helper, 4).getItem(0)) + " " + at(helper, 4)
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY)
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
		anvil.clicked(2, 0, ContainerInput.PICKUP, player);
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void tinyPlayersSetDownAndRideLittleCarts(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, rail());
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 4.5, 0, 6.0), Items.AIR);
		Testing.hold(player, Items.MINECART, 1);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 4.5, 0.1, 8.5));
		helper.assertValueEqual(carts(helper).size(), 1, "carts");
		helper.assertTrue(player.getMainHandItem().isEmpty(), "still holding it");
		carts(helper).getFirst().interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	private static final int[] ROWS = {1, 4, 7, 10, 13};

	/**
	 * Rows of little things that are about to go, which somebody digs up at another moment in each row. It has to happen
	 * between two ticks, as it does when a player does it.
	 *
	 * @param from where the block that is dug up is before that
	 * @param moved what is in every row, which is all still there or dug up afterwards. The first is the one that is dug up.
	 */
	private static GameTestSequence digWhileItMoves(GameTestHelper helper, Runnable move, int from, Block... moved) {
		ServerPlayer[] players = new ServerPlayer[ROWS.length];
		MinecraftServer server = helper.getLevel().getServer();
		var sequence = helper.startSequence().thenIdle(40).thenExecute(move);
		for (int i = 0; i < ROWS.length; i++) {
			int row = i;
			players[row] = Testing.tiny(helper, Testing.pixel(BLOCK, from + 0.5, 2, ROWS[row] + 0.5), Items.IRON_PICKAXE);
			players[row].getAttribute(Attributes.BLOCK_BREAK_SPEED).setBaseValue(1000.0);
			sequence.thenExecute(() -> server.schedule(new TickTask(0, () -> {
				if (pixel(helper, BLOCK, from, 0, ROWS[row]).state().is(moved[0])) {
					PixelActions.dig(players[row], new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(from, 0, ROWS[row]), 1));
					helper.assertFalse(pixel(helper, BLOCK, from, 0, ROWS[row]).state().is(moved[0]), "could not dig in row " + row);
				}
			}))).thenIdle(1);
		}
		return sequence.thenIdle(20).thenExecute(() -> {
			for (Block block : moved) {
				int there = 0;
				for (int x = 0; x < PixelGrid.SIZE; x++) {
					for (int row : ROWS) {
						there += pixel(helper, BLOCK, x, 0, row).state().is(block) ? 1 : 0;
					}
				}
				int found = 0;
				for (ServerPlayer player : players) {
					found += Testing.tinyCount(player, block.asItem());
				}
				helper.assertValueEqual(there + found, ROWS.length, "of " + block + ", of which lying around " + found);
				helper.assertTrue(block != moved[0] || found > 0, "nobody dug anything");
			}
		});
	}

	private static void expectPistons(GameTestHelper helper) {
		for (int row : ROWS) {
			BlockState piston = pixel(helper, BLOCK, 5, 0, row).state();
			helper.assertTrue(piston.getBlock() instanceof PistonBaseBlock, "the piston at " + row + " became " + piston);
		}
	}

	/** Every row has a sticky piston that is out, and pulls what is in front of it back in. */
	private static void digWhileItIsPulled(GameTestHelper helper, BlockState pulled) {
		floor(helper);
		for (int z : ROWS) {
			set(helper, BLOCK, 4, 0, z, Pixel.built(Blocks.REDSTONE_BLOCK.defaultBlockState()));
			set(helper, BLOCK, 5, 0, z, Pixel.built(Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST)));
			set(helper, BLOCK, 6, 0, z, Pixel.built(pulled));
		}
		digWhileItMoves(helper, () -> {
			for (int z : ROWS) {
				helper.assertTrue(pixel(helper, BLOCK, 7, 0, z).state().is(pulled.getBlock()), "not pushed out");
				set(helper, BLOCK, 4, 0, z, Pixel.AIR);
			}
		}, 7, pulled.getBlock()).thenExecute(() -> expectPistons(helper)).thenSucceed();
	}

	/** Every row has a piston that comes out into what stands in front of it. */
	private static void digWhileItIsPushed(GameTestHelper helper, int from, Block... moved) {
		digWhileItMoves(helper, () -> {
			for (int z : ROWS) {
				set(helper, BLOCK, 4, 0, z, Pixel.built(Blocks.REDSTONE_BLOCK.defaultBlockState()));
			}
		}, from, moved).thenExecute(() -> expectPistons(helper)).thenSucceed();
	}

	/** A dripleaf stem comes down by itself a moment after the leaf on it is gone. */
	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void diggingADripleafStemThatComesDownGivesItOnce(GameTestHelper helper) {
		floor(helper);
		for (int z : ROWS) {
			set(helper, BLOCK.below(), 6, 15, z, Pixel.built(Blocks.CLAY.defaultBlockState()));
			set(helper, BLOCK, 6, 1, z, Pixel.built(Blocks.BIG_DRIPLEAF.defaultBlockState()));
			set(helper, BLOCK, 6, 0, z, Pixel.built(Blocks.BIG_DRIPLEAF_STEM.defaultBlockState()));
		}
		digWhileItMoves(helper, () -> {
			for (int z : ROWS) {
				helper.assertTrue(pixel(helper, BLOCK, 6, 0, z).state().is(Blocks.BIG_DRIPLEAF_STEM), "no stem");
				set(helper, BLOCK, 6, 1, z, Pixel.AIR);
			}
		}, 6, Blocks.BIG_DRIPLEAF_STEM).thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void diggingWhatALittlePistonPullsGivesItOnce(GameTestHelper helper) {
		digWhileItIsPulled(helper, Blocks.DIAMOND_BLOCK.defaultBlockState());
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void diggingWetStairsALittlePistonPullsGivesThemOnce(GameTestHelper helper) {
		digWhileItIsPulled(helper, Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true));
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void diggingWhatALittlePistonPushesGivesItOnce(GameTestHelper helper) {
		floor(helper);
		for (int z : ROWS) {
			set(helper, BLOCK, 5, 0, z, Pixel.built(piston(Direction.EAST)));
			set(helper, BLOCK, 6, 0, z, Pixel.built(Blocks.DIAMOND_BLOCK.defaultBlockState()));
		}
		digWhileItIsPushed(helper, 6, Blocks.DIAMOND_BLOCK);
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void diggingInARowALittlePistonPushesLosesNothing(GameTestHelper helper) {
		floor(helper);
		for (int z : ROWS) {
			set(helper, BLOCK, 5, 0, z, Pixel.built(piston(Direction.EAST)));
			set(helper, BLOCK, 6, 0, z, Pixel.built(Blocks.DIAMOND_BLOCK.defaultBlockState()));
			set(helper, BLOCK, 7, 0, z, Pixel.built(Blocks.GOLD_BLOCK.defaultBlockState()));
			set(helper, BLOCK, 8, 0, z, Pixel.built(Blocks.LAPIS_BLOCK.defaultBlockState()));
		}
		digWhileItIsPushed(helper, 7, Blocks.GOLD_BLOCK, Blocks.DIAMOND_BLOCK, Blocks.LAPIS_BLOCK);
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void cuttingCaneALittlePistonCutsGivesItOnce(GameTestHelper helper) {
		floor(helper);
		for (int z : ROWS) {
			set(helper, BLOCK.below(), 6, 15, z, Pixel.built(Blocks.SAND.defaultBlockState()));
			set(helper, BLOCK.below(), 6, 15, z + 1, Pixel.built(Blocks.WATER.defaultBlockState()));
			set(helper, BLOCK, 5, 0, z, Pixel.built(piston(Direction.EAST)));
			set(helper, BLOCK, 6, 0, z, Pixel.built(Blocks.SUGAR_CANE.defaultBlockState()));
		}
		digWhileItIsPushed(helper, 6, Blocks.SUGAR_CANE);
	}

	/** Sand that falls at the very moment a piston pushes it goes one way or the other, not both. */
	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittlePistonDoesNotDoubleFallingSand(GameTestHelper helper) {
		floor(helper);
		for (int z : ROWS) {
			set(helper, BLOCK, 5, 3, z, Pixel.built(piston(Direction.EAST)));
			set(helper, BLOCK, 6, 2, z, Pixel.built(Blocks.STONE.defaultBlockState()));
			set(helper, BLOCK, 6, 3, z, Pixel.built(Blocks.SAND.defaultBlockState()));
		}
		var sequence = helper.startSequence().thenIdle(40).thenExecute(() -> {
			for (int z : ROWS) {
				helper.assertTrue(pixel(helper, BLOCK, 6, 3, z).state().is(Blocks.SAND), "no sand");
				set(helper, BLOCK, 6, 2, z, Pixel.AIR);
			}
		});
		for (int z : ROWS) {
			sequence.thenExecute(() -> set(helper, BLOCK, 4, 3, z, Pixel.built(Blocks.REDSTONE_BLOCK.defaultBlockState()))).thenIdle(1);
		}
		sequence.thenIdle(30).thenExecute(() -> {
			for (int z : ROWS) {
				int there = 0;
				for (int x = 0; x < PixelGrid.SIZE; x++) {
					for (int y = 0; y < PixelGrid.SIZE; y++) {
						there += pixel(helper, BLOCK, x, y, z).state().is(Blocks.SAND) ? 1 : 0;
					}
				}
				helper.assertValueEqual(there, 1, "sand in row " + z);
				helper.assertTrue(pixel(helper, BLOCK, 6, 3, z).state().is(Blocks.PISTON_HEAD), "the piston in row " + z + " did not push");
			}
		}).thenSucceed();
	}

	/** A block that somebody puts where a piston is about to push to holds it up, and neither is lost. */
	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void buildingInFrontOfALittlePistonLosesNothing(GameTestHelper helper) {
		floor(helper);
		for (int z : ROWS) {
			set(helper, BLOCK, 5, 0, z, Pixel.built(piston(Direction.EAST)));
			set(helper, BLOCK, 6, 0, z, Pixel.built(Blocks.DIAMOND_BLOCK.defaultBlockState()));
		}
		MinecraftServer server = helper.getLevel().getServer();
		List<ServerPlayer> players = new ArrayList<>();
		var sequence = helper.startSequence().thenIdle(40).thenExecute(() -> {
			for (int z : ROWS) {
				set(helper, BLOCK, 4, 0, z, Pixel.built(Blocks.REDSTONE_BLOCK.defaultBlockState()));
			}
		});
		for (int z : ROWS) {
			ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 7.5, 3, z + 0.5), Items.AIR);
			Testing.hold(player, Items.GOLD_BLOCK, 1);
			players.add(player);
			sequence.thenExecute(() -> server.schedule(new TickTask(0, () ->
				Testing.rightClick(player, Testing.hit(helper, BLOCK.below(), Direction.UP, 7.5, 16, z + 0.5))
			))).thenIdle(1);
		}
		sequence.thenIdle(20).thenExecute(() -> {
			for (Block block : new Block[] {Blocks.GOLD_BLOCK, Blocks.DIAMOND_BLOCK}) {
				int there = 0;
				for (int x = 0; x < PixelGrid.SIZE; x++) {
					for (int y = 0; y < 3; y++) {
						for (int z : ROWS) {
							there += pixel(helper, BLOCK, x, y, z).state().is(block) ? 1 : 0;
						}
					}
				}
				int held = players.stream().mapToInt(player -> Testing.tinyCount(player, block.asItem())).sum();
				helper.assertValueEqual(there + held, ROWS.length, "of " + block + ", of which not built " + held);
			}
		}).thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	/** The chunk next door comes in later than the one the piston is in. */
	@GameTest(structure = EMPTY, maxTicks = 12000)
	public static void littlePistonReachesIntoAChunkThatCameLate(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		// Two chunks around a forced one are there, and the third is not.
		ChunkPos forced = new ChunkPos(ChunkPos.containing(helper.absolutePos(BLOCK)).x() + 3000, 0);
		BlockPos block = new BlockPos(new ChunkPos(forced.x() + 2, 0).getMaxBlockX(), 100, 8);
		BlockPos origin = new BlockPos(block.getX() * 16, block.getY() * 16, block.getZ() * 16);
		Runnable isThere = () -> helper.assertTrue(level.getChunkSource().getChunkNow(forced.x() + 2, 0) != null, "not there yet");
		level.setChunkForced(forced.x(), forced.z(), true);
		helper.startSequence()
			.thenWaitUntil(isThere)
			.thenExecute(() -> {
				PixelLevel pixels = new PixelLevel(level);
				for (int x = 0; x < 15; x++) {
					pixels.set(origin.offset(x, 0, 8), Pixel.built(Blocks.STONE.defaultBlockState()));
					pixels.set(origin.offset(x, 1, 8), Pixel.built(Blocks.REDSTONE_WIRE.defaultBlockState()));
				}
				pixels.set(origin.offset(15, 1, 8), Pixel.built(piston(Direction.EAST)));
				pixels.set(origin.offset(-2, 1, 8), Pixel.built(Blocks.STONE.defaultBlockState()));
				pixels.updateNeighbours();
				helper.assertTrue(pixels.write(), "could not build");
			})
			.thenIdle(20)
			.thenExecute(() -> level.setChunkForced(forced.x(), forced.z(), false))
			.thenWaitUntil(() -> helper.assertFalse(level.isLoaded(block) || level.isLoaded(block.east()), "still there"))
			.thenIdle(20)
			.thenExecute(() -> level.setChunkForced(forced.x(), forced.z(), true))
			.thenWaitUntil(isThere)
			.thenIdle(20)
			.thenExecute(() -> {
				helper.assertFalse(level.isLoaded(block.east()), "came too soon");
				PixelLevel pixels = new PixelLevel(level);
				pixels.set(origin.offset(-1, 1, 8), Pixel.built(Blocks.REDSTONE_BLOCK.defaultBlockState()));
				helper.assertTrue(pixels.write(), "could not put down the power");
			})
			.thenIdle(20)
			.thenExecute(() -> level.setChunkForced(forced.x() + 3, forced.z(), true))
			.thenWaitUntil(() -> {
				helper.assertTrue(level.getChunkSource().getChunkNow(forced.x() + 3, 0) != null, "not next door yet");
				helper.assertTrue(new PixelLevel(level).pixel(origin.offset(16, 1, 8)).state().is(Blocks.PISTON_HEAD), "still held back");
			})
			.thenIdle(20)
			// The chunk with its head goes first and comes back later.
			.thenExecute(() -> level.setChunkForced(forced.x() + 3, forced.z(), false))
			.thenWaitUntil(() -> helper.assertFalse(level.isLoaded(block.east()), "still next door"))
			.thenIdle(20)
			.thenExecute(() -> helper.assertTrue(level.isLoaded(block), "all of it went"))
			.thenExecute(() -> level.setChunkForced(forced.x() + 3, forced.z(), true))
			.thenWaitUntil(() -> helper.assertTrue(level.getChunkSource().isPositionTicking(ChunkPos.containing(block).pack()), "does not go on"))
			.thenIdle(20)
			.thenExecute(() -> {
				PixelLevel pixels = new PixelLevel(level);
				helper.assertTrue(pixels.pixel(origin.offset(15, 1, 8)).state().is(Blocks.PISTON), "the piston broke");
				helper.assertTrue(pixels.pixel(origin.offset(16, 1, 8)).state().is(Blocks.PISTON_HEAD), "its head broke");
			})
			.thenExecute(() -> {
				level.setBlockAndUpdate(block, Blocks.AIR.defaultBlockState());
				level.setBlockAndUpdate(block.west(), Blocks.AIR.defaultBlockState());
				level.setBlockAndUpdate(block.east(), Blocks.AIR.defaultBlockState());
				level.setChunkForced(forced.x(), forced.z(), false);
				level.setChunkForced(forced.x() + 3, forced.z(), false);
			})
			.thenSucceed();
	}

	/** Who comes just close enough for their home to load and turns around leaves it in memory, and nothing says so when they are back. */
	@GameTest(structure = EMPTY, maxTicks = 12000)
	public static void littleThingsGoOnForWhoTurnedAroundOnTheWayHome(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ChunkPos home = new ChunkPos(ChunkPos.containing(helper.absolutePos(BLOCK)).x() + 3000, 1400);
		BlockPos block = new BlockPos(home.getMiddleBlockX(), 100, home.getMiddleBlockZ());
		BlockPos origin = new BlockPos(block.getX() * 16, block.getY() * 16, block.getZ() * 16);
		PixelBlockEntity[] built = new PixelBlockEntity[2];
		Set<Boolean> seen = new HashSet<>();
		Runnable ticks = () -> helper.assertTrue(level.getChunkSource().isPositionTicking(home.pack()), "not there yet");
		Runnable blinks = () -> {
			// Not a lamp, which takes so long to go out that it can stay lit beside a clock this fast.
			seen.add(new PixelLevel(level).pixel(origin.offset(8, 0, 8)).state().getValue(BlockStateProperties.POWERED));
			helper.assertTrue(seen.size() == 2, "stands still");
		};
		level.setChunkForced(home.x(), home.z(), true);
		helper.startSequence()
			.thenWaitUntil(ticks)
			.thenExecute(() -> {
				PixelLevel pixels = new PixelLevel(level);
				// Two observers that look at each other never stop.
				pixels.set(origin.offset(7, 0, 8), Pixel.built(Blocks.OBSERVER.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST)));
				pixels.set(origin.offset(8, 0, 8), Pixel.built(Blocks.OBSERVER.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.WEST)));
				pixels.updateNeighbours();
				helper.assertTrue(pixels.write(), "could not build");
				built[0] = (PixelBlockEntity) level.getBlockEntity(block);
			})
			.thenWaitUntil(blinks)
			.thenExecute(() -> level.setChunkForced(home.x(), home.z(), false))
			.thenWaitUntil(() -> helper.assertTrue(built[0].isRemoved(), "still in memory"))
			// Two chunks away from one that goes on, a chunk is only there.
			.thenExecute(() -> level.setChunkForced(home.x() + 2, home.z(), true))
			.thenWaitUntil(() -> helper.assertTrue(level.getChunkSource().getChunkNow(home.x(), home.z()) != null, "does not load"))
			.thenExecute(() -> built[1] = (PixelBlockEntity) level.getBlockEntity(block))
			.thenIdle(10)
			.thenExecute(() -> {
				helper.assertFalse(level.getChunkSource().isPositionTicking(home.pack()), "goes on already");
				level.setChunkForced(home.x() + 5, home.z(), true);
				level.setChunkForced(home.x() + 2, home.z(), false);
			})
			.thenWaitUntil(() -> helper.assertFalse(level.isLoaded(block), "still loaded"))
			.thenIdle(20)
			.thenExecute(() -> level.setChunkForced(home.x(), home.z(), true))
			.thenWaitUntil(ticks)
			.thenExecute(() -> {
				helper.assertTrue(level.getBlockEntity(block) == built[1] && !built[1].isRemoved(), "it did leave memory");
				seen.clear();
			})
			.thenWaitUntil(blinks)
			.thenExecute(() -> {
				level.setBlockAndUpdate(block, Blocks.AIR.defaultBlockState());
				level.setChunkForced(home.x(), home.z(), false);
				level.setChunkForced(home.x() + 5, home.z(), false);
			})
			.thenSucceed();
	}

	/** Who comes home from one side has the chunk with one half of it first. */
	@GameTest(structure = EMPTY, maxTicks = 12000)
	public static void littleBedAcrossChunksStaysWhole(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ChunkPos forced = new ChunkPos(ChunkPos.containing(helper.absolutePos(BLOCK)).x() + 3000, 700);
		BlockPos near = new BlockPos(new ChunkPos(forced.x() + 2, 0).getMaxBlockX(), 100, forced.getMinBlockZ() + 8);
		BlockPos far = near.east();
		BlockPos origin = new BlockPos(near.getX() * 16, near.getY() * 16, near.getZ() * 16);
		BlockState bed = Blocks.BED.pick(DyeColor.RED).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST);
		Function<BlockPos, Boolean> ticks = at -> level.getChunkSource().isPositionTicking(ChunkPos.containing(at).pack());
		Consumer<Boolean> home = there -> {
			level.setChunkForced(forced.x() + 2, forced.z(), there);
			level.setChunkForced(forced.x() + 3, forced.z(), there);
		};
		IntConsumer isBed = x -> helper.assertTrue(new PixelLevel(level).pixel(origin.offset(x, 1, 8)).state().is(Blocks.BED.pick(DyeColor.RED)), "half of it is gone at " + x);
		home.accept(true);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(ticks.apply(near) && ticks.apply(far), "not there yet"))
			.thenExecute(() -> {
				PixelLevel pixels = new PixelLevel(level);
				for (int x = 13; x < 19; x++) {
					pixels.set(origin.offset(x, 0, 8), Pixel.built(Blocks.STONE.defaultBlockState()));
				}
				// Something that works on both sides, or nobody looks after them.
				pixels.set(origin.offset(13, 1, 8), Pixel.built(Blocks.REDSTONE_WIRE.defaultBlockState()));
				pixels.set(origin.offset(18, 1, 8), Pixel.built(Blocks.REDSTONE_WIRE.defaultBlockState()));
				pixels.set(origin.offset(15, 1, 8), Pixel.built(bed.setValue(BlockStateProperties.BED_PART, BedPart.HEAD)));
				pixels.set(origin.offset(16, 1, 8), Pixel.built(bed));
				helper.assertTrue(pixels.write(), "could not build");
			})
			.thenIdle(40)
			.thenExecute(() -> {
				isBed.accept(15);
				isBed.accept(16);
				home.accept(false);
			})
			.thenWaitUntil(() -> helper.assertFalse(level.isLoaded(near) || level.isLoaded(far), "still there"))
			.thenIdle(40)
			.thenExecute(() -> level.setChunkForced(forced.x(), forced.z(), true))
			.thenWaitUntil(() -> helper.assertTrue(level.getChunkSource().getChunkNow(forced.x() + 2, forced.z()) != null, "not back yet"))
			.thenIdle(60)
			.thenExecute(() -> {
				helper.assertFalse(level.isLoaded(far), "came too soon");
				isBed.accept(15);
				home.accept(true);
			})
			.thenWaitUntil(() -> helper.assertTrue(ticks.apply(near) && ticks.apply(far), "does not go on"))
			.thenIdle(40)
			.thenExecute(() -> {
				isBed.accept(15);
				isBed.accept(16);
				level.setBlockAndUpdate(near, Blocks.AIR.defaultBlockState());
				level.setBlockAndUpdate(far, Blocks.AIR.defaultBlockState());
				level.setChunkForced(forced.x(), forced.z(), false);
				home.accept(false);
			})
			.thenSucceed();
	}

	/** Its chunk is there, but nothing goes on in it yet. Who wants something from it does not have to wait for that. */
	@GameTest(structure = EMPTY, maxTicks = 12000)
	public static void littleLeverWorksBeforeItsChunkGoesOn(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ChunkPos forced = new ChunkPos(ChunkPos.containing(helper.absolutePos(BLOCK)).x() + 3000, 300);
		BlockPos block = new ChunkPos(forced.x() + 2, forced.z()).getBlockAt(8, 100, 8);
		BlockPos origin = new BlockPos(block.getX() * 16, block.getY() * 16, block.getZ() * 16);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8, 0, 8), Items.AIR);
		level.setChunkForced(forced.x(), forced.z(), true);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(level.getChunkSource().getChunkNow(forced.x() + 2, forced.z()) != null, "not there yet"))
			.thenExecute(() -> {
				helper.assertFalse(level.getChunkSource().isPositionTicking(ChunkPos.containing(block).pack()), "goes on already");
				PixelLevel pixels = new PixelLevel(level);
				pixels.set(origin.offset(8, 0, 8), Pixel.built(Blocks.STONE.defaultBlockState()));
				pixels.set(origin.offset(8, 1, 8), Pixel.built(Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR)));
				helper.assertTrue(pixels.write(), "could not build");
				helper.assertTrue(Circuits.use(level, block, PixelGrid.index(8, 1, 8), player, Direction.UP), "nothing to pull");
			})
			.thenWaitUntil(() -> helper.assertTrue(
				new PixelLevel(level).pixel(origin.offset(8, 1, 8)).state().getValue(BlockStateProperties.POWERED), "not pulled"
			))
			.thenExecute(() -> {
				level.setBlockAndUpdate(block, Blocks.AIR.defaultBlockState());
				level.setChunkForced(forced.x(), forced.z(), false);
			})
			.thenSucceed();
	}

	/** What goes on beside it, in a chunk where things still move, does not make it go on. */
	@GameTest(structure = EMPTY, maxTicks = 12000)
	public static void littleButtonWaitsBesideAMachineThatGoesOn(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ChunkPos forced = new ChunkPos(ChunkPos.containing(helper.absolutePos(BLOCK)).x() + 3000, 500);
		BlockPos waits = new BlockPos(new ChunkPos(forced.x() + 2, 0).getMinBlockX(), 100, forced.getMinBlockZ() + 8);
		BlockPos goesOn = waits.west();
		BlockPos origin = new BlockPos(waits.getX() * 16, waits.getY() * 16, waits.getZ() * 16);
		Supplier<Boolean> ticks = () -> level.getChunkSource().isPositionTicking(ChunkPos.containing(waits).pack());
		IntFunction<Boolean> pressed = x -> new PixelLevel(level).pixel(origin.offset(x, 1, 8)).state().getValue(BlockStateProperties.POWERED);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8, 0, 8), Items.AIR);
		level.setChunkForced(forced.x(), forced.z(), true);
		level.setChunkForced(forced.x() + 2, forced.z(), true);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(ticks.get(), "not there yet"))
			.thenExecute(() -> {
				PixelLevel pixels = new PixelLevel(level);
				for (int x : new int[] {-8, 8}) {
					pixels.set(origin.offset(x, 0, 8), Pixel.built(Blocks.STONE.defaultBlockState()));
					pixels.set(origin.offset(x, 1, 8), Pixel.built(Blocks.OAK_BUTTON.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR)));
				}
				helper.assertTrue(pixels.write(), "could not build");
			})
			.thenIdle(20)
			.thenExecute(() -> {
				helper.assertTrue(Circuits.use(level, waits, PixelGrid.index(8, 1, 8), player, Direction.UP), "nothing to press");
				level.setChunkForced(forced.x() + 2, forced.z(), false);
			})
			.thenWaitUntil(() -> helper.assertFalse(ticks.get(), "goes on"))
			.thenExecute(() -> {
				helper.assertTrue(pressed.apply(8), "came up too soon");
				helper.assertTrue(Circuits.use(level, goesOn, PixelGrid.index(8, 1, 8), player, Direction.UP), "nothing to press beside it");
			})
			.thenIdle(5)
			.thenWaitUntil(() -> helper.assertFalse(pressed.apply(-8), "stays pressed beside it"))
			.thenIdle(20)
			.thenExecute(() -> {
				helper.assertTrue(pressed.apply(8), "went on without anybody");
				level.setChunkForced(forced.x() + 2, forced.z(), true);
			})
			.thenWaitUntil(() -> helper.assertFalse(pressed.apply(8), "stays pressed"))
			.thenExecute(() -> {
				level.setBlockAndUpdate(waits, Blocks.AIR.defaultBlockState());
				level.setBlockAndUpdate(goesOn, Blocks.AIR.defaultBlockState());
				level.setChunkForced(forced.x(), forced.z(), false);
				level.setChunkForced(forced.x() + 2, forced.z(), false);
			})
			.thenSucceed();
	}

	/** Nobody is near any more, so it stands still and its chunk goes, and it goes on when somebody comes back. */
	@GameTest(structure = EMPTY, maxTicks = 12000)
	public static void littleButtonWaitsForSomebodyToComeBack(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ChunkPos chunk = new ChunkPos(ChunkPos.containing(helper.absolutePos(BLOCK)).x() + 3000, 100);
		BlockPos block = chunk.getBlockAt(8, 100, 8);
		BlockPos origin = new BlockPos(block.getX() * 16, block.getY() * 16, block.getZ() * 16);
		Runnable isThere = () -> helper.assertTrue(level.getChunkSource().isPositionTicking(chunk.pack()), "not there yet");
		Supplier<BlockState> button = () -> new PixelLevel(level).pixel(origin.offset(8, 1, 8)).state();
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8, 0, 8), Items.AIR);
		level.setChunkForced(chunk.x(), chunk.z(), true);
		helper.startSequence()
			.thenWaitUntil(isThere)
			.thenExecute(() -> {
				PixelLevel pixels = new PixelLevel(level);
				pixels.set(origin.offset(8, 0, 8), Pixel.built(Blocks.STONE.defaultBlockState()));
				pixels.set(origin.offset(8, 1, 8), Pixel.built(Blocks.OAK_BUTTON.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR)));
				helper.assertTrue(pixels.write(), "could not build");
			})
			.thenIdle(20)
			.thenExecute(() -> {
				helper.assertTrue(Circuits.use(level, block, PixelGrid.index(8, 1, 8), player, Direction.UP), "nothing to press");
				level.setChunkForced(chunk.x(), chunk.z(), false);
			})
			.thenIdle(3)
			.thenExecute(() -> helper.assertFalse(level.isLoaded(block), "its chunk stays"))
			.thenIdle(60)
			.thenExecute(() -> level.setChunkForced(chunk.x(), chunk.z(), true))
			.thenWaitUntil(() -> helper.assertTrue(level.getChunkSource().getChunkNow(chunk.x(), chunk.z()) != null, "not back yet"))
			.thenExecute(() -> helper.assertTrue(button.get().getValue(BlockStateProperties.POWERED), "went on without anybody"))
			.thenWaitUntil(() -> helper.assertFalse(button.get().getValue(BlockStateProperties.POWERED), "stays pressed"))
			.thenExecute(() -> {
				level.setBlockAndUpdate(block, Blocks.AIR.defaultBlockState());
				level.setChunkForced(chunk.x(), chunk.z(), false);
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY)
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
