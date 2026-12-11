package shrinkbeyond.dev;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.pixel.FallingPixels;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.PixelActions;

/** Little blocks that fall, grow and feel the weather. */
@GameTestHolder(ShrinkBeyond.ID)
public class NatureTests {
	private static final String EMPTY = Testing.EMPTY;
	/** The air above the floor. Pixels of the floor are at height -1 from here. */
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);
	private static final BlockPos FLOOR = BLOCK.below();
	private static final int TIMEOUT = 300;

	private static void floor(GameTestHelper helper, Block block) {
		for (int x = 0; x < 5; x++) {
			for (int z = 1; z < 4; z++) {
				helper.setBlock(new BlockPos(x, 1, z), block);
			}
		}
	}

	/** Sets pixels, given as spots counted from the corner of the block above the floor. */
	private static void build(GameTestHelper helper, Object... at) {
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		BlockPos first = first(helper, BLOCK);
		for (int i = 0; i < at.length; i += 2) {
			pixels.set(first.offset((BlockPos) at[i]), at[i + 1] instanceof Pixel pixel ? pixel : Pixel.built((BlockState) at[i + 1]));
		}
		pixels.updateNeighbours();
		helper.assertTrue(pixels.write(), "could not build");
	}

	private static BlockPos first(GameTestHelper helper, BlockPos block) {
		BlockPos origin = helper.absolutePos(block);
		return new BlockPos(origin.getX() * 16, origin.getY() * 16, origin.getZ() * 16);
	}

	private static BlockPos p(int x, int y) {
		return new BlockPos(x, y, 8);
	}

	private static BlockState at(GameTestHelper helper, BlockPos block, int x, int y) {
		return Pixels.read(helper.getLevel(), helper.absolutePos(block)).get(x, y, 8);
	}

	private static void expect(GameTestHelper helper, int x, int y, Block block) {
		BlockState state = at(helper, BLOCK, x, y);
		helper.assertTrue(state.is(block), "no " + block.getDescriptionId() + " at " + x + " " + y + ", but " + state);
	}

	private static BlockState state(Block block) {
		return block.defaultBlockState();
	}

	private static ServerPlayer builder(GameTestHelper helper, double x) {
		return Testing.tiny(helper, Testing.pixel(BLOCK, x, 0, 5.5), Items.AIR);
	}

	private static void dig(GameTestHelper helper, ServerPlayer player, BlockPos block, int x, int y) {
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(block), PixelGrid.index(x, y, 8), 1));
	}

	/** Clicks the side of the pixel at this spot of the block above the floor. */
	private static void onSide(GameTestHelper helper, ServerPlayer player, Direction side, int x, int y) {
		Testing.rightClick(player, Testing.hit(
			helper, BLOCK, side, x + 0.5 + side.getStepX() * 0.5, y + 0.5 + side.getStepY() * 0.5, 8.5 + side.getStepZ() * 0.5
		));
	}

	private static void expectLying(GameTestHelper helper, ServerPlayer player, Item item, int count) {
		helper.assertValueEqual(Testing.tinyCount(player, item), count, "tiny " + item);
	}

	// Falling

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void sandPutDownByHandFallsAndPilesUp(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		for (int y = 0; y < 9; y++) {
			build(helper, p(5, y), state(Blocks.STONE));
		}
		ServerPlayer player = builder(helper, 4.5);
		Testing.hold(player, Items.SAND, 3);
		onSide(helper, player, Direction.WEST, 5, 7);
		expect(helper, 4, 7, Blocks.SAND);
		helper.startSequence()
			.thenWaitUntil(() -> expect(helper, 4, 0, Blocks.SAND))
			.thenExecute(() -> onSide(helper, player, Direction.WEST, 5, 7))
			.thenWaitUntil(() -> {
				expect(helper, 4, 1, Blocks.SAND);
				expect(helper, 4, 0, Blocks.SAND);
				expect(helper, 4, 7, Blocks.AIR);
			})
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void diggingUnderAPileBringsItDown(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		build(helper, p(4, 0), state(Blocks.STONE), p(4, 1), state(Blocks.GRAVEL), p(4, 2), state(Blocks.SAND), p(4, 3), state(Blocks.ANVIL),
			p(4, 4), state(Blocks.TORCH));
		ServerPlayer player = builder(helper, 4.5);
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> {
				expect(helper, 4, 3, Blocks.ANVIL);
				dig(helper, player, BLOCK, 4, 0);
			})
			.thenWaitUntil(() -> {
				expect(helper, 4, 0, Blocks.GRAVEL);
				expect(helper, 4, 1, Blocks.SAND);
				helper.assertTrue(at(helper, BLOCK, 4, 2).is(BlockTags.ANVIL), "no anvil, but " + at(helper, BLOCK, 4, 2));
				// The torch on top loses its hold.
				expectLying(helper, player, Items.TORCH, 1);
			})
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleSandGoesOnIntoTheBlockBelow(GameTestHelper helper) {
		for (int x = 0; x < 5; x++) {
			helper.setBlock(new BlockPos(x, 0, 2), Blocks.STONE);
		}
		build(helper, p(4, 3), state(Blocks.RED_SAND), p(4, 4), state(Blocks.RED_SAND));
		helper.succeedWhen(() -> {
			helper.assertTrue(at(helper, FLOOR, 4, 0).is(Blocks.RED_SAND), "not at the bottom");
			helper.assertTrue(at(helper, FLOOR, 4, 1).is(Blocks.RED_SAND), "not stacked");
			helper.assertTrue(helper.getBlockState(BLOCK).isAir(), "left behind");
		});
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void halfABlockOfLittleSandStillFallsPixelByPixel(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		BlockPos first = first(helper, BLOCK);
		BlockPos.betweenClosed(first.offset(0, 6, 0), first.offset(15, 14, 15)).forEach(spot -> pixels.set(spot, Pixel.built(state(Blocks.SAND))));
		helper.assertTrue(pixels.write(), "could not build");
		helper.succeedWhen(() -> {
			helper.assertTrue(helper.getLevel().getEntitiesOfClass(FallingPixels.class, new AABB(helper.absolutePos(BLOCK)).inflate(2.0)).isEmpty(), "fell whole");
			PixelGrid grid = Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK));
			helper.assertValueEqual(grid.count(), 9 * 256, "sand");
			helper.assertTrue(grid.isFilled(0, 0, 0) && grid.isFilled(15, 8, 15) && !grid.isFilled(8, 9, 8), "not down");
		});
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleSandBreaksOnTorchesAndSlabs(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		build(helper, p(4, 0), state(Blocks.TORCH), p(7, 0), state(Blocks.OAK_SLAB));
		build(helper, p(4, 5), state(Blocks.SAND), p(7, 5), state(Blocks.GRAVEL));
		ServerPlayer player = builder(helper, 5.5);
		helper.succeedWhen(() -> {
			expect(helper, 4, 0, Blocks.TORCH);
			expect(helper, 7, 0, Blocks.OAK_SLAB);
			expect(helper, 7, 1, Blocks.AIR);
			expectLying(helper, player, Items.SAND, 1);
			expectLying(helper, player, Items.GRAVEL, 1);
		});
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleSandSinksAndConcretePowderSets(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		build(helper, p(4, 0), state(Blocks.WATER), p(4, 1), state(Blocks.WATER), p(9, 0), state(Blocks.WATER), p(9, 1), state(Blocks.WATER));
		build(helper, p(4, 6), state(Blocks.SAND), p(9, 6), state(Blocks.WHITE_CONCRETE_POWDER));
		helper.succeedWhen(() -> {
			expect(helper, 4, 0, Blocks.SAND);
			expect(helper, 4, 1, Blocks.WATER);
			expect(helper, 9, 1, Blocks.WHITE_CONCRETE);
			expect(helper, 9, 0, Blocks.WATER);
			expect(helper, 9, 6, Blocks.AIR);
		});
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void aLittleAnvilHurtsSomeoneTinyUnderIt(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 4.5, 0, 8.5), Items.AIR);
		helper.getLevel().addNewPlayer(player);
		// New players cannot be hurt for a while.
		for (int tick = 0; tick < 70; tick++) {
			player.tick();
		}
		build(helper, p(4, 6), state(Blocks.ANVIL));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(at(helper, BLOCK, 4, 0).is(BlockTags.ANVIL), "not down"))
			.thenWaitUntil(() -> helper.assertTrue(player.getHealth() < player.getMaxHealth(), "not hurt"))
			.thenExecute(() -> {
				helper.assertValueEqual(player.getHealth(), player.getMaxHealth() - 10.0F, "health");
				helper.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
			})
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void aLittleStalactiteFallsWhenItsCeilingGoes(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		build(helper, p(4, 9), state(Blocks.STONE));
		ServerPlayer player = builder(helper, 4.5);
		Testing.hold(player, Items.POINTED_DRIPSTONE, 3);
		onSide(helper, player, Direction.DOWN, 4, 9);
		onSide(helper, player, Direction.DOWN, 4, 8);
		onSide(helper, player, Direction.DOWN, 4, 7);
		for (int y = 6; y < 9; y++) {
			expect(helper, 4, y, Blocks.POINTED_DRIPSTONE);
			helper.assertValueEqual(at(helper, BLOCK, 4, y).getValue(PointedDripstoneBlock.TIP_DIRECTION), Direction.DOWN, "tip");
		}
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> {
				expect(helper, 4, 6, Blocks.POINTED_DRIPSTONE);
				// Tiny arms are short.
				Testing.move(helper, player, Testing.pixel(BLOCK, 4.5, 8, 6.5));
				dig(helper, player, BLOCK, 4, 9);
				expect(helper, 4, 9, Blocks.AIR);
				Testing.move(helper, player, Testing.pixel(BLOCK, 4.5, 0, 6.5));
			})
			.thenWaitUntil(() -> {
				helper.assertTrue(helper.getBlockState(BLOCK).isAir(), "something still there");
				expectLying(helper, player, Items.POINTED_DRIPSTONE, 3);
			})
			.thenSucceed();
	}
}
