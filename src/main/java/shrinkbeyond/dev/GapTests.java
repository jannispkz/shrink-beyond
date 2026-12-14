package shrinkbeyond.dev;

import net.minecraft.world.item.DyeColor;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.TripWireBlock;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;

/** Smaller things tiny play was still missing next to normal play. */
@GameTestNamespace(ShrinkBeyond.ID)
public class GapTests {
	private static final String EMPTY = Testing.EMPTY;
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);
	private static final int TIMEOUT = 1200;

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 5; x++) {
			helper.setBlock(new BlockPos(x, 1, 2), Blocks.STONE);
		}
	}

	/** Sets pixels, given as spots counted from the corner of the block above the floor. */
	private static void build(GameTestHelper helper, Object... at) {
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		BlockPos origin = helper.absolutePos(BLOCK);
		BlockPos first = new BlockPos(origin.getX() * 16, origin.getY() * 16, origin.getZ() * 16);
		for (int i = 0; i < at.length; i += 2) {
			pixels.set(first.offset((BlockPos) at[i]), Pixel.built((BlockState) at[i + 1]));
		}
		pixels.updateNeighbours();
		helper.assertTrue(pixels.write(), "could not build");
	}

	private static BlockState at(GameTestHelper helper, int x, int y, int z) {
		return Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK)).get(x, y, z);
	}

	private static ServerPlayer builder(GameTestHelper helper) {
		return Testing.tiny(helper, Testing.pixel(BLOCK, 7.0, 0, 5.5), Items.AIR);
	}

	/** Clicks the side of the pixel at this spot of the block above the floor. */
	private static void onSide(GameTestHelper helper, ServerPlayer player, Direction side, int x, int y, int z) {
		Testing.rightClick(player, Testing.hit(
			helper, BLOCK, side, x + 0.5 + side.getStepX() * 0.5, y + 0.5 + side.getStepY() * 0.5, z + 0.5 + side.getStepZ() * 0.5
		));
	}

	private static void dig(GameTestHelper helper, ServerPlayer player, int x, int y, int z) {
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(x, y, z), 1));
	}

	/** Takes the bottom corner out of a whole block. */
	private static void nick(GameTestHelper helper, BlockState material) {
		helper.setBlock(BLOCK, material);
		BlockPos pos = helper.absolutePos(BLOCK);
		PixelGrid.Editor editor = Pixels.read(helper.getLevel(), pos).edit();
		editor.set(0, Pixel.AIR);
		Pixels.write(helper.getLevel(), pos, editor.build());
		helper.assertTrue(helper.getBlockState(BLOCK).getBlock() instanceof PixelBlock, "digging should have made pixels");
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void shearsCutLittleStringQuietly(GameTestHelper helper) {
		floor(helper);
		// Two lines of string, each between two hooks with a lamp behind one of them.
		Object[] lines = new Object[10 * 2];
		int i = 0;
		for (int z : new int[] {8, 11}) {
			lines[i++] = new BlockPos(4, 0, z);
			lines[i++] = Blocks.REDSTONE_LAMP.defaultBlockState();
			lines[i++] = new BlockPos(5, 0, z);
			lines[i++] = Blocks.TRIPWIRE_HOOK.defaultBlockState().setValue(TripWireHookBlock.FACING, Direction.EAST);
			for (int x = 6; x <= 7; x++) {
				lines[i++] = new BlockPos(x, 0, z);
				lines[i++] = Blocks.TRIPWIRE.defaultBlockState().setValue(TripWireBlock.EAST, true).setValue(TripWireBlock.WEST, true);
			}
			lines[i++] = new BlockPos(8, 0, z);
			lines[i++] = Blocks.TRIPWIRE_HOOK.defaultBlockState().setValue(TripWireHookBlock.FACING, Direction.WEST);
		}
		build(helper, lines);
		ServerPlayer player = builder(helper);
		helper.startSequence()
			.thenWaitUntil(() -> {
				helper.assertTrue(at(helper, 6, 0, 8).getValue(TripWireBlock.ATTACHED), "first string not attached");
				helper.assertTrue(at(helper, 6, 0, 11).getValue(TripWireBlock.ATTACHED), "second string not attached");
			})
			.thenExecute(() -> {
				Testing.hold(player, Items.SHEARS, 1);
				dig(helper, player, 6, 0, 8);
				helper.assertTrue(at(helper, 6, 0, 8).isAir(), "not cut");
			})
			.thenExecuteFor(20, () -> helper.assertFalse(at(helper, 4, 0, 8).getValue(RedstoneLampBlock.LIT), "cutting set it off"))
			.thenExecute(() -> {
				player.getInventory().clearContent();
				dig(helper, player, 6, 0, 11);
			})
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 4, 0, 11).getValue(RedstoneLampBlock.LIT), "breaking by hand should set it off"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY)
	public static void clickingLittleScaffoldingBuildsItOn(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = builder(helper);
		player.setYRot(-90.0F);
		player.setYHeadRot(-90.0F);
		Testing.hold(player, Items.SCAFFOLDING, 6);
		Testing.rightClick(player, Testing.hit(helper, BLOCK.below(), Direction.UP, 8.5, 16, 8.5));
		// The side of the foot builds the tower up, from however low.
		onSide(helper, player, Direction.WEST, 8, 0, 8);
		onSide(helper, player, Direction.WEST, 8, 0, 8);
		// The top builds out the way you face.
		onSide(helper, player, Direction.UP, 8, 2, 8);
		onSide(helper, player, Direction.UP, 8, 2, 8);
		for (int[] spot : new int[][] {{8, 0}, {8, 1}, {8, 2}, {9, 2}, {10, 2}}) {
			BlockState state = at(helper, spot[0], spot[1], 8);
			helper.assertTrue(state.is(Blocks.SCAFFOLDING), "no scaffolding at " + spot[0] + " " + spot[1] + ", but " + state);
		}
		helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "left in hand");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void redstoneSetsOffDugTnt(GameTestHelper helper) {
		floor(helper);
		nick(helper, Blocks.TNT.defaultBlockState());
		helper.setBlock(BLOCK.east(), Blocks.REDSTONE_BLOCK);
		var lit = helper.getLevel().getEntitiesOfClass(PrimedTnt.class, new AABB(helper.absolutePos(BLOCK)).inflate(1.0));
		// Before it blows up the test.
		lit.forEach(PrimedTnt::discard);
		helper.setBlock(BLOCK.east(), Blocks.AIR);
		helper.assertValueEqual(lit.size(), 1, "lit TNT");
		helper.assertTrue(helper.getBlockState(BLOCK).isAir(), "the TNT is still there");
		helper.succeed();
	}

	/** It goes off like whole TNT, so there is nothing left to pick up. */
	@GameTest(structure = EMPTY)
	public static void anExplosionSetsOffDugTnt(GameTestHelper helper) {
		floor(helper);
		nick(helper, Blocks.TNT.defaultBlockState());
		ServerLevel level = helper.getLevel();
		BlockPos pos = helper.absolutePos(BLOCK);
		List<ItemStack> dropped = new ArrayList<>();
		Explosion explosion = new ServerExplosion(
			level, null, null, null, new Vec3(pos.getX() + 2.5, pos.getY() + 0.5, pos.getZ() + 0.5), 4.0F, false, Explosion.BlockInteraction.DESTROY
		);
		level.getBlockState(pos).onExplosionHit(level, pos, explosion, (stack, at) -> dropped.add(stack));
		var lit = level.getEntitiesOfClass(PrimedTnt.class, new AABB(pos).inflate(1.0));
		// Before it blows up the test.
		lit.forEach(PrimedTnt::discard);
		helper.assertValueEqual(lit.size(), 1, "lit TNT");
		helper.assertTrue(dropped.isEmpty(), "it left " + dropped);
		helper.assertTrue(helper.getBlockState(BLOCK).isAir(), "the TNT is still there");
		helper.succeed();
	}

	/** However it is set off, what was built in its holes falls out. */
	@GameTest(structure = EMPTY)
	public static void dugTntGoingOffLeavesTheLittleBlocks(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		BlockPos pos = helper.absolutePos(BLOCK);
		for (int way = 0; way < 4; way++) {
			nick(helper, Blocks.TNT.defaultBlockState());
			Block inside = way == 3 ? Blocks.OAK_PLANKS : Blocks.GOLD_BLOCK;
			build(helper, new BlockPos(0, 0, 0), inside.defaultBlockState());
			if (way == 0) {
				Explosion explosion = new ServerExplosion(
					level, null, null, null, new Vec3(pos.getX() + 2.5, pos.getY() + 0.5, pos.getZ() + 0.5), 4.0F, false, Explosion.BlockInteraction.DESTROY
				);
				level.getBlockState(pos).onExplosionHit(level, pos, explosion, (stack, at) -> { });
			} else if (way == 1) {
				helper.setBlock(BLOCK.east(), Blocks.REDSTONE_BLOCK);
				helper.setBlock(BLOCK.east(), Blocks.AIR);
			} else if (way == 3) {
				// As fire does when it has eaten its way to a block.
				level.getBlockState(pos).onCaughtFire(level, pos, Direction.UP, null);
				level.removeBlock(pos, false);
			} else {
				ServerPlayer player = Testing.survivor(helper, Testing.pixel(BLOCK, 8, 0, -16), Items.FLINT_AND_STEEL);
				Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 8, 16, 8));
			}
			var lit = level.getEntitiesOfClass(PrimedTnt.class, new AABB(pos).inflate(1.0));
			lit.forEach(PrimedTnt::discard);
			helper.assertValueEqual(lit.size(), 1, "lit TNT, way " + way);
			var lying = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1.0));
			lying.forEach(ItemEntity::discard);
			helper.assertTrue(lying.size() == 1 && TinyItem.grow(lying.getFirst().getItem()).is(inside.asItem()),
				"way " + way + " left " + lying.stream().map(ItemEntity::getItem).toList());
		}
		helper.succeed();
	}

	/** The dispenser tells a block that burns that it caught fire, and leaves it there. */
	@GameTest(structure = EMPTY)
	public static void aDispenserWithFlintAndSteelCopiesNothing(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		BlockPos pos = helper.absolutePos(BLOCK);
		helper.setBlock(BLOCK.west(), Blocks.DISPENSER.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST));
		helper.getBlockEntity(BLOCK.west(), DispenserBlockEntity.class).setItem(0, new ItemStack(Items.FLINT_AND_STEEL));
		for (Block block : new Block[] {Blocks.WOOL.pick(DyeColor.WHITE), Blocks.TNT}) {
			nick(helper, block.defaultBlockState());
			build(helper, new BlockPos(0, 0, 0), Blocks.GOLD_BLOCK.defaultBlockState());
			for (int pulse = 0; pulse < 3; pulse++) {
				helper.getBlockState(BLOCK.west()).tick(level, helper.absolutePos(BLOCK.west()), level.getRandom());
			}
			var lit = level.getEntitiesOfClass(PrimedTnt.class, new AABB(pos).inflate(1.0));
			lit.forEach(PrimedTnt::discard);
			var lying = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1.0));
			lying.forEach(ItemEntity::discard);
			boolean tnt = block == Blocks.TNT;
			helper.assertValueEqual(lit.size(), tnt ? 1 : 0, "lit TNT from " + block);
			helper.assertTrue(helper.getBlockState(BLOCK).getBlock() instanceof PixelBlock != tnt, "left of " + block + ": " + helper.getBlockState(BLOCK));
			helper.assertValueEqual(lying.stream().mapToInt(item -> item.getItem().getCount()).sum(), tnt ? 1 : 0, "things lying by " + block);
			helper.setBlock(BLOCK, Blocks.AIR);
			level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1.0)).forEach(ItemEntity::discard);
		}
		helper.succeed();
	}

	/** Filling the holes with something else does not make it TNT again. */
	@GameTest(structure = EMPTY)
	public static void halfOfTheTntHasToBeTntToGoOff(GameTestHelper helper) {
		floor(helper);
		BlockPos pos = helper.absolutePos(BLOCK);
		for (int layers : new int[] {9, 7}) {
			helper.setBlock(BLOCK, Blocks.TNT);
			PixelGrid.Editor editor = Pixels.read(helper.getLevel(), pos).edit();
			for (int i = PixelGrid.index(0, layers, 0); i < PixelGrid.VOLUME; i++) {
				editor.set(i, Pixel.built(Blocks.DIRT.defaultBlockState()));
			}
			Pixels.write(helper.getLevel(), pos, editor.build());
			helper.setBlock(BLOCK.east(), Blocks.REDSTONE_BLOCK);
			var lit = helper.getLevel().getEntitiesOfClass(PrimedTnt.class, new AABB(pos).inflate(1.0));
			lit.forEach(PrimedTnt::discard);
			helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2.0)).forEach(ItemEntity::discard);
			helper.setBlock(BLOCK.east(), Blocks.AIR);
			helper.assertValueEqual(lit.size(), layers > 8 ? 1 : 0, "lit TNT with " + layers + " layers of it left");
		}
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void dugConcretePowderSetsInWater(GameTestHelper helper) {
		floor(helper);
		nick(helper, Blocks.CONCRETE_POWDER.pick(DyeColor.WHITE).defaultBlockState());
		helper.setBlock(BLOCK.east(), Blocks.WATER);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(
				Pixels.material(helper.getLevel(), helper.absolutePos(BLOCK)).is(Blocks.CONCRETE.pick(DyeColor.WHITE)), "still powder"
			))
			.thenExecute(() -> helper.setBlock(BLOCK.east(), Blocks.AIR))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleLavaDoesNotSetDugConcretePowder(GameTestHelper helper) {
		floor(helper);
		nick(helper, Blocks.CONCRETE_POWDER.pick(DyeColor.WHITE).defaultBlockState());
		helper.startSequence()
			.thenExecute(() -> build(helper, BlockPos.ZERO, Blocks.LAVA.defaultBlockState()))
			.thenIdle(20)
			.thenExecute(() -> {
				helper.assertTrue(Pixels.material(helper.getLevel(), helper.absolutePos(BLOCK)).is(Blocks.CONCRETE_POWDER.pick(DyeColor.WHITE)), "set in lava");
				build(helper, BlockPos.ZERO, Blocks.WATER.defaultBlockState());
			})
			.thenWaitUntil(() -> helper.assertTrue(
				Pixels.material(helper.getLevel(), helper.absolutePos(BLOCK)).is(Blocks.CONCRETE.pick(DyeColor.WHITE)), "still powder in water"
			))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY)
	public static void littleConcretePowderPutIntoWaterSets(GameTestHelper helper) {
		floor(helper);
		build(helper, new BlockPos(8, 0, 8), Blocks.WATER.defaultBlockState());
		ServerPlayer player = builder(helper);
		Testing.hold(player, Items.CONCRETE_POWDER.pick(DyeColor.WHITE), 2);
		for (double x : new double[] {8.5, 10.5}) {
			Testing.rightClick(player, Testing.hit(helper, BLOCK.below(), Direction.UP, x, 16, 8.5));
		}
		helper.assertTrue(at(helper, 8, 0, 8).is(Blocks.CONCRETE.pick(DyeColor.WHITE)), "the one in the water is " + at(helper, 8, 0, 8));
		helper.assertTrue(at(helper, 10, 0, 8).is(Blocks.CONCRETE_POWDER.pick(DyeColor.WHITE)), "the one in the air is " + at(helper, 10, 0, 8));
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleCoralDiesWithoutWater(GameTestHelper helper) {
		floor(helper);
		build(helper, new BlockPos(8, 0, 8), Blocks.TUBE_CORAL.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, false));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 8, 0, 8).is(Blocks.DEAD_TUBE_CORAL), "still alive: " + at(helper, 8, 0, 8)))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY)
	public static void littleStairsPutIntoWaterAreWet(GameTestHelper helper) {
		floor(helper);
		build(helper, new BlockPos(8, 0, 8), Blocks.WATER.defaultBlockState());
		ServerPlayer player = builder(helper);
		Testing.hold(player, Items.OAK_STAIRS, 2);
		for (double x : new double[] {8.5, 10.5}) {
			Testing.rightClick(player, Testing.hit(helper, BLOCK.below(), Direction.UP, x, 16, 8.5));
		}
		helper.assertTrue(at(helper, 8, 0, 8).getValue(BlockStateProperties.WATERLOGGED), "the one in the water is dry");
		helper.assertFalse(at(helper, 10, 0, 8).getValue(BlockStateProperties.WATERLOGGED), "the one in the air is wet");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void undoingADugPistonHeadBringsBackThePiston(GameTestHelper helper) {
		floor(helper);
		BlockState west = Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.WEST);
		build(helper,
			new BlockPos(8, 0, 8), west, new BlockPos(9, 0, 8), Blocks.REDSTONE_BLOCK.defaultBlockState(),
			new BlockPos(2, 0, 2), Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR));
		ServerPlayer player = builder(helper);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 7, 0, 8).is(Blocks.PISTON_HEAD), "not out"))
			.thenIdle(5)
			.thenExecute(() -> {
				dig(helper, player, 7, 0, 8);
				helper.assertTrue(at(helper, 8, 0, 8).isAir(), "the piston stayed");
			})
			.thenIdle(5)
			.thenExecute(() -> PixelActions.undo(player))
			.thenIdle(5)
			.thenExecute(() -> {
				helper.assertTrue(at(helper, 7, 0, 8).is(Blocks.PISTON_HEAD), "no head: " + at(helper, 7, 0, 8));
				helper.assertTrue(at(helper, 8, 0, 8).is(Blocks.PISTON), "no piston: " + at(helper, 8, 0, 8));
				helper.assertValueEqual(Testing.tinyCount(player, Items.PISTON), 0, "tiny pistons after undoing");
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY)
	public static void tinyBlowsBarelyHurtBigCreatures(GameTestHelper helper) {
		floor(helper);
		Cow cow = helper.spawnWithNoFreeWill(EntityTypes.COW, BLOCK);
		ServerPlayer tiny = builder(helper);
		cow.hurt(helper.getLevel().damageSources().playerAttack(tiny), 8.0F);
		float after = cow.getHealth();
		helper.assertTrue(after < cow.getMaxHealth() && after > cow.getMaxHealth() - 1.0F, "a tiny blow took " + (cow.getMaxHealth() - after));
		helper.assertTrue(cow.getDeltaMovement().horizontalDistance() < 0.1, "knocked about: " + cow.getDeltaMovement());

		Cow other = helper.spawnWithNoFreeWill(EntityTypes.COW, BLOCK.east());
		other.hurt(helper.getLevel().damageSources().playerAttack(Testing.survivor(helper, Testing.pixel(BLOCK, 0, 0, 0), Items.AIR)), 8.0F);
		helper.assertValueEqual(other.getHealth(), other.getMaxHealth() - 8.0F, "a normal blow");
		cow.discard();
		other.discard();
		helper.succeed();
	}
}
