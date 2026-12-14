package shrinkbeyond.dev;

import net.minecraft.world.item.DyeColor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.SpeleothemBlock;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.CaveVinesBlock;
import net.minecraft.world.level.block.KelpBlock;
import net.minecraft.world.level.block.FlowerBedBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.circuit.Circuits;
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
@GameTestNamespace(ShrinkBeyond.ID)
public class NatureTests {
	private static final String EMPTY = Testing.EMPTY;
	/** The air above the floor. Pixels of the floor are at height -1 from here. */
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);
	private static final BlockPos FLOOR = BLOCK.below();
	private static final int TIMEOUT = 1200;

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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleSandStaysOnTheSlabItIsPutOn(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		build(helper, p(4, 0), state(Blocks.TORCH), p(7, 0), state(Blocks.OAK_SLAB));
		build(helper, p(4, 1), state(Blocks.SAND), p(7, 1), state(Blocks.GRAVEL), p(7, 2), state(Blocks.SAND));
		helper.startSequence()
			.thenIdle(60)
			.thenExecute(() -> {
				expect(helper, 4, 1, Blocks.SAND);
				expect(helper, 7, 1, Blocks.GRAVEL);
				expect(helper, 7, 2, Blocks.SAND);
				build(helper, p(7, 0), state(Blocks.AIR));
			})
			.thenWaitUntil(() -> {
				expect(helper, 7, 0, Blocks.GRAVEL);
				expect(helper, 7, 1, Blocks.SAND);
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleSandSinksAndConcretePowderSets(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		build(helper, p(4, 0), state(Blocks.WATER), p(4, 1), state(Blocks.WATER), p(9, 0), state(Blocks.WATER), p(9, 1), state(Blocks.WATER));
		build(helper, p(4, 6), state(Blocks.SAND), p(9, 6), state(Blocks.CONCRETE_POWDER.pick(DyeColor.WHITE)));
		helper.succeedWhen(() -> {
			expect(helper, 4, 0, Blocks.SAND);
			expect(helper, 4, 1, Blocks.WATER);
			expect(helper, 9, 1, Blocks.CONCRETE.pick(DyeColor.WHITE));
			expect(helper, 9, 0, Blocks.WATER);
			expect(helper, 9, 6, Blocks.AIR);
		});
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	/** Sand stays on a slab it was put on, and what falls on that sand has landed. */
	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleAnvilLandsOnSandOnASlab(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		build(helper, p(4, 0), state(Blocks.STONE_SLAB), p(4, 1), state(Blocks.SAND));
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 4.5, 2, 8.5), Items.AIR);
		helper.getLevel().addNewPlayer(player);
		for (int tick = 0; tick < 70; tick++) {
			player.tick();
		}
		build(helper, p(4, 8), state(Blocks.ANVIL));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(at(helper, BLOCK, 4, 2).is(BlockTags.ANVIL), "not down"))
			.thenWaitUntil(() -> helper.assertTrue(player.getHealth() < player.getMaxHealth(), "not hurt"))
			.thenExecute(() -> {
				expect(helper, 4, 1, Blocks.SAND);
				helper.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
			})
			.thenSucceed();
	}

	/** Four spruces or jungle trees together grow higher than the block above the one they are in. */
	@GameTest(structure = EMPTY, maxTicks = TIMEOUT, skyAccess = true)
	public static void tallLittleTreesKeepTheirTops(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		GameTestSequence sequence = helper.startSequence();
		for (Block kind : new Block[] {Blocks.SPRUCE_SAPLING, Blocks.JUNGLE_SAPLING, Blocks.SPRUCE_SAPLING, Blocks.JUNGLE_SAPLING}) {
			sequence.thenExecute(() -> {
				Object[] garden = new Object[16];
				for (int i = 0; i < 4; i++) {
					garden[i * 4] = new BlockPos(7 + (i & 1), 14, 8 + (i >> 1));
					garden[i * 4 + 1] = state(Blocks.DIRT);
					garden[i * 4 + 2] = ((BlockPos) garden[i * 4]).above();
					garden[i * 4 + 3] = state(kind).setValue(SaplingBlock.STAGE, 1);
				}
				build(helper, garden);
			}).thenIdle(5).thenExecute(() -> {
				for (int i = 0; i < 100 && at(helper, BLOCK, 7, 15).is(kind); i++) {
					Circuits.bonemeal(helper.getLevel(), helper.absolutePos(BLOCK), PixelGrid.index(7, 15, 8));
				}
				helper.assertTrue(at(helper, BLOCK, 7, 15).is(BlockTags.LOGS), "did not grow, but " + at(helper, BLOCK, 7, 15));
				int trunk = 0;
				int leaves = 0;
				for (int y = 15; y < 64; y++) {
					PixelGrid grid = Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK.above(y >> 4)));
					for (int i = 0; grid != null && i < 256; i++) {
						BlockState state = grid.get(i & 15, y & 15, i >> 4);
						trunk = state.is(BlockTags.LOGS) ? y : trunk;
						leaves = state.is(BlockTags.LEAVES) ? y : leaves;
					}
				}
				helper.assertTrue(leaves > trunk, "cut off at " + trunk + " with leaves up to " + leaves);
				for (BlockPos pos : BlockPos.betweenClosed(BLOCK.offset(-1, 0, -1), BLOCK.offset(1, 3, 1))) {
					helper.setBlock(pos, Blocks.AIR);
				}
			}).thenIdle(5);
		}
		sequence.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleIciclesAndSpikesHangStandAndFall(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		build(helper, p(4, 9), state(Blocks.PACKED_ICE), p(5, 9), state(Blocks.SULFUR));
		ServerPlayer player = builder(helper, 5.5);
		Testing.hold(player, Items.ICICLE, 3);
		onSide(helper, player, Direction.DOWN, 4, 9);
		onSide(helper, player, Direction.DOWN, 4, 8);
		Testing.hold(player, Items.SULFUR_SPIKE, 2);
		onSide(helper, player, Direction.DOWN, 5, 9);
		onFloor(helper, player, 7);
		expect(helper, 4, 8, Blocks.ICICLE);
		expect(helper, 4, 7, Blocks.ICICLE);
		expect(helper, 5, 8, Blocks.SULFUR_SPIKE);
		expect(helper, 7, 0, Blocks.SULFUR_SPIKE);
		helper.assertTrue(at(helper, BLOCK, 4, 8).getValue(BlockStateProperties.ATTACHED) && !at(helper, BLOCK, 4, 7).getValue(BlockStateProperties.ATTACHED), "which one holds on");
		helper.assertValueEqual(at(helper, BLOCK, 4, 7).getValue(SpeleothemBlock.TIP_DIRECTION), Direction.DOWN, "tip of the icicle");
		helper.assertValueEqual(at(helper, BLOCK, 7, 0).getValue(SpeleothemBlock.TIP_DIRECTION), Direction.UP, "tip of the spike on the floor");
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> {
				expect(helper, 4, 7, Blocks.ICICLE);
				Testing.move(helper, player, Testing.pixel(BLOCK, 5.5, 8, 6.5));
				dig(helper, player, BLOCK, 4, 9);
				expect(helper, 4, 9, Blocks.AIR);
				// Digging one after another in a test looks too quick.
				PixelActions.remove(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(5, 9, 8), 1));
				expect(helper, 5, 9, Blocks.AIR);
				Testing.move(helper, player, Testing.pixel(BLOCK, 5.5, 0, 6.5));
			})
			.thenWaitUntil(() -> {
				expect(helper, 4, 8, Blocks.AIR);
				expect(helper, 4, 7, Blocks.AIR);
				expect(helper, 5, 8, Blocks.AIR);
				expectLying(helper, player, Items.SULFUR_SPIKE, 1);
			})
			.thenExecute(() -> expect(helper, 7, 0, Blocks.SULFUR_SPIKE))
			.thenSucceed();
	}

	/** Light melts an icicle but for the first bit of it. */
	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleIciclesMeltInTheLight(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		BlockState icicle = state(Blocks.ICICLE).setValue(SpeleothemBlock.TIP_DIRECTION, Direction.DOWN);
		build(helper, p(4, 9), state(Blocks.PACKED_ICE), p(4, 8), icicle, p(4, 7), icicle);
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> {
				randomTick(helper, 4, 8);
				randomTick(helper, 4, 7);
			})
			.thenIdle(5)
			.thenExecute(() -> {
				expect(helper, 4, 7, Blocks.ICICLE);
				helper.setBlock(BLOCK.above(), Blocks.GLOWSTONE);
			})
			.thenIdle(10)
			.thenExecute(() -> {
				randomTick(helper, 4, 8);
				randomTick(helper, 4, 7);
			})
			.thenWaitUntil(() -> expect(helper, 4, 7, Blocks.AIR))
			.thenExecute(() -> expect(helper, 4, 8, Blocks.ICICLE))
			.thenSucceed();
	}

	/** Big ones open at night and shut by day, and little ones go by the same sky. */
	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleEyeblossomsGoByTheRealSky(GameTestHelper helper) {
		floor(helper, Blocks.GRASS_BLOCK);
		build(helper, p(3, 0), state(Blocks.OPEN_EYEBLOSSOM), p(5, 0), state(Blocks.CLOSED_EYEBLOSSOM), p(7, 0), state(Blocks.POTTED_OPEN_EYEBLOSSOM), p(9, 0), state(Blocks.POTTED_CLOSED_EYEBLOSSOM));
		boolean open = helper.getLevel().environmentAttributes().getValue(EnvironmentAttributes.EYEBLOSSOM_OPEN, helper.absolutePos(BLOCK)).toBoolean(false);
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> {
				for (int x = 3; x < 10; x += 2) {
					randomTick(helper, x, 0);
				}
			})
			.thenWaitUntil(() -> {
				for (int x = 3; x < 10; x += 2) {
					Block wanted = x < 6 ? open ? Blocks.OPEN_EYEBLOSSOM : Blocks.CLOSED_EYEBLOSSOM : open ? Blocks.POTTED_OPEN_EYEBLOSSOM : Blocks.POTTED_CLOSED_EYEBLOSSOM;
					expect(helper, x, 0, wanted);
				}
			})
			.thenSucceed();
	}

	// Growing

	/** What the game does now and then to a pixel, done right away. Returns what is there. */
	private static BlockState randomTick(GameTestHelper helper, int x, int y) {
		ServerLevel hidden = helper.getLevel().getServer().getLevel(Hidden.WORLD);
		BlockPos at = Hidden.of(helper.getLevel().dimension(), helper.absolutePos(BLOCK), PixelGrid.index(x, y, 8));
		hidden.getBlockState(at).randomTick(hidden, at, hidden.getRandom());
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	/** A block only holds so many different things, and a second petal is one more. */
	@GameTest(structure = EMPTY)
	public static void boneMealIsNotLostWhereNothingMoreFits(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		build(helper, p(8, 0), state(Blocks.MOSS_BLOCK), p(8, 1), state(Blocks.PINK_PETALS));
		PixelGrid.Editor editor = Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK)).edit();
		int free = PixelGrid.index(0, 8, 0);
		for (BlockState other : Block.BLOCK_STATE_REGISTRY) {
			if (Pixels.isMaterial(other) && !editor.set(free++, other)) {
				break;
			}
		}
		Pixels.write(helper.getLevel(), helper.absolutePos(BLOCK), editor.build());
		ServerPlayer player = builder(helper, 8.5);
		Testing.hold(player, Items.BONE_MEAL, 2);
		onSide(helper, player, Direction.UP, 8, 1);
		helper.assertValueEqual(at(helper, BLOCK, 8, 1).getValue(FlowerBedBlock.AMOUNT), 1, "petals");
		helper.assertValueEqual(player.getMainHandItem().getCount(), 2, "bone meal left");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleMushroomsSpreadInTheDarkOnly(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		ServerPlayer player = builder(helper, 8.5);
		player.setShiftKeyDown(true);
		Testing.hold(player, Items.RED_MUSHROOM, 1);
		onFloor(helper, player, 8);
		expect(helper, 8, 0, Blocks.RED_MUSHROOM);
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> {
				for (int i = 0; i < 2000; i++) {
					randomTick(helper, 8, 0);
				}
				helper.assertTrue(count(helper, Blocks.RED_MUSHROOM) == 1, "spread in daylight");
				for (Direction side : new Direction[] {Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
					helper.setBlock(BLOCK.relative(side), Blocks.STONE);
				}
			})
			// The light takes a moment to go.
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	/** The two halves come up together and give as much as a big one, whichever of them is cut. */
	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void shearingLittleTallPlantsGivesTwo(GameTestHelper helper) {
		floor(helper, Blocks.GRASS_BLOCK);
		shaft(helper, 4);
		ServerPlayer player = shaft(helper, 8);
		Object[] tall = {4, Blocks.TALL_SEAGRASS, 8, Blocks.TALL_SEAGRASS, 11, Blocks.TALL_GRASS, 13, Blocks.LARGE_FERN};
		for (int i = 0; i < tall.length; i += 2) {
			BlockState plant = state((Block) tall[i + 1]);
			build(helper, p((int) tall[i], 0), plant, p((int) tall[i], 1), plant.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
		}
		Testing.hold(player, Items.SHEARS, 1);
		dig(helper, player, BLOCK, 4, 0);
		expectLying(helper, player, Items.SEAGRASS, 2);
		dig(helper, player, BLOCK, 8, 1);
		expectLying(helper, player, Items.SEAGRASS, 4);
		dig(helper, player, BLOCK, 11, 1);
		expectLying(helper, player, Items.SHORT_GRASS, 2);
		dig(helper, player, BLOCK, 13, 0);
		expectLying(helper, player, Items.FERN, 2);
		helper.assertTrue(at(helper, BLOCK, 11, 0).isAir() && at(helper, BLOCK, 13, 1).isAir(), "half a plant left");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleTallGrassGivesOneSeedAtMost(GameTestHelper helper) {
		floor(helper, Blocks.GRASS_BLOCK);
		ServerPlayer player = shaft(helper, 8);
		Testing.hold(player, Items.GOLDEN_HOE, 1);
		player.getMainHandItem().enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FORTUNE), 3);
		BlockState plant = state(Blocks.TALL_GRASS);
		int before = 0;
		for (int i = 0; i < 60; i++) {
			player.getMainHandItem().setDamageValue(0);
			build(helper, p(11, 0), plant, p(11, 1), plant.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
			dig(helper, player, BLOCK, 11, 0);
			int seeds = Testing.tinyCount(player, Items.WHEAT_SEEDS);
			helper.assertTrue(seeds <= before + 1, seeds - before + " seeds from one plant");
			before = seeds;
		}
		helper.assertTrue(before > 0, "no seeds at all");
		helper.succeed();
	}

	/** Between two ticks too, what was picked is no longer there to dig up. */
	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void pickedLittleBerriesCannotBeDugUpAgain(GameTestHelper helper) {
		floor(helper, Blocks.GRASS_BLOCK);
		build(helper, p(8, 0), state(Blocks.SWEET_BERRY_BUSH).setValue(SweetBerryBushBlock.AGE, 3));
		ServerPlayer player = builder(helper, 8.5);
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> {
				onSide(helper, player, Direction.UP, 8, 0);
				int picked = Testing.tinyCount(player, Items.SWEET_BERRIES);
				helper.assertTrue(picked > 0, "no berries");
				dig(helper, player, BLOCK, 8, 0);
				helper.assertTrue(at(helper, BLOCK, 8, 0).isAir(), "the bush is still there");
				expectLying(helper, player, Items.SWEET_BERRIES, picked);
			})
			.thenSucceed();
	}

	// Bone meal and grass

	private static void bonemeal(GameTestHelper helper, ServerPlayer player, int x, int y) {
		Testing.rightClick(player, Testing.hit(helper, y < 0 ? FLOOR : BLOCK, Direction.UP, x + 0.5, y < 0 ? 16 : y + 1, 8.5));
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void boneMealOnFlowers(GameTestHelper helper) {
		floor(helper, Blocks.GRASS_BLOCK);
		ServerPlayer player = builder(helper, 4.5);
		Testing.hold(player, Items.PINK_PETALS, 1);
		onFloor(helper, player, 4);
		Testing.hold(player, Items.ROSE_BUSH, 1);
		onFloor(helper, player, 9);
		Testing.hold(player, Items.BONE_MEAL, 2);
		bonemeal(helper, player, 4, 0);
		helper.assertValueEqual(at(helper, BLOCK, 4, 0).getValue(FlowerBedBlock.AMOUNT), 2, "petals");
		Testing.move(helper, player, Testing.pixel(BLOCK, 9.5, 0, 5.5));
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.WEST, 9, 0.5, 8.5));
		helper.assertValueEqual(Testing.tinyCount(player, Items.ROSE_BUSH), 1, "tiny rose bush");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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
				helper.getLevel().getBlockState(pos).randomTick(helper.getLevel(), pos, helper.getLevel().getRandom());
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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
				FillBiomeCommand.fill(level, from, to, level.registryAccess().getOrThrow(biome));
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
	@GameTest(structure = EMPTY, maxTicks = TIMEOUT, skyAccess = true)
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
