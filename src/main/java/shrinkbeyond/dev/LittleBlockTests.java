package shrinkbeyond.dev;

import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.item.DyeColor;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.animal.golem.SnowGolem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.SculkSensorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SculkSensorPhase;
import net.minecraft.world.level.block.state.properties.Tilt;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.circuit.Hidden;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.LittleSigns;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinyAnimals;

/** Little cakes, cobwebs, growing things, hanging signs, sensors and golems. */
@GameTestNamespace(ShrinkBeyond.ID)
public class LittleBlockTests {
	private static final String EMPTY = Testing.EMPTY;
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);
	private static final int TIMEOUT = 1200;

	private static void floor(GameTestHelper helper, Block block) {
		for (int x = 0; x < 5; x++) {
			for (int z = 0; z < 5; z++) {
				helper.setBlock(new BlockPos(x, 1, z), block);
			}
		}
	}

	private static BlockPos first(GameTestHelper helper) {
		BlockPos origin = helper.absolutePos(BLOCK);
		return new BlockPos(origin.getX() * 16, origin.getY() * 16, origin.getZ() * 16);
	}

	/** Pairs of a place in the block, in pixels, and what goes there. */
	private static void build(GameTestHelper helper, Object... at) {
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		for (int i = 0; i < at.length; i += 2) {
			pixels.set(first(helper).offset((BlockPos) at[i]), Pixel.built((BlockState) at[i + 1]));
		}
		pixels.updateNeighbours();
		helper.assertTrue(pixels.write(), "could not build");
	}

	/**
	 * Takes the little blocks away again. What works in the hidden world keeps a wide patch of it loaded, and test areas
	 * are so far apart that those would add up to more memory than the test server has.
	 */
	private static void tidy(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.AIR);
		helper.setBlock(BLOCK.above(), Blocks.AIR);
	}

	private static BlockPos p(int x, int y) {
		return new BlockPos(x, y, 8);
	}

	private static BlockState at(GameTestHelper helper, int x, int y) {
		return Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK)).get(x, y, 8);
	}

	private static ServerPlayer player(GameTestHelper helper) {
		return Testing.tiny(helper, Testing.pixel(BLOCK, 4.5, 0, 6.0), Items.AIR);
	}

	private static void click(GameTestHelper helper, ServerPlayer player, Item item, Direction face, double x, double y) {
		if (item == Items.AIR) {
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		} else {
			Testing.hold(player, item, 1);
		}
		Testing.rightClick(player, Testing.hit(helper, BLOCK, face, x, y, 8.5));
	}

	private static void randomTick(GameTestHelper helper, int x, int y) {
		ServerLevel hidden = helper.getLevel().getServer().getLevel(Hidden.WORLD);
		BlockPos at = Hidden.of(helper.getLevel().dimension(), helper.absolutePos(BLOCK), PixelGrid.index(x, y, 8));
		hidden.getBlockState(at).randomTick(hidden, at, hidden.getRandom());
	}

	/** Puts someone at a spot in pixels and lets what is little there have a go at them. */
	private static void standIn(GameTestHelper helper, ServerPlayer player, double x, double y) {
		Testing.move(helper, player, Testing.pixel(BLOCK, x, y, 8.5));
		BlockPos pos = helper.absolutePos(BLOCK);
		helper.getLevel().getBlockState(pos).entityInside(helper.getLevel(), pos, player, InsideBlockEffectApplier.NOOP, true);
	}

	@GameTest(structure = EMPTY)
	public static void aLittleCakeIsEatenInSevenBites(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		build(helper, p(4, 0), Blocks.CAKE.defaultBlockState());
		ServerPlayer player = player(helper);
		player.getFoodData().setFoodLevel(4);
		click(helper, player, Items.AIR, Direction.UP, 4.5, 0.5);
		helper.assertValueEqual(player.getFoodData().getFoodLevel(), 6, "food");
		helper.assertValueEqual(at(helper, 4, 0).getValue(CakeBlock.BITES), 1, "bites");
		for (int i = 0; i < 6; i++) {
			player.getFoodData().setFoodLevel(4);
			click(helper, player, Items.AIR, Direction.UP, 4.5, 0.4);
		}
		helper.assertTrue(at(helper, 4, 0).isAir(), "cake left: " + at(helper, 4, 0));

		build(helper, p(4, 0), Blocks.CAKE.defaultBlockState());
		player.getFoodData().setFoodLevel(4);
		click(helper, player, Items.DYED_CANDLE.pick(DyeColor.RED), Direction.UP, 4.5, 0.5);
		helper.assertTrue(at(helper, 4, 0).is(Blocks.DYED_CANDLE_CAKE.pick(DyeColor.RED)), "no candle on it: " + at(helper, 4, 0));
		helper.assertValueEqual(player.getFoodData().getFoodLevel(), 4, "ate while putting a candle on");
		click(helper, player, Items.FLINT_AND_STEEL, Direction.UP, 4.5, 0.9);
		helper.assertTrue(at(helper, 4, 0).getValue(BlockStateProperties.LIT), "not lit: " + at(helper, 4, 0));
		click(helper, player, Items.AIR, Direction.UP, 4.5, 0.9);
		helper.assertFalse(at(helper, 4, 0).getValue(BlockStateProperties.LIT), "still lit");
		player.getInventory().clearContent();
		click(helper, player, Items.AIR, Direction.UP, 4.5, 0.4);
		helper.assertTrue(at(helper, 4, 0).is(Blocks.CAKE) && at(helper, 4, 0).getValue(CakeBlock.BITES) == 1, "not a cut cake");
		helper.succeedWhen(() -> helper.assertValueEqual(Testing.tinyCount(player, Items.DYED_CANDLE.pick(DyeColor.RED)), 1, "candles"));
	}

	@GameTest(structure = EMPTY)
	public static void aLittleCobwebHoldsSomeoneItsSize(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		build(helper, p(4, 0), Blocks.COBWEB.defaultBlockState());
		ServerPlayer player = player(helper);
		standIn(helper, player, 4.5, 0);
		double from = player.getX();
		player.move(MoverType.SELF, new Vec3(0.004, 0.0, 0.0));
		helper.assertTrue(Math.abs(player.getX() - from - 0.001) < 1.0E-5, "moved " + (player.getX() - from));
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleChorusGrows(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		build(helper, p(4, 0), Blocks.END_STONE.defaultBlockState(), p(4, 1), Blocks.CHORUS_FLOWER.defaultBlockState());
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> randomTick(helper, 4, 1))
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 4, 1).is(Blocks.CHORUS_PLANT) && at(helper, 4, 2).is(Blocks.CHORUS_FLOWER),
				"not grown: " + at(helper, 4, 1)))
			.thenExecute(() -> tidy(helper))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleDripstoneFillsALittleCauldron(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		BlockState stone = Blocks.STONE.defaultBlockState();
		build(helper,
			p(4, 0), Blocks.CAULDRON.defaultBlockState(),
			p(4, 4), Blocks.DRIPSTONE_BLOCK.defaultBlockState(),
			p(4, 3), Blocks.POINTED_DRIPSTONE.defaultBlockState().setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN),
			p(3, 5), stone, p(5, 5), stone, new BlockPos(4, 5, 7), stone, new BlockPos(4, 5, 9), stone,
			p(4, 5), Blocks.WATER.defaultBlockState());
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> {
				for (int i = 0; i < 200; i++) {
					randomTick(helper, 4, 3);
				}
			})
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 4, 0).is(Blocks.WATER_CAULDRON), "no drip: " + at(helper, 4, 0)))
			.thenExecute(() -> helper.assertValueEqual(at(helper, 4, 0).getValue(LayeredCauldronBlock.LEVEL), 1, "level"))
			.thenExecute(() -> tidy(helper))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void boneMealWorksOnLittleDripleafAndNylium(GameTestHelper helper) {
		floor(helper, Blocks.CRIMSON_NYLIUM);
		helper.setBlock(new BlockPos(2, 1, 2), Blocks.NETHERRACK);
		build(helper, p(4, 0), Blocks.NETHERRACK.defaultBlockState(), p(3, 0), Blocks.CRIMSON_NYLIUM.defaultBlockState(),
			p(10, 0), Blocks.DIRT.defaultBlockState(), p(10, 1), Blocks.BIG_DRIPLEAF.defaultBlockState());
		ServerPlayer player = player(helper);
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> {
				click(helper, player, Items.BONE_MEAL, Direction.UP, 4.5, 1);
				helper.assertTrue(player.getMainHandItem().isEmpty(), "bone meal not used on netherrack");
				click(helper, player, Items.BONE_MEAL, Direction.UP, 10.5, 2);
				helper.assertTrue(player.getMainHandItem().isEmpty(), "bone meal not used on dripleaf");
			})
			.thenWaitUntil(() -> {
				helper.assertTrue(at(helper, 4, 0).is(Blocks.CRIMSON_NYLIUM), "netherrack stayed: " + at(helper, 4, 0));
				helper.assertTrue(at(helper, 10, 1).is(Blocks.BIG_DRIPLEAF_STEM) && at(helper, 10, 2).is(Blocks.BIG_DRIPLEAF), "dripleaf did not grow");
			})
			.thenExecute(() -> tidy(helper))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleDripleafGivesWay(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		build(helper, p(4, 0), Blocks.DIRT.defaultBlockState(), p(4, 1), Blocks.BIG_DRIPLEAF.defaultBlockState());
		ServerPlayer player = player(helper);
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> {
				player.setOnGround(true);
				standIn(helper, player, 4.5, 1.9375);
			})
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 4, 1).getValue(BlockStateProperties.TILT) == Tilt.FULL, "flat: " + at(helper, 4, 1)))
			.thenExecute(() -> tidy(helper))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleSoulSandMakesBubblesThatLift(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		BlockState stone = Blocks.STONE.defaultBlockState();
		// Two rings of four stones to hold the water in, then the soul sand and two drops.
		Object[] shaft = new Object[2 * 2 * 4 + 2 * 3];
		int i = 0;
		for (int y = 1; y <= 2; y++) {
			for (BlockPos side : List.of(p(3, y), p(5, y), new BlockPos(4, y, 7), new BlockPos(4, y, 9))) {
				shaft[i++] = side;
				shaft[i++] = stone;
			}
		}
		shaft[i++] = p(4, 0);
		shaft[i++] = Blocks.SOUL_SAND.defaultBlockState();
		shaft[i++] = p(4, 1);
		shaft[i++] = Blocks.WATER.defaultBlockState();
		shaft[i++] = p(4, 2);
		shaft[i] = Blocks.WATER.defaultBlockState();
		build(helper, shaft);
		ServerPlayer player = player(helper);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 4, 1).is(Blocks.BUBBLE_COLUMN) && at(helper, 4, 2).is(Blocks.BUBBLE_COLUMN),
				"no bubbles: " + at(helper, 4, 1)))
			.thenExecute(() -> {
				player.setDeltaMovement(Vec3.ZERO);
				standIn(helper, player, 4.5, 1.1);
				double up = player.getDeltaMovement().y;
				helper.assertTrue(up > 0.0 && up < 0.05, "lifted " + up);
			})
			.thenExecute(() -> tidy(helper))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY)
	public static void littleHangingSignsHangAndAreWritten(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		BlockState stone = Blocks.STONE.defaultBlockState();
		build(helper, p(4, 2), stone, p(8, 1), stone);
		ServerPlayer player = player(helper);
		click(helper, player, Items.OAK_HANGING_SIGN, Direction.DOWN, 4.5, 2);
		helper.assertTrue(at(helper, 4, 1).is(Blocks.OAK_HANGING_SIGN), "none under the ceiling: " + at(helper, 4, 1));
		PixelRegion region = new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(4, 1, 8), 1);
		LittleSigns.write(player, region, true, List.of("Tiny", "", "", ""));
		PixelBlockEntity pixels = (PixelBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(BLOCK));
		helper.assertValueEqual(pixels.writing(region.corner()).front().getMessages(false).get(0).getString(), "Tiny", "words");
		click(helper, player, Items.OAK_HANGING_SIGN, Direction.DOWN, 4.5, 1);
		helper.assertTrue(at(helper, 4, 0).is(Blocks.OAK_HANGING_SIGN), "none chained under it: " + at(helper, 4, 0));

		click(helper, player, Items.SPRUCE_HANGING_SIGN, Direction.WEST, 8, 1.5);
		helper.assertFalse(at(helper, 7, 1).isAir(), "none on the wall");
		helper.assertTrue(at(helper, 7, 1).is(Blocks.SPRUCE_WALL_HANGING_SIGN), "wrong sign: " + at(helper, 7, 1));
		helper.assertTrue(at(helper, 7, 1).getValue(BlockStateProperties.HORIZONTAL_FACING).getAxis() == Direction.Axis.Z, "facing");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT, environment = "quiet")
	public static void aLittleSculkSensorHearsTinySteps(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		build(helper, p(4, 0), Blocks.SCULK_SENSOR.defaultBlockState());
		ServerPlayer player = player(helper);
		Vec3 near = helper.absoluteVec(Testing.pixel(BLOCK, 7.5, 0, 8.5));
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> {
				player.setShiftKeyDown(true);
				helper.getLevel().gameEvent(GameEvent.STEP, near, GameEvent.Context.of(player));
			})
			.thenIdle(10)
			.thenExecute(() -> {
				helper.assertTrue(at(helper, 4, 0).getValue(SculkSensorBlock.PHASE) == SculkSensorPhase.INACTIVE, "heard someone sneaking");
				player.setShiftKeyDown(false);
				helper.getLevel().gameEvent(GameEvent.STEP, near, GameEvent.Context.of(player));
			})
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 4, 0).getValue(SculkSensorBlock.PHASE) == SculkSensorPhase.ACTIVE, "heard nothing"))
			.thenExecute(() -> tidy(helper))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT, environment = "quiet")
	public static void aLittleSculkSensorHearsLittleBuilding(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		build(helper, p(4, 0), Blocks.SCULK_SENSOR.defaultBlockState());
		ServerPlayer player = player(helper);
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> {
				Testing.hold(player, Items.STONE, 1);
				Testing.rightClick(player, Testing.hit(helper, BLOCK.below(), Direction.UP, 7.5, 16, 8.5));
				helper.assertTrue(at(helper, 7, 0).is(Blocks.STONE), "not placed");
			})
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 4, 0).getValue(SculkSensorBlock.PHASE) == SculkSensorPhase.ACTIVE, "heard nothing"))
			.thenExecute(() -> tidy(helper))
			.thenSucceed();
	}

	private static <T extends LivingEntity> List<T> golems(GameTestHelper helper, Class<T> kind) {
		return helper.getLevel().getEntitiesOfClass(kind, new AABB(helper.absolutePos(BLOCK)).inflate(1.0));
	}

	@GameTest(structure = EMPTY, environment = "quiet")
	public static void aLittleSnowGolemComesToLife(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		build(helper, p(4, 0), Blocks.SNOW_BLOCK.defaultBlockState(), p(4, 1), Blocks.SNOW_BLOCK.defaultBlockState());
		ServerPlayer player = player(helper);
		click(helper, player, Items.CARVED_PUMPKIN, Direction.UP, 4.5, 2);
		helper.assertTrue(at(helper, 4, 0).isAir() && at(helper, 4, 1).isAir() && at(helper, 4, 2).isAir(), "blocks left");
		List<SnowGolem> golems = golems(helper, SnowGolem.class);
		helper.assertValueEqual(golems.size(), 1, "golems");
		helper.assertTrue(TinyAnimals.is(golems.get(0)), "a big one");
		golems.get(0).discard();
		helper.succeed();
	}

	@GameTest(structure = EMPTY, environment = "quiet")
	public static void aLittleIronGolemComesToLifeAndIsMended(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		BlockState iron = Blocks.IRON_BLOCK.defaultBlockState();
		build(helper, p(4, 0), iron, p(3, 1), iron, p(4, 1), iron, p(5, 1), iron);
		ServerPlayer player = player(helper);
		click(helper, player, Items.CARVED_PUMPKIN, Direction.UP, 4.5, 2);
		List<IronGolem> golems = golems(helper, IronGolem.class);
		helper.assertValueEqual(golems.size(), 1, "golems");
		IronGolem golem = golems.get(0);
		helper.assertTrue(TinyAnimals.is(golem) && golem.isPlayerCreated(), "not a little friendly one");
		golem.setHealth(50.0F);
		Testing.hold(player, Items.IRON_INGOT, 2);
		player.interactOn(golem, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertValueEqual(golem.getHealth(), 75.0F, "health");
		ItemStack left = player.getMainHandItem();
		helper.assertTrue(TinyItem.isTiny(left) && left.getCount() == 1, "ingots left: " + left);
		golem.discard();
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void nothingComesToLifeInTheHiddenWorld(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		BlockState snow = Blocks.SNOW_BLOCK.defaultBlockState();
		// A block of redstone has the hidden world look after this block.
		build(helper, p(10, 0), Blocks.REDSTONE_BLOCK.defaultBlockState(), p(4, 0), snow, p(4, 1), snow);
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> build(helper, p(4, 2), Blocks.CARVED_PUMPKIN.defaultBlockState()))
			.thenIdle(10)
			.thenExecute(() -> helper.assertTrue(at(helper, 4, 0).is(Blocks.SNOW_BLOCK) && at(helper, 4, 2).is(Blocks.CARVED_PUMPKIN),
				"the hidden world built a golem"))
			.thenExecute(() -> tidy(helper))
			.thenSucceed();
	}

	/** The game keeps hundreds of chunks around each spot something little runs in. At this height they have to be light. */
	@GameTest(structure = EMPTY)
	public static void theHiddenWorldIsLight(GameTestHelper helper) {
		ServerLevel hidden = helper.getLevel().getServer().getLevel(Hidden.WORLD);
		// Far from where any test has little things running.
		ChunkPos middle = new ChunkPos(40000 + hidden.getRandom().nextInt(10000), 40000 + hidden.getRandom().nextInt(10000));
		ChunkAccess chunk = hidden.getChunk(middle.x(), middle.z());
		helper.assertTrue(chunk instanceof LevelChunk, "not finished: " + chunk.getPersistedStatus());
		helper.assertTrue(hidden.getBiome(middle.getWorldPosition()).is(Biomes.THE_VOID), "not the void, where it never rains");
		int highest = hidden.getHeight(Heightmap.Types.MOTION_BLOCKING, middle.getMinBlockX(), middle.getMinBlockZ());
		helper.assertValueEqual(highest, hidden.getMinY(), "highest block");
		int around = 0;
		for (int x = -10; x <= 10; x++) {
			for (int z = -10; z <= 10; z++) {
				ChunkAccess other = hidden.getChunkSource().getChunk(middle.x() + x, middle.z() + z, ChunkStatus.EMPTY, false);
				if (other == null) {
					continue;
				}
				around++;
				helper.assertTrue(other.getPersistedStatus() == ChunkStatus.FULL, "the game is generating one: " + other.getPersistedStatus());
				for (LevelChunkSection section : other.getSections()) {
					helper.assertTrue(section.getBiomes() == other.getSection(0).getBiomes(), "every section has biomes of its own");
				}
			}
		}
		helper.assertTrue(around > 1, "found none of the chunks around it");
		helper.succeed();
	}
}
