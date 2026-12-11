package shrinkbeyond.dev;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.CaveVinesBlock;
import net.minecraft.world.level.block.KelpBlock;
import net.minecraft.world.level.block.PinkPetalsBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.circuit.Hidden;
import shrinkbeyond.pixel.FallingPixels;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlock;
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

	// Growing

	/** What the game does now and then to a pixel, done right away. Returns what is there. */
	private static BlockState randomTick(GameTestHelper helper, int x, int y) {
		ServerLevel hidden = helper.getLevel().getServer().getLevel(Hidden.WORLD);
		BlockPos at = Hidden.of(helper.getLevel().dimension(), helper.absolutePos(BLOCK), PixelGrid.index(x, y, 8));
		hidden.getBlockState(at).randomTick(hidden, at, hidden.random);
		return hidden.getBlockState(at);
	}

	private static int count(GameTestHelper helper, Block block) {
		PixelGrid grid = Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK));
		return grid.counts().reference2IntEntrySet().stream().filter(entry -> entry.getKey().is(block)).mapToInt(entry -> entry.getIntValue()).sum();
	}

	/** Clicks the floor under this pixel, which puts something on it. */
	private static void onFloor(GameTestHelper helper, ServerPlayer player, int x) {
		Testing.rightClick(player, Testing.hit(helper, FLOOR, Direction.UP, x + 0.5, 16, 8.5));
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void aLittleMushroomGrowsHugeWithBoneMeal(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		build(helper, p(8, 0), state(Blocks.MYCELIUM));
		ServerPlayer player = builder(helper, 8.5);
		// Putting a mushroom down takes sneaking, or it is eaten.
		player.setShiftKeyDown(true);
		Testing.hold(player, Items.BROWN_MUSHROOM, 1);
		onSide(helper, player, Direction.UP, 8, 0);
		expect(helper, 8, 1, Blocks.BROWN_MUSHROOM);
		player.setShiftKeyDown(false);
		Testing.hold(player, Items.BONE_MEAL, 64);
		helper.startSequence()
			.thenIdle(5)
			.thenWaitUntil(() -> {
				if (count(helper, Blocks.MUSHROOM_STEM) == 0) {
					onSide(helper, player, Direction.UP, 8, 0);
					onSide(helper, player, Direction.UP, 8, 1);
				}
				helper.assertTrue(count(helper, Blocks.MUSHROOM_STEM) > 0 && count(helper, Blocks.BROWN_MUSHROOM_BLOCK) > 0, "not huge");
			})
			.thenExecute(() -> helper.assertTrue(player.getMainHandItem().getCount() < 64, "no bone meal used"))
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleMushroomsSpreadInTheDarkOnly(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		ServerPlayer player = builder(helper, 8.5);
		player.setShiftKeyDown(true);
		Testing.hold(player, Items.RED_MUSHROOM, 1);
		onFloor(helper, player, 8);
		helper.assertTrue(helper.getBlockState(BLOCK).isAir(), "a mushroom stands in daylight");
		for (Direction side : new Direction[] {Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
			helper.setBlock(BLOCK.relative(side), Blocks.STONE);
		}
		helper.startSequence()
			// The light takes a moment to go.
			.thenIdle(10)
			.thenExecute(() -> {
				onFloor(helper, player, 8);
				expect(helper, 8, 0, Blocks.RED_MUSHROOM);
			})
			.thenIdle(10)
			.thenWaitUntil(() -> {
				for (int i = 0; i < 200; i++) {
					randomTick(helper, 8, 0);
				}
				helper.assertTrue(count(helper, Blocks.RED_MUSHROOM) > 1, "did not spread");
			})
			.thenExecute(() -> expect(helper, 8, 0, Blocks.RED_MUSHROOM))
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleCaveVinesGrowDownAndGiveBerries(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		build(helper, p(4, 6), state(Blocks.STONE));
		ServerPlayer player = builder(helper, 4.5);
		Testing.hold(player, Items.GLOW_BERRIES, 1);
		onSide(helper, player, Direction.DOWN, 4, 6);
		expect(helper, 4, 5, Blocks.CAVE_VINES);
		helper.startSequence()
			.thenIdle(5)
			.thenWaitUntil(() -> {
				// One that was put down old does not grow, as with the big ones.
				if (at(helper, BLOCK, 4, 5).is(Blocks.CAVE_VINES) && at(helper, BLOCK, 4, 5).getValue(CaveVinesBlock.AGE) == 25) {
					build(helper, p(4, 5), state(Blocks.CAVE_VINES));
				}
				for (int i = 0; i < 50; i++) {
					randomTick(helper, 4, 5);
				}
				expect(helper, 4, 4, Blocks.CAVE_VINES);
				expect(helper, 4, 5, Blocks.CAVE_VINES_PLANT);
			})
			.thenExecute(() -> {
				Testing.hold(player, Items.BONE_MEAL, 1);
				if (!CaveVines.hasGlowBerries(at(helper, BLOCK, 4, 5))) {
					onSide(helper, player, Direction.WEST, 4, 5);
				}
			})
			.thenWaitUntil(() -> helper.assertTrue(CaveVines.hasGlowBerries(at(helper, BLOCK, 4, 5)), "no berries"))
			.thenExecute(() -> {
				player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				onSide(helper, player, Direction.WEST, 4, 5);
			})
			.thenWaitUntil(() -> {
				helper.assertFalse(CaveVines.hasGlowBerries(at(helper, BLOCK, 4, 5)), "berries still there");
				helper.assertTrue(Testing.tinyCount(player, Items.GLOW_BERRIES) > 0, "no berries to pick up");
			})
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleVinesAndLichenSpread(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		for (int y = 0; y < 8; y++) {
			build(helper, p(4, y), state(Blocks.STONE), p(11, y), state(Blocks.STONE), p(12, y), state(Blocks.STONE));
		}
		ServerPlayer player = builder(helper, 5.5);
		Testing.hold(player, Items.VINE, 1);
		onSide(helper, player, Direction.EAST, 4, 6);
		expect(helper, 5, 6, Blocks.VINE);
		ServerPlayer other = builder(helper, 10.5);
		Testing.hold(other, Items.GLOW_LICHEN, 1);
		onSide(helper, other, Direction.WEST, 11, 3);
		expect(helper, 10, 3, Blocks.GLOW_LICHEN);
		Testing.hold(other, Items.BONE_MEAL, 3);
		onSide(helper, other, Direction.WEST, 10, 3);
		helper.assertTrue(count(helper, Blocks.GLOW_LICHEN) == 2, "lichen did not spread");
		helper.assertValueEqual(other.getMainHandItem().getCount(), 2, "bone meal left");
		helper.startSequence()
			.thenIdle(5)
			.thenWaitUntil(() -> {
				for (int i = 0; i < 200; i++) {
					randomTick(helper, 5, 6);
				}
				helper.assertTrue(count(helper, Blocks.VINE) > 1, "vine did not spread");
			})
			// Vines only come off with shears.
			.thenExecute(() -> {
				player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				dig(helper, player, BLOCK, 5, 6);
				helper.assertValueEqual(Testing.tinyCount(player, Items.VINE), 0, "vine from a bare hand");
			})
			.thenSucceed();
	}

	/** A narrow shaft of little water on the floor, three pixels deep. */
	private static ServerPlayer shaft(GameTestHelper helper, int x) {
		for (int y = 0; y < 4; y++) {
			build(helper, p(x - 1, y), state(Blocks.GLASS), p(x + 1, y), state(Blocks.GLASS),
				new BlockPos(x, y, 7), state(Blocks.GLASS), new BlockPos(x, y, 9), state(Blocks.GLASS));
		}
		build(helper, p(x, 0), state(Blocks.WATER), p(x, 1), state(Blocks.WATER), p(x, 2), state(Blocks.WATER));
		return builder(helper, x + 0.5);
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleKelpGrowsInLittleWater(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		ServerPlayer player = shaft(helper, 4);
		Testing.hold(player, Items.KELP, 2);
		onFloor(helper, player, 12);
		helper.assertTrue(at(helper, BLOCK, 12, 0).isAir(), "kelp on dry ground");
		onFloor(helper, player, 4);
		expect(helper, 4, 0, Blocks.KELP);
		helper.startSequence()
			.thenIdle(5)
			.thenWaitUntil(() -> {
				if (at(helper, BLOCK, 4, 0).is(Blocks.KELP) && at(helper, BLOCK, 4, 0).getValue(KelpBlock.AGE) == 25) {
					build(helper, p(4, 0), state(Blocks.KELP));
				}
				for (int i = 0; i < 50; i++) {
					randomTick(helper, 4, 0);
				}
				expect(helper, 4, 0, Blocks.KELP_PLANT);
				expect(helper, 4, 1, Blocks.KELP);
			})
			.thenExecute(() -> {
				player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				dig(helper, player, BLOCK, 4, 0);
				expect(helper, 4, 0, Blocks.WATER);
			})
			// The part above has nothing to stand on and comes off too.
			.thenWaitUntil(() -> {
				expect(helper, 4, 1, Blocks.WATER);
				helper.assertValueEqual(Testing.tinyCount(player, Items.KELP), 2, "tiny kelp");
			})
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleSeagrassGrowsTall(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		ServerPlayer player = shaft(helper, 4);
		Testing.hold(player, Items.SEAGRASS, 1);
		onFloor(helper, player, 4);
		expect(helper, 4, 0, Blocks.SEAGRASS);
		Testing.hold(player, Items.BONE_MEAL, 1);
		onSide(helper, player, Direction.UP, 4, 0);
		expect(helper, 4, 0, Blocks.TALL_SEAGRASS);
		expect(helper, 4, 1, Blocks.TALL_SEAGRASS);
		helper.assertTrue(player.getMainHandItem().isEmpty(), "bone meal not used");
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> {
				expect(helper, 4, 1, Blocks.TALL_SEAGRASS);
				dig(helper, player, BLOCK, 4, 0);
				expect(helper, 4, 0, Blocks.WATER);
				expect(helper, 4, 1, Blocks.WATER);
			})
			.thenSucceed();
	}

	// Bone meal and grass

	private static void bonemeal(GameTestHelper helper, ServerPlayer player, int x, int y) {
		Testing.rightClick(player, Testing.hit(helper, y < 0 ? FLOOR : BLOCK, Direction.UP, x + 0.5, y < 0 ? 16 : y + 1, 8.5));
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void boneMealOnGrassBringsUpLittlePlants(GameTestHelper helper) {
		floor(helper, Blocks.GRASS_BLOCK);
		// Bone meal makes a little tuft tall.
		ServerPlayer player = builder(helper, 2.5);
		Testing.hold(player, Items.SHORT_GRASS, 1);
		onFloor(helper, player, 2);
		Testing.hold(player, Items.BONE_MEAL, 2);
		bonemeal(helper, player, 2, 0);
		expect(helper, 2, 0, Blocks.TALL_GRASS);
		expect(helper, 2, 1, Blocks.TALL_GRASS);
		// On the ground it brings up grass all around.
		Testing.move(helper, player, Testing.pixel(BLOCK, 8.5, 0, 5.5));
		bonemeal(helper, player, 8, -1);
		helper.assertTrue(player.getMainHandItem().isEmpty(), "bone meal not used");
		helper.assertTrue(count(helper, Blocks.SHORT_GRASS) > 5, "no little grass");
		helper.assertFalse(at(helper, BLOCK, 8, 0).isAir(), "nothing where it went");
		helper.succeed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void boneMealOnFlowers(GameTestHelper helper) {
		floor(helper, Blocks.GRASS_BLOCK);
		ServerPlayer player = builder(helper, 4.5);
		Testing.hold(player, Items.PINK_PETALS, 1);
		onFloor(helper, player, 4);
		Testing.hold(player, Items.ROSE_BUSH, 1);
		onFloor(helper, player, 9);
		Testing.hold(player, Items.BONE_MEAL, 2);
		bonemeal(helper, player, 4, 0);
		helper.assertValueEqual(at(helper, BLOCK, 4, 0).getValue(PinkPetalsBlock.AMOUNT), 2, "petals");
		Testing.move(helper, player, Testing.pixel(BLOCK, 9.5, 0, 5.5));
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.WEST, 9, 0.5, 8.5));
		helper.assertValueEqual(Testing.tinyCount(player, Items.ROSE_BUSH), 1, "tiny rose bush");
		helper.succeed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void boneMealOnMossSpreadsIt(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		helper.setBlock(FLOOR, Blocks.MOSS_BLOCK);
		ServerPlayer player = builder(helper, 8.5);
		Testing.hold(player, Items.BONE_MEAL, 1);
		bonemeal(helper, player, 8, -1);
		helper.assertTrue(player.getMainHandItem().isEmpty(), "bone meal not used");
		PixelGrid floor = Pixels.read(helper.getLevel(), helper.absolutePos(FLOOR));
		helper.assertValueEqual(floor.count(), PixelGrid.VOLUME, "ground");
		PixelGrid above = Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK));
		helper.assertTrue(above.count() > 0 && above.count() < 200, "nothing little grew: " + above.count());
		helper.succeed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void boneMealOnALittleAzaleaGrowsATree(GameTestHelper helper) {
		floor(helper, Blocks.GRASS_BLOCK);
		ServerPlayer player = builder(helper, 8.5);
		Testing.hold(player, Items.AZALEA, 1);
		onFloor(helper, player, 8);
		expect(helper, 8, 0, Blocks.AZALEA);
		Testing.hold(player, Items.BONE_MEAL, 64);
		helper.succeedWhen(() -> {
			if (at(helper, BLOCK, 8, 0).is(Blocks.AZALEA)) {
				bonemeal(helper, player, 8, 0);
			}
			expect(helper, 8, 0, Blocks.OAK_LOG);
			helper.assertTrue(count(helper, Blocks.AZALEA_LEAVES) + count(helper, Blocks.FLOWERING_AZALEA_LEAVES) > 4, "no leaves");
			helper.assertTrue(at(helper, FLOOR, 8, 15).is(Blocks.ROOTED_DIRT), "no roots, but " + at(helper, FLOOR, 8, 15));
		});
	}

	/** A random tick for a block of pixels, done right away. */
	private static void tickPixels(GameTestHelper helper, BlockPos block, int times) {
		BlockPos pos = helper.absolutePos(block);
		for (int i = 0; i < times; i++) {
			if (helper.getLevel().getBlockState(pos).getBlock() instanceof PixelBlock) {
				helper.getLevel().getBlockState(pos).randomTick(helper.getLevel(), pos, helper.getLevel().random);
			}
		}
	}

	private static void edit(GameTestHelper helper, BlockPos block, Object... at) {
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		BlockPos first = first(helper, block);
		for (int i = 0; i < at.length; i += 2) {
			pixels.set(first.offset((BlockPos) at[i]), (Pixel) at[i + 1]);
		}
		helper.assertTrue(pixels.write(), "could not edit");
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void grassSpreadsOntoLittleDirtAndDiesUnderThings(GameTestHelper helper) {
		floor(helper, Blocks.GRASS_BLOCK);
		// A bare spot in the lawn, and a little lump of dirt and one of mycelium to spread from.
		edit(helper, FLOOR, new BlockPos(8, 15, 8), Pixel.natural(state(Blocks.DIRT)));
		build(helper, p(2, 0), state(Blocks.MYCELIUM), p(3, 0), state(Blocks.DIRT), p(12, 0), state(Blocks.DIRT));
		helper.startSequence()
			.thenIdle(5)
			.thenWaitUntil(() -> {
				tickPixels(helper, FLOOR, 1);
				tickPixels(helper, BLOCK, 1);
				helper.assertTrue(at(helper, FLOOR, 8, 15).is(Blocks.GRASS_BLOCK), "bare spot");
				helper.assertTrue(at(helper, BLOCK, 3, 0).is(Blocks.MYCELIUM) || at(helper, BLOCK, 3, 0).is(Blocks.GRASS_BLOCK), "lump");
				expect(helper, 12, 0, Blocks.GRASS_BLOCK);
			})
			.thenExecute(() -> {
				ServerPlayer player = builder(helper, 12.5);
				Testing.hold(player, Items.STONE, 1);
				onSide(helper, player, Direction.UP, 12, 0);
				expect(helper, 12, 1, Blocks.STONE);
				tickPixels(helper, BLOCK, 1);
				expect(helper, 12, 0, Blocks.DIRT);
			})
			.thenSucceed();
	}

	// Weather

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleIceAndSnowMeltInBrightLight(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		ServerPlayer player = builder(helper, 4.5);
		Testing.hold(player, Items.ICE, 1);
		onFloor(helper, player, 4);
		Testing.hold(player, Items.SNOW, 1);
		onFloor(helper, player, 9);
		expect(helper, 4, 0, Blocks.ICE);
		expect(helper, 9, 0, Blocks.SNOW);
		tickPixels(helper, BLOCK, 1);
		expect(helper, 4, 0, Blocks.ICE);
		expect(helper, 9, 0, Blocks.SNOW);
		helper.setBlock(BLOCK.west(), Blocks.GLOWSTONE);
		helper.succeedWhen(() -> {
			tickPixels(helper, BLOCK, 1);
			expect(helper, 4, 0, Blocks.WATER);
			expect(helper, 9, 0, Blocks.AIR);
		});
	}

	/** Gives the test area another biome, and returns what puts the old one back. */
	private static Runnable climate(GameTestHelper helper, ResourceKey<Biome> biome) {
		ServerLevel level = helper.getLevel();
		BlockPos from = helper.absolutePos(new BlockPos(0, 0, 0));
		BlockPos to = helper.absolutePos(new BlockPos(4, 5, 4));
		Holder<Biome> before = level.getBiome(helper.absolutePos(BLOCK));
		Registry<Biome> biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
		FillBiomeCommand.fill(level, from, to, biomes.getHolderOrThrow(biome));
		return () -> FillBiomeCommand.fill(level, from, to, before);
	}

	/** The weather the game has now and then for a column, done right away and often, with rain or without. */
	private static void weather(GameTestHelper helper, boolean raining) {
		ServerLevel level = helper.getLevel();
		float before = level.getRainLevel(1.0F);
		level.setRainLevel(raining ? 1.0F : 0.0F);
		level.tickPrecipitation(helper.absolutePos(BLOCK));
		level.setRainLevel(before);
	}

	// Without the sky the test area has a lid of barriers, and no weather gets in.
	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT, skyAccess = true)
	public static void littleWaterFreezesAndSnowSettlesWhereItIsCold(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		// A drop in a hole of its own, and a bump to snow on.
		ServerPlayer player = builder(helper, 4.5);
		for (int x = 3; x <= 5; x++) {
			for (int z = 7; z <= 9; z++) {
				build(helper, new BlockPos(x, 0, z), state(x == 4 && z == 8 ? Blocks.WATER : Blocks.STONE));
			}
		}
		build(helper, p(10, 0), state(Blocks.STONE));
		weather(helper, true);
		expect(helper, 4, 0, Blocks.WATER);
		helper.assertTrue(at(helper, BLOCK, 10, 1).isAir(), "snow where it is warm");
		Runnable restore = climate(helper, Biomes.SNOWY_PLAINS);
		// Only now, or the warm rain above may have put water in it already.
		build(helper, p(12, 0), state(Blocks.CAULDRON));
		helper.succeedWhen(() -> {
			weather(helper, true);
			expect(helper, 4, 0, Blocks.ICE);
			expect(helper, 10, 1, Blocks.SNOW);
			helper.assertTrue(at(helper, BLOCK, 10, 1).getValue(SnowLayerBlock.LAYERS) == 1, "piled up higher than the game's rule");
			expect(helper, 12, 0, Blocks.POWDER_SNOW_CAULDRON);
			restore.run();
		});
	}
}
