package shrinkbeyond.dev;

import static shrinkbeyond.dev.Testing.EMPTY;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.gametest.GameTestHolder;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.TinyItem;

/** Places where two kinds of little things meet, such as a big dispenser and little lava. */
@GameTestHolder(ShrinkBeyond.ID)
public class SeamTests {
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);
	private static final BlockPos WEST = BLOCK.west();
	private static final int TIMEOUT = 1200;

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 5; x++) {
			for (int z = 0; z < 5; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	private static void build(GameTestHelper helper, int x, int y, int z, BlockState state) {
		BlockPos origin = helper.absolutePos(BLOCK);
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		pixels.set(new BlockPos(origin.getX() * 16 + x, origin.getY() * 16 + y, origin.getZ() * 16 + z), Pixel.built(state));
		pixels.updateNeighbours();
		helper.assertTrue(pixels.write(), "could not build");
	}

	private static BlockState at(GameTestHelper helper, int x, int y, int z) {
		return Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK)).pixel(PixelGrid.index(x, y, z)).state();
	}

	private static DispenserBlockEntity dispenser(GameTestHelper helper, Item item) {
		helper.setBlock(WEST, Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.EAST));
		DispenserBlockEntity entity = (DispenserBlockEntity) helper.getBlockEntity(WEST);
		entity.setItem(0, TinyItem.shrink(new ItemStack(item)));
		return entity;
	}

	private static void power(GameTestHelper helper) {
		helper.setBlock(WEST.above(), Blocks.REDSTONE_BLOCK);
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void bigDispenserPoursAndScoopsADropOfLava(GameTestHelper helper) {
		floor(helper);
		DispenserBlockEntity dispenser = dispenser(helper, Items.LAVA_BUCKET);
		power(helper);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(TinyItem.grow(dispenser.getItem(0)).is(Items.BUCKET), "bucket still full"))
			.thenExecute(() -> {
				helper.assertTrue(helper.getBlockState(BLOCK).is(Pixels.BLOCK.get()), "poured a big block of " + helper.getBlockState(BLOCK));
				helper.assertTrue(at(helper, 0, 7, 7).is(Blocks.LAVA), "no drop in front");
				helper.setBlock(WEST.above(), Blocks.AIR);
			})
			.thenIdle(10)
			.thenExecute(() -> power(helper))
			.thenWaitUntil(() -> helper.assertTrue(TinyItem.grow(dispenser.getItem(0)).is(Items.LAVA_BUCKET), "bucket still empty"))
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void bigDispenserLightsALittleCandle(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, 0, 8, Blocks.CANDLE.defaultBlockState());
		dispenser(helper, Items.FLINT_AND_STEEL);
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> power(helper))
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 4, 0, 8).getValue(CandleBlock.LIT), "still dark"))
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void bigDispenserWithTinyFlintMakesALittleFlame(GameTestHelper helper) {
		floor(helper);
		dispenser(helper, Items.FLINT_AND_STEEL);
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> power(helper))
			// By the mouth, down on the floor.
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 0, 0, 7).getBlock() instanceof FireBlock, "no flame"))
			.thenExecute(() -> helper.assertTrue(helper.getBlockState(BLOCK).is(Pixels.BLOCK.get()), "made a big fire"))
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleDispenserLightsALittleCandle(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, 0, 8, Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.EAST));
		build(helper, 5, 0, 8, Blocks.CANDLE.defaultBlockState());
		helper.startSequence()
			.thenExecute(() -> ((PixelBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(BLOCK)))
				.container(PixelGrid.index(4, 0, 8)).addItem(TinyItem.shrink(new ItemStack(Items.FLINT_AND_STEEL))))
			.thenIdle(10)
			.thenExecute(() -> build(helper, 4, 1, 8, Blocks.REDSTONE_BLOCK.defaultBlockState()))
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 5, 0, 8).getValue(CandleBlock.LIT), "still dark"))
			.thenSucceed();
	}
}
