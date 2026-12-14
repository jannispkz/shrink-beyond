package shrinkbeyond.dev;

import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.OldMinecartBehavior;
import net.minecraft.world.item.DyeColor;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.entity.vehicle.minecart.Minecart;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DetectorRailBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.little.LittleArrow;
import shrinkbeyond.little.LittleCart;
import shrinkbeyond.little.Littles;
import shrinkbeyond.little.LittleThrown;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.LittleContainer;
import shrinkbeyond.play.LittleFire;
import shrinkbeyond.play.TinyItem;

/** Little water that flows, the other little minecarts, and what dispensers shoot. */
@GameTestNamespace(ShrinkBeyond.ID)
public class FlowTests {
	private static final String EMPTY = Testing.EMPTY;
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);
	/** Long, since ticks fly by here while the hidden world is still loading. */
	private static final int TIMEOUT = 10000;
	private static final int SETTLED = 140;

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

	private static void set(GameTestHelper helper, BlockPos block, int x, int y, int z, Pixel pixel) {
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		pixels.set(first(helper, block).offset(x, y, z), pixel);
		pixels.updateNeighbours();
		helper.assertTrue(pixels.write(), "could not build");
	}

	/** Builds in a row along the middle of the floor of a block. */
	private static void build(GameTestHelper helper, int x, BlockState state) {
		set(helper, BLOCK, x, 0, 8, Pixel.built(state));
	}

	private static BlockState at(GameTestHelper helper, BlockPos block, int x, int y, int z) {
		PixelGrid grid = Pixels.read(helper.getLevel(), helper.absolutePos(block));
		return grid == null ? Blocks.BEDROCK.defaultBlockState() : grid.get(x, y, z);
	}

	private static BlockState at(GameTestHelper helper, int x) {
		return at(helper, BLOCK, x, 0, 8);
	}

	private static BlockState water() {
		return Blocks.WATER.defaultBlockState();
	}

	private static BlockState stone() {
		return Blocks.STONE.defaultBlockState();
	}

	private static LittleContainer inside(GameTestHelper helper, int x) {
		PixelBlockEntity pixels = (PixelBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(BLOCK));
		return pixels.container(PixelGrid.index(x, 0, 8));
	}

	private static ItemStack tiny(Item item, int count) {
		return TinyItem.shrink(new ItemStack(item, count));
	}

	private static <T extends Entity> List<T> all(GameTestHelper helper, Class<T> kind) {
		return helper.getLevel().getEntitiesOfClass(kind, new AABB(helper.absolutePos(BLOCK)).inflate(2.0));
	}

	private static LittleCart cart(GameTestHelper helper, int x, int y, LittleCart.Kind kind) {
		helper.assertTrue(LittleCart.place(helper.getLevel(), first(helper, BLOCK).offset(x, y, 8), kind), "no cart");
		return all(helper, LittleCart.class).getLast();
	}

	private static BlockState rail() {
		return Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, RailShape.EAST_WEST);
	}

	private static BlockState dispenser() {
		return Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.EAST);
	}

	/** A little dispenser at 4 with this in it, set off by a block of redstone. */
	private static void shoot(GameTestHelper helper, ItemStack stack) {
		inside(helper, 4).setItem(0, stack);
		build(helper, 3, Blocks.REDSTONE_BLOCK.defaultBlockState());
	}

	// Water

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleWaterRunsAndDriesUp(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, water());
		helper.startSequence()
			.thenWaitUntil(() -> {
				helper.assertTrue(at(helper, 7).is(Blocks.WATER), "did not run");
				helper.assertFalse(at(helper, 7).getFluidState().isSource(), "a source out of nothing");
				helper.assertTrue(at(helper, 11).is(Blocks.WATER), "stopped early");
			})
			.thenIdle(20)
			.thenExecute(() -> {
				helper.assertTrue(at(helper, 12).isAir(), "ran further than seven");
				build(helper, 4, Blocks.AIR.defaultBlockState());
			})
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 7).isAir() && at(helper, 11).isAir(), "did not dry up"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleWaterFallsIntoTheBlockBelow(GameTestHelper helper) {
		floor(helper);
		set(helper, BLOCK.above(), 8, 3, 8, Pixel.built(water()));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(at(helper, BLOCK, 8, 0, 8).is(Blocks.WATER), "did not fall"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleWaterWashesCropsAway(GameTestHelper helper) {
		floor(helper);
		set(helper, BLOCK.below(), 6, 15, 8, Pixel.built(Blocks.FARMLAND.defaultBlockState()));
		build(helper, 6, Blocks.WHEAT.defaultBlockState());
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> build(helper, 4, water()))
			.thenWaitUntil(() -> {
				helper.assertTrue(at(helper, 6).is(Blocks.WATER), "wheat still there");
				helper.assertTrue(
					all(helper, ItemEntity.class).stream().anyMatch(item -> TinyItem.grow(item.getItem()).is(Items.WHEAT_SEEDS)), "no seed"
				);
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void bigWaterRunsIntoAHoleDugNextToIt(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.STONE);
		for (BlockPos wall : List.of(BLOCK.east(2), BLOCK.east().north(), BLOCK.east().south())) {
			helper.setBlock(wall, Blocks.STONE);
		}
		helper.setBlock(BLOCK.east(), Blocks.WATER);
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> {
				set(helper, BLOCK, 15, 4, 8, Pixel.AIR);
				set(helper, BLOCK, 14, 4, 8, Pixel.AIR);
			})
			.thenWaitUntil(() -> helper.assertTrue(at(helper, BLOCK, 14, 4, 8).is(Blocks.WATER), "hole stayed dry: " + at(helper, BLOCK, 15, 4, 8)))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void bigWaterRunsIntoAHoleThatWasThereBefore(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.STONE);
		for (BlockPos wall : List.of(BLOCK.east(2), BLOCK.east().north(), BLOCK.east().south())) {
			helper.setBlock(wall, Blocks.STONE);
		}
		set(helper, BLOCK, 15, 4, 8, Pixel.AIR);
		set(helper, BLOCK, 14, 4, 8, Pixel.AIR);
		helper.startSequence()
			.thenIdle(40)
			.thenExecute(() -> helper.setBlock(BLOCK.east(), Blocks.WATER))
			.thenWaitUntil(() -> helper.assertTrue(at(helper, BLOCK, 14, 4, 8).is(Blocks.WATER), "hole stayed dry: " + at(helper, BLOCK, 15, 4, 8)))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void bigWaterWithPlantsInItRunsIntoAHole(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.STONE);
		for (Direction side : new Direction[] {Direction.EAST, Direction.WEST}) {
			BlockPos plant = BLOCK.relative(side);
			for (BlockPos wall : List.of(plant.relative(side), plant.north(), plant.south())) {
				helper.setBlock(wall, Blocks.STONE);
			}
			helper.setBlock(plant, side == Direction.EAST ? Blocks.SEAGRASS : Blocks.KELP);
		}
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> {
				for (int x : new int[] {0, 1, 14, 15}) {
					set(helper, BLOCK, x, 4, 8, Pixel.AIR);
				}
			})
			.thenWaitUntil(() -> {
				helper.assertTrue(at(helper, BLOCK, 14, 4, 8).is(Blocks.WATER), "dry next to seagrass");
				helper.assertTrue(at(helper, BLOCK, 1, 4, 8).is(Blocks.WATER), "dry next to kelp");
			})
			.thenExecute(() -> {
				helper.assertBlockPresent(Blocks.SEAGRASS, BLOCK.east());
				helper.assertBlockPresent(Blocks.KELP, BLOCK.west());
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aShallowStreamOnlyRunsInBelowItsSurface(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.STONE);
		// The spring is five blocks away, around a corner, so the stream is less than half as high.
		BlockPos stream = BLOCK.east();
		for (BlockPos wall : List.of(new BlockPos(1, 2, 0), new BlockPos(2, 2, 1), new BlockPos(3, 2, 1), new BlockPos(3, 2, 3), new BlockPos(4, 2, 3))) {
			helper.setBlock(wall, Blocks.STONE);
		}
		helper.setBlock(new BlockPos(2, 2, 0), Blocks.WATER);
		for (int y : new int[] {2, 10}) {
			set(helper, BLOCK, 15, y, 8, Pixel.AIR);
			set(helper, BLOCK, 14, y, 8, Pixel.AIR);
		}
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(helper.getBlockState(stream).getFluidState().getAmount() == 3, "no stream"))
			.thenWaitUntil(() -> helper.assertTrue(at(helper, BLOCK, 14, 2, 8).is(Blocks.WATER), "no water below the surface"))
			.thenIdle(20)
			.thenExecute(() -> {
				helper.assertTrue(at(helper, BLOCK, 15, 10, 8).isAir(), "water far above the surface");
				// With more of it on top, it stands all the way up.
				helper.setBlock(stream.above(), Blocks.WATER);
			})
			.thenWaitUntil(() -> helper.assertTrue(at(helper, BLOCK, 14, 10, 8).is(Blocks.WATER), "still dry under water"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleLavaStaysHotAboveAShallowStream(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.STONE);
		BlockPos stream = BLOCK.east();
		for (BlockPos wall : List.of(new BlockPos(1, 2, 0), new BlockPos(2, 2, 1), new BlockPos(3, 2, 1), new BlockPos(3, 2, 3), new BlockPos(4, 2, 3))) {
			helper.setBlock(wall, Blocks.STONE);
		}
		helper.setBlock(new BlockPos(2, 2, 0), Blocks.WATER);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(helper.getBlockState(stream).getFluidState().getAmount() == 3, "no stream"))
			.thenExecute(() -> {
				for (int y : new int[] {2, 10}) {
					set(helper, BLOCK, 15, y, 8, Pixel.AIR);
					set(helper, BLOCK, 14, y, 8, Pixel.built(Blocks.LAVA.defaultBlockState()));
				}
			})
			// Which one it is goes by whether the water or the lava gets there first.
			.thenWaitUntil(() -> helper.assertTrue(
				at(helper, BLOCK, 14, 2, 8).is(Blocks.OBSIDIAN) || at(helper, BLOCK, 15, 2, 8).is(Blocks.COBBLESTONE), "still hot below the surface"
			))
			.thenWaitUntil(() -> helper.assertTrue(at(helper, BLOCK, 15, 10, 8).is(Blocks.LAVA), "did not run to the edge"))
			.thenIdle(40)
			.thenExecute(() -> {
				helper.assertTrue(at(helper, BLOCK, 15, 10, 8).is(Blocks.LAVA), "went hard at the edge");
				helper.assertTrue(at(helper, BLOCK, 14, 10, 8).getFluidState().isSource(), "went hard");
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleSpongeSoaksUpAPoolThatWasAlreadyThere(GameTestHelper helper) {
		floor(helper);
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		for (int x = 4; x < 12; x++) {
			for (int z = 4; z < 12; z++) {
				boolean rim = x == 4 || x == 11 || z == 4 || z == 11;
				pixels.set(first(helper, BLOCK).offset(x, 0, z), Pixel.built(rim ? stone() : water()));
			}
		}
		helper.assertTrue(pixels.write(), "could not build");
		helper.startSequence()
			// By then nothing looks after the water any more, as it stands still.
			.thenIdle(SETTLED)
			.thenExecute(() -> {
				helper.assertTrue(at(helper, 7).is(Blocks.WATER), "no pool");
				set(helper, BLOCK, 7, 1, 7, Pixel.built(Blocks.SPONGE.defaultBlockState()));
			})
			.thenWaitUntil(() -> helper.assertTrue(at(helper, BLOCK, 7, 1, 7).is(Blocks.WET_SPONGE), "still dry"))
			.thenWaitUntil(() -> helper.assertTrue(at(helper, BLOCK, 7, 0, 7).isAir(), "water left"))
			.thenSucceed();
	}

	/** The blocks it falls through are only looked after one by one. */
	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleTntFallsToAFloorFarBelow(GameTestHelper helper) {
		floor(helper);
		for (int x = 6; x < 11; x++) {
			set(helper, BLOCK, x, 0, 8, Pixel.built(Blocks.GLASS.defaultBlockState()));
		}
		BlockPos high = BLOCK.above(2);
		set(helper, high, 8, 8, 8, Pixel.built(Blocks.REDSTONE_LAMP.defaultBlockState()));
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> {
				helper.assertTrue(Circuits.prime(helper.getLevel(), helper.absolutePos(high), PixelGrid.index(8, 4, 8)), "not lit");
				set(helper, high, 8, 8, 8, Pixel.AIR);
			})
			.thenWaitUntil(() -> helper.assertTrue(at(helper, BLOCK, 8, 0, 8).isAir(), "fell through the floor"))
			.thenSucceed();
	}

	/** A stream from a spring at 3, between two walls. */
	private static void channel(GameTestHelper helper) {
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		for (int x = 2; x <= 13; x++) {
			pixels.set(first(helper, BLOCK).offset(x, 0, 7), Pixel.built(stone()));
			pixels.set(first(helper, BLOCK).offset(x, 0, 9), Pixel.built(stone()));
		}
		pixels.set(first(helper, BLOCK).offset(2, 0, 8), Pixel.built(stone()));
		pixels.set(first(helper, BLOCK).offset(3, 0, 8), Pixel.built(water()));
		helper.assertTrue(pixels.write(), "could not build");
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aStreamCarriesTinyPlayers(GameTestHelper helper) {
		floor(helper);
		channel(helper);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 10).is(Blocks.WATER), "no stream"))
			.thenExecute(() -> {
				ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 6.5, 0.0, 8.5), Items.AIR);
				double before = player.getX();
				for (int i = 0; i < 40; i++) {
					player.doTick();
				}
				helper.assertTrue(player.getX() > before + 0.5 / 16, "not carried along: " + (player.getX() - before) * 16);
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aStreamCarriesTinyThings(GameTestHelper helper) {
		floor(helper);
		channel(helper);
		ItemEntity[] stick = new ItemEntity[1];
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 10).is(Blocks.WATER), "no stream"))
			.thenExecute(() -> {
				Vec3 place = helper.absoluteVec(Testing.pixel(BLOCK, 5.5, 0.2, 8.5));
				stick[0] = new ItemEntity(helper.getLevel(), place.x, place.y, place.z, tiny(Items.STICK, 1), 0.0, 0.0, 0.0);
				stick[0].setNeverPickUp();
				helper.getLevel().addFreshEntity(stick[0]);
			})
			.thenWaitUntil(() -> helper.assertTrue(
				stick[0].getX() > helper.absoluteVec(Testing.pixel(BLOCK, 7.5, 0, 8.5)).x, "not carried along"
			))
			.thenSucceed();
	}

	// Carts

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleHoppersLoadAndUnloadCarts(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, rail());
		set(helper, BLOCK, 4, 1, 8, Pixel.built(Blocks.HOPPER.defaultBlockState()));
		build(helper, 7, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.EAST));
		set(helper, BLOCK, 7, 1, 8, Pixel.built(rail()));
		build(helper, 8, Blocks.DROPPER.defaultBlockState());
		LittleCart[] carts = new LittleCart[2];
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> {
				carts[0] = cart(helper, 4, 0, LittleCart.Kind.CHEST);
				carts[1] = cart(helper, 7, 1, LittleCart.Kind.CHEST);
				carts[1].container().setItem(0, tiny(Items.STICK, 2));
				PixelBlockEntity pixels = (PixelBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(BLOCK));
				pixels.container(PixelGrid.index(4, 1, 8)).setItem(0, tiny(Items.STICK, 3));
			})
			.thenWaitUntil(() -> {
				helper.assertValueEqual(carts[0].container().countItem(tiny(Items.STICK, 1).getItem()), 3, "sticks loaded");
				helper.assertValueEqual(inside(helper, 8).countItem(tiny(Items.STICK, 1).getItem()), 2, "sticks unloaded");
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aComparatorReadsACartOnADetectorRail(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, Blocks.DETECTOR_RAIL.defaultBlockState().setValue(DetectorRailBlock.SHAPE, RailShape.NORTH_SOUTH));
		build(helper, 5, Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING, Direction.WEST));
		build(helper, 6, Blocks.REDSTONE_LAMP.defaultBlockState());
		LittleCart[] cart = new LittleCart[1];
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> cart[0] = cart(helper, 4, 0, LittleCart.Kind.CHEST))
			.thenIdle(30)
			.thenExecute(() -> {
				helper.assertFalse(at(helper, 6).getValue(RedstoneLampBlock.LIT), "lit by an empty cart");
				cart[0].container().setItem(0, tiny(Items.STICK, 64));
			})
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 6).getValue(RedstoneLampBlock.LIT), "lamp dark"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aCartWithAHopperPicksThingsUpAndSpillsThem(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, rail());
		LittleCart[] cart = new LittleCart[1];
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> {
				cart[0] = cart(helper, 4, 0, LittleCart.Kind.HOPPER);
				Vec3 place = helper.absoluteVec(Testing.pixel(BLOCK, 4.5, 1.2, 8.5));
				helper.getLevel().addFreshEntity(new ItemEntity(helper.getLevel(), place.x, place.y, place.z, tiny(Items.STICK, 1), 0.0, 0.0, 0.0));
			})
			.thenWaitUntil(() -> helper.assertValueEqual(cart[0].container().countItem(tiny(Items.STICK, 1).getItem()), 1, "stick in the cart"))
			.thenExecute(() -> {
				cart[0].hurtServer(helper.getLevel(), helper.getLevel().damageSources().generic(), 100.0F);
				helper.assertValueEqual(all(helper, ItemEntity.class).size(), 2, "the cart and the stick");
			})
			.thenSucceed();
	}

	private static OldMinecartBehavior track(AbstractMinecart cart) {
		return (OldMinecartBehavior) cart.getBehavior();
	}

	/** Drawn on every kind of little track, a little cart sits and leans just like a big one on big track. */
	@GameTest(structure = EMPTY)
	public static void littleCartsLeanWithTheTrack(GameTestHelper helper) {
		floor(helper);
		BlockPos block = new BlockPos(1, 2, 1);
		// A rail going up leans on the block beside it.
		Direction.Plane.HORIZONTAL.forEach(side -> helper.setBlock(block.relative(side), Blocks.STONE));
		Minecart big = EntityTypes.MINECART.create(helper.getLevel(), EntitySpawnReason.COMMAND);
		LittleCart little = Littles.CART.get().create(helper.getLevel(), EntitySpawnReason.COMMAND);
		Vec3 bigCorner = Vec3.atLowerCornerOf(helper.absolutePos(block));
		Vec3 littleCorner = Vec3.atLowerCornerOf(first(helper, BLOCK).offset(4, 0, 8)).scale(1.0 / 16);
		for (RailShape shape : RailShape.values()) {
			BlockState rail = Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, shape);
			helper.setBlock(block, rail);
			helper.assertValueEqual(helper.getBlockState(block), rail, "big rail");
			build(helper, 4, rail);
			Vec3 in = new Vec3(0.6, shape.isSlope() ? 0.6 : 0.1, 0.7);
			Vec3 onBig = bigCorner.add(in);
			Vec3 onLittle = littleCorner.add(in.scale(1.0 / 16));
			for (double further : new double[] {-0.3, 0.0, 0.3}) {
				Vec3 bigTrack = track(big).getPosOffs(onBig.x, onBig.y, onBig.z, further);
				Vec3 littleTrack = track(little).getPosOffs(onLittle.x, onLittle.y, onLittle.z, further);
				helper.assertTrue(bigTrack != null == (littleTrack != null), shape + " is only there for one of them");
				if (bigTrack != null) {
					double apart = bigTrack.subtract(onBig).distanceTo(littleTrack.subtract(onLittle));
					helper.assertTrue(apart < 1.0E-6, shape + " is off by " + apart);
				}
			}
			helper.assertTrue(track(little).getPos(onLittle.x, onLittle.y, onLittle.z) != null, "no track on " + shape);
		}
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void anActivatorRailThrowsRidersOff(GameTestHelper helper) {
		floor(helper);
		set(helper, BLOCK, 4, 0, 9, Pixel.built(Blocks.REDSTONE_BLOCK.defaultBlockState()));
		build(helper, 4, Blocks.ACTIVATOR_RAIL.defaultBlockState().setValue(PoweredRailBlock.SHAPE, RailShape.EAST_WEST));
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 4.5, 0, 6.0), Items.AIR);
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> {
				LittleCart cart = cart(helper, 4, 0, LittleCart.Kind.PLAIN);
				helper.assertTrue(player.startRiding(cart), "could not get in");
			})
			.thenWaitUntil(() -> helper.assertTrue(player.getVehicle() == null, "still sitting"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void whoSitsInALittleCartCanGetItGoing(GameTestHelper helper) {
		floor(helper);
		for (int x = 2; x <= 12; x++) {
			build(helper, x, rail());
		}
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 4.5, 0, 6.0), Items.AIR);
		LittleCart[] cart = new LittleCart[1];
		double[] from = new double[1];
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> {
				cart[0] = cart(helper, 4, 0, LittleCart.Kind.PLAIN);
				from[0] = cart[0].getX();
				helper.assertTrue(player.startRiding(cart[0]), "could not get in");
				player.setYRot(-90.0F);
				player.setLastClientInput(new Input(true, false, false, false, false, false, false));
			})
			.thenWaitUntil(() -> helper.assertTrue(cart[0].getX() > from[0] + 1.0 / PixelGrid.SIZE, "still at " + cart[0].getX() + ", from " + from[0]))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void anActivatorRailSetsOffACartOfTnt(GameTestHelper helper) {
		floor(helper);
		set(helper, BLOCK, 4, 0, 9, Pixel.built(Blocks.REDSTONE_BLOCK.defaultBlockState()));
		build(helper, 4, Blocks.ACTIVATOR_RAIL.defaultBlockState().setValue(PoweredRailBlock.SHAPE, RailShape.EAST_WEST));
		build(helper, 6, Blocks.OAK_PLANKS.defaultBlockState());
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> cart(helper, 4, 0, LittleCart.Kind.TNT))
			.thenIdle(10)
			.thenExecute(() -> helper.assertTrue(all(helper, LittleCart.class).getFirst().fuse() > 0, "not lit"))
			.thenWaitUntil(() -> {
				helper.assertTrue(all(helper, LittleCart.class).isEmpty(), "still there");
				helper.assertTrue(at(helper, 6).isAir(), "planks survived");
				helper.assertTrue(at(helper, 4).is(Blocks.ACTIVATOR_RAIL), "track gone: " + at(helper, 4));
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aCartWithAFurnaceDrivesWhenStoked(GameTestHelper helper) {
		floor(helper);
		for (int x = 3; x <= 13; x++) {
			build(helper, x, rail());
		}
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 2.0, 0, 8.5), Items.AIR);
		Testing.hold(player, Items.COAL, 1);
		double[] start = new double[1];
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> {
				LittleCart cart = cart(helper, 4, 0, LittleCart.Kind.FURNACE);
				start[0] = cart.getX();
				cart.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
				helper.assertTrue(player.getMainHandItem().isEmpty(), "coal not taken");
			})
			.thenWaitUntil(() -> helper.assertTrue(
				all(helper, LittleCart.class).getFirst().getX() > start[0] + 5.0 / 16, "did not drive"
			))
			.thenSucceed();
	}

	// Dispensers

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleDispensersShootSnowballsAndEggs(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, dispenser());
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> shoot(helper, tiny(Items.SNOWBALL, 1)))
			.thenWaitUntil(() -> helper.assertFalse(all(helper, LittleThrown.class).isEmpty(), "no snowball"))
			.thenExecute(() -> helper.assertTrue(all(helper, ItemEntity.class).isEmpty(), "dropped something"))
			.thenSucceed();
	}

	private static void bigDispenser(GameTestHelper helper, ItemStack stack) {
		floor(helper);
		helper.setBlock(BLOCK, dispenser());
		((DispenserBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(BLOCK))).setItem(0, stack);
		helper.setBlock(BLOCK.west(), Blocks.REDSTONE_BLOCK);
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aNormalSnowballFliesNormalSize(GameTestHelper helper) {
		bigDispenser(helper, new ItemStack(Items.SNOWBALL));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertFalse(all(helper, Snowball.class).isEmpty(), "no snowball"))
			.thenExecute(() -> helper.assertTrue(all(helper, LittleThrown.class).isEmpty(), "a tiny one"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aTinySnowballStaysTinyFromABigDispenser(GameTestHelper helper) {
		bigDispenser(helper, tiny(Items.SNOWBALL, 1));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertFalse(all(helper, LittleThrown.class).isEmpty(), "no tiny snowball"))
			.thenExecute(() -> {
				helper.assertTrue(all(helper, Snowball.class).isEmpty(), "grew");
				helper.assertTrue(all(helper, LittleThrown.class).getFirst().getDeltaMovement().x > 0.5, "too weak for a big dispenser");
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aTinyArrowFliesFromABigDispenser(GameTestHelper helper) {
		bigDispenser(helper, tiny(Items.ARROW, 1));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertFalse(all(helper, LittleArrow.class).isEmpty(), "no tiny arrow"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleSplashPotionWorksOnTinyPlayers(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, dispenser());
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 7.5, 0, 8.5), Items.AIR);
		// A splash looks for who is there, so this one has to be in the world.
		helper.getLevel().addNewPlayer(player);
		ItemStack potion = TinyItem.shrink(PotionContents.createItemStack(Items.SPLASH_POTION, Potions.SWIFTNESS));
		helper.assertTrue(potion.has(DataComponents.POTION_CONTENTS), "potion lost what is in it");
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> shoot(helper, potion))
			.thenWaitUntil(() -> helper.assertTrue(player.hasEffect(MobEffects.SPEED), "nothing happened"))
			.thenExecute(() -> helper.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aTinyBottleOfWaterPutsOutWhatIsLittle(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, dispenser());
		build(helper, 7, stone());
		set(helper, BLOCK, 6, 0, 9, Pixel.built(Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.LIT, true)));
		set(helper, BLOCK, 6, 0, 7, Pixel.built(Blocks.CAMPFIRE.defaultBlockState()));
		set(helper, BLOCK, 9, 0, 9, Pixel.built(Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.LIT, true)));
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> shoot(helper, TinyItem.shrink(PotionContents.createItemStack(Items.SPLASH_POTION, Potions.WATER))))
			.thenWaitUntil(() -> {
				helper.assertFalse(at(helper, BLOCK, 6, 0, 9).getValue(CandleBlock.LIT), "candle still lit");
				helper.assertFalse(at(helper, BLOCK, 6, 0, 7).getValue(CampfireBlock.LIT), "campfire still lit");
			})
			.thenExecute(() -> helper.assertTrue(at(helper, BLOCK, 9, 0, 9).getValue(CandleBlock.LIT), "one further away went out too"))
			.thenExecute(() -> {
				build(helper, 3, Blocks.AIR.defaultBlockState());
				helper.assertTrue(LittleFire.kindle(helper.getLevel(), new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(6, 0, 8), 1).first()), "no flame");
			})
			.thenIdle(8)
			.thenExecute(() -> shoot(helper, TinyItem.shrink(PotionContents.createItemStack(Items.SPLASH_POTION, Potions.WATER))))
			.thenIdle(8)
			.thenExecute(() -> helper.assertTrue(at(helper, 6).isAir(), "still burns: " + at(helper, 6)))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleDispenserDressesTinyPlayers(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, dispenser());
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 5.5, 0, 8.5), Items.AIR);
		helper.getLevel().addNewPlayer(player);
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> shoot(helper, tiny(Items.IRON_CHESTPLATE, 1)))
			.thenWaitUntil(() -> helper.assertTrue(inside(helper, 4).isEmpty(), "still inside"))
			.thenExecute(() -> {
				ItemStack worn = player.getItemBySlot(EquipmentSlot.CHEST);
				helper.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
				helper.assertTrue(TinyItem.isTiny(worn) && TinyItem.grow(worn).is(Items.IRON_CHESTPLATE), "not put on, but " + worn);
				helper.assertTrue(all(helper, ItemEntity.class).isEmpty(), "dropped something");
				helper.getLevel().addNewPlayer(player);
				build(helper, 3, Blocks.AIR.defaultBlockState());
			})
			.thenIdle(10)
			// Nobody can wear a carpet, so it comes out as a thing.
			.thenExecute(() -> shoot(helper, tiny(Items.CARPET.pick(DyeColor.RED), 1)))
			.thenWaitUntil(() -> helper.assertTrue(inside(helper, 4).isEmpty(), "carpet still inside"))
			.thenExecute(() -> {
				helper.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
				long lying = all(helper, ItemEntity.class).stream().filter(there -> TinyItem.grow(there.getItem()).is(Items.CARPET.pick(DyeColor.RED))).count();
				long carried = player.getInventory().getNonEquipmentItems().stream().filter(there -> TinyItem.grow(there).is(Items.CARPET.pick(DyeColor.RED))).count();
				helper.assertValueEqual(lying + carried, 1L, "carpets");
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleDispenserGivesNoShieldToAnArmourStandWithoutArms(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, dispenser());
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 5.5, 0, 3.5), Items.AIR);
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.ARMOR_STAND, 1));
		Testing.rightClick(player, Testing.hit(helper, BLOCK.below(), Direction.UP, 5.5, 16, 8.5));
		ArmorStand stand = all(helper, ArmorStand.class).getFirst();
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> shoot(helper, tiny(Items.IRON_CHESTPLATE, 1)))
			.thenWaitUntil(() -> helper.assertTrue(stand.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE), "not dressed"))
			.thenExecute(() -> build(helper, 3, Blocks.AIR.defaultBlockState()))
			.thenIdle(10)
			.thenExecute(() -> shoot(helper, tiny(Items.SHIELD, 1)))
			.thenWaitUntil(() -> helper.assertTrue(inside(helper, 4).isEmpty(), "shield still inside"))
			.thenExecute(() -> {
				helper.assertTrue(stand.getItemBySlot(EquipmentSlot.OFFHAND).isEmpty(), "holds a shield nobody can take back");
				helper.assertValueEqual(all(helper, ItemEntity.class).stream().filter(there -> TinyItem.grow(there.getItem()).is(Items.SHIELD)).count(), 1L, "shields");
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleFireChargeLightsTnt(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, dispenser());
		build(helper, 7, Blocks.TNT.defaultBlockState());
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> shoot(helper, tiny(Items.FIRE_CHARGE, 1)))
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 7).isAir(), "not lit"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleArrowSetsOffALittleTarget(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, dispenser());
		build(helper, 7, Blocks.TARGET.defaultBlockState());
		build(helper, 8, Blocks.REDSTONE_LAMP.defaultBlockState());
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> shoot(helper, tiny(Items.ARROW, 1)))
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 8).getValue(RedstoneLampBlock.LIT), "lamp dark"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleWindChargeFlicksALever(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, dispenser());
		build(helper, 8, stone());
		build(helper, 7, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.WALL).setValue(LeverBlock.FACING, Direction.WEST));
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> shoot(helper, tiny(Items.WIND_CHARGE, 1)))
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 7).getValue(LeverBlock.POWERED), "lever as it was: " + at(helper, 7)))
			.thenExecute(() -> helper.assertTrue(at(helper, 8).is(Blocks.STONE), "broke something"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleDispenserSetsDownCartsAndTnt(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, dispenser());
		build(helper, 5, rail());
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> shoot(helper, tiny(Items.CHEST_MINECART, 1)))
			.thenWaitUntil(() -> {
				helper.assertValueEqual(all(helper, LittleCart.class).size(), 1, "carts");
				helper.assertValueEqual(all(helper, LittleCart.class).getFirst().kind(), LittleCart.Kind.CHEST, "kind");
			})
			.thenExecute(() -> {
				all(helper, LittleCart.class).getFirst().discard();
				build(helper, 5, Blocks.AIR.defaultBlockState());
				build(helper, 3, Blocks.AIR.defaultBlockState());
			})
			.thenIdle(10)
			.thenExecute(() -> shoot(helper, tiny(Items.TNT, 1)))
			.thenIdle(10)
			.thenExecute(() -> helper.assertTrue(inside(helper, 4).isEmpty(), "TNT still inside"))
			// It goes off after four seconds, and takes the dispenser with it.
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 4).isAir(), "no bang"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleDispenserLightsTntAndFeedsPlants(GameTestHelper helper) {
		floor(helper);
		set(helper, BLOCK.below(), 5, 15, 8, Pixel.built(Blocks.FARMLAND.defaultBlockState()));
		build(helper, 4, dispenser());
		build(helper, 5, Blocks.WHEAT.defaultBlockState());
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> shoot(helper, tiny(Items.BONE_MEAL, 1)))
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 5).getValue(CropBlock.AGE) > 0, "did not grow"))
			.thenExecute(() -> {
				build(helper, 5, Blocks.TNT.defaultBlockState());
				build(helper, 3, Blocks.AIR.defaultBlockState());
			})
			.thenIdle(10)
			.thenExecute(() -> shoot(helper, tiny(Items.FLINT_AND_STEEL, 1)))
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 5).isAir(), "TNT not lit"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void tinyPlayersThrowTinySnowballs(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 4.5, 0, 8.5), Items.AIR);
		Testing.hold(player, Items.SNOWBALL, 2);
		player.gameMode.useItem(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
		helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "snowballs left");
		helper.assertValueEqual(all(helper, LittleThrown.class).size(), 1, "in the air");
		helper.succeed();
	}

	// Other worlds

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleRedstoneWorksInAnotherWorld(GameTestHelper helper) {
		ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
		BlockPos block = new BlockPos(8, 200, 8);
		nether.setChunkForced(0, 0, true);
		BlockPos origin = new BlockPos(block.getX() * 16, block.getY() * 16, block.getZ() * 16);
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> {
				nether.setBlockAndUpdate(block.below(), stone());
				nether.setBlockAndUpdate(block, Blocks.AIR.defaultBlockState());
				PixelLevel pixels = new PixelLevel(nether);
				pixels.set(origin.offset(4, 0, 8), Pixel.built(Blocks.REDSTONE_BLOCK.defaultBlockState()));
				pixels.set(origin.offset(5, 0, 8), Pixel.built(Blocks.REDSTONE_LAMP.defaultBlockState()));
				helper.assertTrue(pixels.write(), "could not build");
			})
			.thenWaitUntil(() -> helper.assertTrue(
				new PixelLevel(nether).pixel(origin.offset(5, 0, 8)).state().getValue(RedstoneLampBlock.LIT), "lamp dark"
			))
			.thenExecute(() -> {
				nether.setBlockAndUpdate(block, Blocks.AIR.defaultBlockState());
				nether.setChunkForced(0, 0, false);
			})
			.thenSucceed();
	}
}
