package shrinkbeyond.dev;

import net.minecraft.world.item.DyeColor;
import static shrinkbeyond.dev.Testing.EMPTY;
import static shrinkbeyond.dev.Testing.pixel;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.interact.Bounces;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.little.LittleArrow;
import shrinkbeyond.little.LittleBoat;
import shrinkbeyond.little.Littles;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/** What little and dug pixels do to a body on them or in them, and what little pistons do with one. */
@GameTestNamespace(ShrinkBeyond.ID)
public class ContactTests {
	/** The air above the floor. Pixels of the floor are at height -1 from here. */
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);
	private static final int TIMEOUT = 1200;
	/** How much of a push is left after a tick on ordinary ground. */
	private static final double ON_STONE = 0.6 * 0.91;

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 5; x++) {
			for (int z = 0; z < 5; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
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

	private static void row(GameTestHelper helper, int z, Block block) {
		Object[] at = new Object[32];
		for (int x = 0; x < 16; x++) {
			at[x * 2] = new BlockPos(x, 0, z);
			at[x * 2 + 1] = block.defaultBlockState();
		}
		build(helper, at);
	}

	/** A big block of this above the floor with one pixel dug out of a corner, so it is made of pixels. */
	private static void dug(GameTestHelper helper, Block block) {
		helper.setBlock(BLOCK, block);
		ServerPlayer digger = tiny(helper, 0.5, 16, 0.5);
		PixelActions.dig(digger, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(0, 15, 0), 1));
		helper.assertTrue(Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK)).get(0, 15, 0).isAir(), "could not dig " + block);
	}

	/** A tiny player at a spot counted in pixels from the corner of the block above the floor. */
	private static ServerPlayer tiny(GameTestHelper helper, double x, double y, double z) {
		return Testing.tiny(helper, pixel(BLOCK, x, y, z), Items.AIR);
	}

	/** Newcomers cannot be hurt for the first three seconds. */
	private static ServerPlayer hurtable(GameTestHelper helper, double x, double y, double z) {
		ServerPlayer player = tiny(helper, x, y, z);
		for (int tick = 0; tick < 65; tick++) {
			player.tick();
		}
		return player;
	}

	private static void ticks(Entity entity, int count) {
		for (int tick = 0; tick < count; tick++) {
			if (entity instanceof ServerPlayer player) {
				player.doTick();
			} else {
				entity.tick();
			}
		}
	}

	/** Where someone is, counted in pixels from the corner of the block above the floor. */
	private static Vec3 spot(GameTestHelper helper, Entity entity) {
		return entity.position().subtract(helper.absoluteVec(pixel(BLOCK, 0, 0, 0))).scale(16.0);
	}

	/** How much of a push to the east is left after one tick on whatever is underfoot. */
	private static double kept(ServerPlayer player) {
		ticks(player, 3);
		player.setDeltaMovement(0.02, 0.0, 0.0);
		player.doTick();
		return player.getDeltaMovement().x / 0.02;
	}

	private static void expectKept(GameTestHelper helper, ServerPlayer player, double expected, String on) {
		double kept = kept(player);
		helper.assertTrue(Math.abs(kept - expected) < 0.01, on + " should keep " + expected + " of a push, not " + kept + " at " + spot(helper, player));
	}

	private static void wear(ServerPlayer player, EquipmentSlot slot, ItemStack stack) {
		player.setItemSlot(slot, TinyItem.shrink(stack));
	}

	private static ItemStack enchanted(GameTestHelper helper, ItemStack stack, net.minecraft.resources.ResourceKey<net.minecraft.world.item.enchantment.Enchantment> enchantment) {
		stack.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(enchantment), 1);
		return stack;
	}

	// Slippery, slow and bouncy

	@GameTest(structure = EMPTY)
	public static void littleIceSlides(GameTestHelper helper) {
		floor(helper);
		row(helper, 2, Blocks.STONE);
		row(helper, 5, Blocks.ICE);
		row(helper, 8, Blocks.PACKED_ICE);
		row(helper, 11, Blocks.BLUE_ICE);
		expectKept(helper, tiny(helper, 4.5, 1, 2.5), ON_STONE, "little stone");
		expectKept(helper, tiny(helper, 4.5, 1, 5.5), 0.98 * 0.91, "little ice");
		expectKept(helper, tiny(helper, 4.5, 1, 8.5), 0.98 * 0.91, "little packed ice");
		expectKept(helper, tiny(helper, 4.5, 1, 11.5), 0.989 * 0.91, "little blue ice");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void dugIceStaysSlippery(GameTestHelper helper) {
		floor(helper);
		dug(helper, Blocks.BLUE_ICE);
		expectKept(helper, tiny(helper, 8.5, 16, 8.5), 0.989 * 0.91, "dug blue ice");
		expectKept(helper, Testing.survivor(helper, pixel(BLOCK, 8, 16, 8), Items.AIR), 0.989 * 0.91, "a big player on dug blue ice");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void soulSandAndHoneySlow(GameTestHelper helper) {
		floor(helper);
		row(helper, 2, Blocks.STONE);
		row(helper, 5, Blocks.SOUL_SAND);
		row(helper, 8, Blocks.SOUL_SOIL);
		row(helper, 11, Blocks.HONEY_BLOCK);
		expectKept(helper, tiny(helper, 4.5, 14.0 / 16, 5.5), 0.4 * ON_STONE, "little soul sand");
		// At normal size soul soil only matters to Soul Speed.
		expectKept(helper, tiny(helper, 4.5, 1, 8.5), ON_STONE, "little soul soil");
		ServerPlayer sticky = tiny(helper, 4.5, 15.0 / 16, 11.5);
		expectKept(helper, sticky, 0.4 * ON_STONE, "little honey");

		ServerPlayer free = tiny(helper, 4.5, 1, 2.5);
		ticks(free, 3);
		free.jumpFromGround();
		sticky.setDeltaMovement(Vec3.ZERO);
		sticky.jumpFromGround();
		double jump = sticky.getDeltaMovement().y / free.getDeltaMovement().y;
		helper.assertTrue(Math.abs(jump - 0.5) < 0.01, "honey should halve a jump, not " + jump);
		helper.succeed();
	}

	private static List<BlockState> softGrounds() {
		List<BlockState> grounds = new ArrayList<>(List.of(Blocks.SOUL_SAND.defaultBlockState(), Blocks.MUD.defaultBlockState()));
		grounds.addAll(Blocks.SNOW.getStateDefinition().getPossibleStates());
		return grounds;
	}

	/** Big players sink in a little, which would put tiny eyes below the ground. */
	@GameTest(structure = EMPTY)
	public static void tinyPlayersStandOnTopOfSoftGround(GameTestHelper helper) {
		floor(helper);
		for (BlockState ground : softGrounds()) {
			double top = ground.getShape(helper.getLevel(), BlockPos.ZERO).max(Direction.Axis.Y) * 16.0;
			helper.setBlock(BLOCK, ground);
			ServerPlayer player = tiny(helper, 8.5, top + 0.5, 8.5);
			ticks(player, 10);
			helper.assertTrue(Math.abs(spot(helper, player).y - top) < 0.01, "standing at " + spot(helper, player).y + " on " + ground);
			ServerPlayer big = Testing.survivor(helper, pixel(BLOCK, 8, 16.5, 8), Items.AIR);
			ticks(big, 20);
			helper.assertTrue(Math.abs(spot(helper, big).y - top + 2.0) < 0.01, "a big player at " + spot(helper, big).y + " on " + ground);
			if (ground.is(Blocks.SOUL_SAND)) {
				expectKept(helper, player, 0.4 * ON_STONE, "soul sand");
			}
		}
		helper.succeed();
	}

	/** Someone big has sunk in a little, so that is where they are when they get small. */
	@GameTest(structure = EMPTY)
	public static void shrinkingOnSoftGroundLeavesYouOnTop(GameTestHelper helper) {
		floor(helper);
		for (BlockState ground : softGrounds()) {
			double top = ground.getShape(helper.getLevel(), BlockPos.ZERO).max(Direction.Axis.Y) * 16.0;
			for (BlockPos at : BlockPos.betweenClosed(BLOCK.offset(-1, 0, -1), BLOCK.offset(1, 0, 1))) {
				helper.setBlock(at, ground);
			}
			ServerPlayer player = Testing.survivor(helper, pixel(BLOCK, 8, 16.5, 8), Items.AIR);
			ticks(player, 20);
			helper.assertTrue(Math.abs(spot(helper, player).y - top + 2.0) < 0.01, "big at " + spot(helper, player).y + " on " + ground);
			for (double scale = 1.0; scale > TinySize.TINY_SCALE; scale *= 0.5) {
				TinySize.setScale(player, scale);
				ticks(player, 1);
				helper.assertFalse(player.isInWall(), "choking at size " + scale + " in " + ground);
			}
			TinySize.setScale(player, TinySize.TINY_SCALE);
			ticks(player, 20);
			helper.assertTrue(Math.abs(spot(helper, player).y - top) < 0.01, "tiny at " + spot(helper, player).y + " on " + ground);
			helper.assertFalse(player.isInWall(), "choking in " + ground);
			// And where pixels are little cubes of their own, these are like any other block.
			helper.assertTrue(TinyShapes.pixels(ground) == null, "something missing from " + ground);
		}
		helper.succeed();
	}

	/** Only its foot is solid for everyone else. */
	@GameTest(structure = EMPTY)
	public static void tinyPlayersStandOnTheDeskOfALectern(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.LECTERN.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
		for (double[] step : new double[][] {{3.0, 14.0}, {7.5, 16.0}, {12.0, 18.0}}) {
			ServerPlayer player = tiny(helper, 8.5, step[1] + 1.0, step[0]);
			ticks(player, 10);
			helper.assertTrue(Math.abs(spot(helper, player).y - step[1]) < 0.01, "standing at " + spot(helper, player).y + " instead of " + step[1]);
		}
		helper.succeed();
	}

	/** Whoever is big stands on its foot, with their feet in the desk. */
	@GameTest(structure = EMPTY)
	public static void shrinkingOnALecternPutsYouOnItsDesk(GameTestHelper helper) {
		floor(helper);
		for (Direction facing : Direction.Plane.HORIZONTAL) {
			helper.setBlock(BLOCK, Blocks.LECTERN.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing));
			for (double x = 4.5; x < 12.0; x += 1.0) {
				for (double z = 4.5; z < 12.0; z += 1.0) {
					ServerPlayer player = Testing.survivor(helper, pixel(BLOCK, x, 18, z), Items.AIR);
					ticks(player, 10);
					TinySize.setScale(player, TinySize.TINY_SCALE);
					player.refreshDimensions();
					ticks(player, 10);
					String where = spot(helper, player) + " after " + x + " " + z + ", facing " + facing;
					helper.assertTrue(helper.getLevel().noCollision(player), "inside the desk at " + where);
					helper.assertTrue(spot(helper, player).y > 13.9, "fell through it to " + where);
				}
			}
		}
		helper.succeed();
	}

	/** A friend puts layer after layer where they are, or they are teleported into it. */
	@GameTest(structure = EMPTY)
	public static void nobodyTinyStaysInSnow(GameTestHelper helper) {
		floor(helper);
		for (int layers = 1; layers <= 8; layers++) {
			ServerPlayer player = tiny(helper, 8.5, 0.0, 8.5);
			helper.setBlock(BLOCK, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, layers));
			ticks(player, 5);
			helper.assertTrue(Math.abs(spot(helper, player).y - layers * 2) < 0.01, "at " + spot(helper, player).y + " in " + layers + " layers");
			helper.setBlock(BLOCK, Blocks.AIR);
		}
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void littleThingsStayOnTopOfSoftGround(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.SOUL_SAND);
		LittleBoat boat = new LittleBoat(Littles.BOAT.get(), helper.getLevel());
		LittleArrow arrow = new LittleArrow(Littles.ARROW.get(), helper.getLevel());
		boat.setPos(helper.absoluteVec(pixel(BLOCK, 5, 17, 5)));
		arrow.setPos(helper.absoluteVec(pixel(BLOCK, 11, 20, 11)));
		arrow.setDeltaMovement(0.0, -0.1, 0.0);
		ArmorStand stand = new ArmorStand(EntityTypes.ARMOR_STAND, helper.getLevel());
		stand.getAttribute(Attributes.SCALE).setBaseValue(TinySize.TINY_SCALE);
		stand.refreshDimensions();
		stand.setPos(helper.absoluteVec(pixel(BLOCK, 5, 16, 11)));
		ticks(boat, 40);
		ticks(arrow, 40);
		ticks(stand, 40);
		helper.assertTrue(Math.abs(spot(helper, stand).y - 16.0) < 0.01, "an armour stand at " + spot(helper, stand).y);
		helper.assertTrue(Math.abs(spot(helper, boat).y - 16.0) < 0.01, "a boat at " + spot(helper, boat).y);
		helper.assertTrue(Math.abs(boat.getGroundFriction() - 0.6F) < 0.01, "a boat glides by " + boat.getGroundFriction());
		helper.assertTrue(spot(helper, arrow).y > 15.9 && spot(helper, arrow).y < 17.0, "an arrow at " + spot(helper, arrow).y);
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void dugSoulSandSlows(GameTestHelper helper) {
		floor(helper);
		dug(helper, Blocks.SOUL_SAND);
		expectKept(helper, tiny(helper, 8.5, 16, 8.5), 0.4 * ON_STONE, "dug soul sand");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void soulSpeedWorksOnLittleSouls(GameTestHelper helper) {
		floor(helper);
		row(helper, 2, Blocks.STONE);
		row(helper, 5, Blocks.SOUL_SAND);
		ServerPlayer player = tiny(helper, 4.5, 14.0 / 16, 5.5);
		wear(player, EquipmentSlot.FEET, enchanted(helper, new ItemStack(Items.DIAMOND_BOOTS), Enchantments.SOUL_SPEED));
		ticks(player, 3);
		helper.assertValueEqual(player.getAttributeValue(Attributes.MOVEMENT_EFFICIENCY), 1.0, "Soul Speed on little soul sand");
		expectKept(helper, player, ON_STONE, "soul sand with Soul Speed");
		Testing.move(helper, player, pixel(BLOCK, 4.5, 1, 2.5));
		ticks(player, 3);
		helper.assertValueEqual(player.getAttributeValue(Attributes.MOVEMENT_EFFICIENCY), 0.0, "Soul Speed off again on stone");
		helper.succeed();
	}

	/** Drops someone tiny and says how high the bounce took them, in pixels above where they landed. */
	private static double bounce(GameTestHelper helper, double ground, double drop) {
		ServerPlayer player = tiny(helper, 8.5, ground + drop, 8.5);
		player.setOnGround(false);
		boolean up = false;
		double most = 0.0;
		for (int tick = 0; tick < 120; tick++) {
			player.doTick();
			up |= player.getDeltaMovement().y > 0.0;
			if (up) {
				most = Math.max(most, spot(helper, player).y - ground);
			}
		}
		return most;
	}

	@GameTest(structure = EMPTY)
	public static void littleSlimeBouncesAsHighAsRealSlime(GameTestHelper helper) {
		floor(helper);
		// Put down by hand, on the floor under the spot they fall on.
		ServerPlayer builder = tiny(helper, 5.5, 0, 5.5);
		Testing.hold(builder, Items.SLIME_BLOCK, 1);
		Testing.rightClick(builder, Testing.hit(helper, BLOCK.below(), Direction.UP, 8.5, 16, 8.5));
		helper.assertTrue(Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK)).get(8, 0, 8).is(Blocks.SLIME_BLOCK), "no slime placed");
		double high = bounce(helper, 1, 8);
		helper.assertTrue(high > 4 && high < 8.01, "a drop of 8 pixels should bounce most of the way back, not " + high);
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void littleBedsBounce(GameTestHelper helper) {
		floor(helper);
		BlockState foot = Blocks.BED.pick(DyeColor.RED).defaultBlockState().setValue(AbstractBedBlock.FACING, Direction.SOUTH);
		build(helper, new BlockPos(8, 0, 8), foot, new BlockPos(8, 0, 9), foot.setValue(AbstractBedBlock.PART, BedPart.HEAD));
		double high = bounce(helper, 0.5625, 8);
		helper.assertTrue(high > 1.5 && high < 4.0, "a drop of 8 pixels should bounce about a third of the way back, not " + high);
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void dugSlimeThrowsHigher(GameTestHelper helper) {
		floor(helper);
		dug(helper, Blocks.SLIME_BLOCK);
		double high = bounce(helper, 16, 8);
		helper.assertTrue(high > 9, "a big slime block should throw higher than the drop, not " + high);
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void littleHoneyIsSlidDownSlowly(GameTestHelper helper) {
		floor(helper);
		Object[] wall = new Object[24];
		for (int y = 0; y < 12; y++) {
			wall[y * 2] = new BlockPos(9, y, 8);
			wall[y * 2 + 1] = Blocks.HONEY_BLOCK.defaultBlockState();
		}
		build(helper, wall);
		ServerPlayer beside = tiny(helper, 8.75, 10, 8.5);
		ServerPlayer apart = tiny(helper, 6.5, 10, 8.5);
		for (ServerPlayer player : new ServerPlayer[] {beside, apart}) {
			player.setOnGround(false);
			player.setDeltaMovement(0.0, -0.02, 0.0);
			ticks(player, 3);
		}
		helper.assertTrue(beside.getDeltaMovement().y > -0.01, "should slide slowly, not at " + beside.getDeltaMovement().y);
		helper.assertTrue(apart.getDeltaMovement().y < -0.02, "away from it they fall, not at " + apart.getDeltaMovement().y);
		helper.assertFalse(Bounces.isOnHoney(beside), "little honey is not something to climb");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void dugHoneyCanStillBeClimbed(GameTestHelper helper) {
		floor(helper);
		dug(helper, Blocks.HONEY_BLOCK);
		helper.assertTrue(Bounces.isOnHoney(tiny(helper, -0.35, 8, 8.5)), "the side of a dug honey block");
		helper.succeed();
	}

	// Things that hurt

	@GameTest(structure = EMPTY)
	public static void littleMagmaBurnsUnlessSneaking(GameTestHelper helper) {
		floor(helper);
		row(helper, 8, Blocks.MAGMA_BLOCK);
		ServerPlayer walking = hurtable(helper, 4.5, 1, 8.5);
		ServerPlayer sneaking = hurtable(helper, 8.5, 1, 8.5);
		sneaking.setShiftKeyDown(true);
		ServerPlayer frost = hurtable(helper, 12.5, 1, 8.5);
		wear(frost, EquipmentSlot.FEET, enchanted(helper, new ItemStack(Items.DIAMOND_BOOTS), Enchantments.FROST_WALKER));
		for (ServerPlayer player : new ServerPlayer[] {walking, sneaking, frost}) {
			ticks(player, 3);
		}
		helper.assertTrue(walking.getHealth() < walking.getMaxHealth(), "magma should burn");
		helper.assertValueEqual(sneaking.getHealth(), sneaking.getMaxHealth(), "health when sneaking");
		helper.assertValueEqual(frost.getHealth(), frost.getMaxHealth(), "health with Frost Walker");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void dugMagmaBurns(GameTestHelper helper) {
		floor(helper);
		dug(helper, Blocks.MAGMA_BLOCK);
		ServerPlayer player = hurtable(helper, 8.5, 16, 8.5);
		ticks(player, 3);
		helper.assertTrue(player.getHealth() < player.getMaxHealth(), "dug magma should burn");
		helper.succeed();
	}

	private static ItemEntity drop(GameTestHelper helper, ItemStack stack, double x, double y, double z) {
		Vec3 at = helper.absoluteVec(pixel(BLOCK, x, y, z));
		ItemEntity item = new ItemEntity(helper.getLevel(), at.x, at.y, at.z, stack, 0, 0, 0);
		item.setNeverPickUp();
		helper.getLevel().addFreshEntity(item);
		return item;
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleCactusStingsAndEatsTinyThings(GameTestHelper helper) {
		floor(helper);
		build(helper,
			new BlockPos(9, 0, 8), Blocks.SAND.defaultBlockState(), new BlockPos(9, 1, 8), Blocks.CACTUS.defaultBlockState(),
			new BlockPos(8, 0, 8), Blocks.STONE.defaultBlockState());
		helper.assertTrue(Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK)).get(9, 1, 8).is(Blocks.CACTUS), "no cactus");
		ServerPlayer beside = hurtable(helper, 8.75, 1, 8.5);
		ticks(beside, 2);
		helper.assertTrue(beside.getHealth() < beside.getMaxHealth(), "up against a cactus should sting, at " + spot(helper, beside));
		ServerPlayer apart = hurtable(helper, 8.4, 1, 8.5);
		ticks(apart, 2);
		helper.assertValueEqual(apart.getHealth(), apart.getMaxHealth(), "health next to it");

		ItemEntity small = drop(helper, TinyItem.shrink(new ItemStack(Items.STICK)), 9.5, 2.5, 8.5);
		ItemEntity big = drop(helper, new ItemStack(Items.STICK), 9.5, 3, 8.5);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(small.isRemoved(), "the tiny stick is still at " + spot(helper, small)))
			.thenIdle(10)
			.thenExecute(() -> {
				helper.assertFalse(big.isRemoved(), "one little cactus should not eat a big stick");
				big.discard();
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY)
	public static void littleBushesRosesAndFiresHurt(GameTestHelper helper) {
		floor(helper);
		build(helper,
			new BlockPos(2, 0, 8), Blocks.DIRT.defaultBlockState(),
			new BlockPos(2, 1, 8), Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 2),
			new BlockPos(6, 0, 8), Blocks.DIRT.defaultBlockState(), new BlockPos(6, 1, 8), Blocks.WITHER_ROSE.defaultBlockState(),
			new BlockPos(10, 0, 8), Blocks.CAMPFIRE.defaultBlockState());
		ServerPlayer still = hurtable(helper, 2.5, 1, 8.5);
		still.xOld = still.getX();
		still.zOld = still.getZ();
		still.doTick();
		helper.assertValueEqual(still.getHealth(), still.getMaxHealth(), "health standing still in berries");
		still.xOld = still.getX() - 0.005;
		still.doTick();
		helper.assertTrue(still.getHealth() < still.getMaxHealth(), "moving in berries should prick");

		ServerPlayer rose = hurtable(helper, 6.5, 1, 8.5);
		rose.doTick();
		helper.assertTrue(rose.hasEffect(MobEffects.WITHER), "a wither rose should wither");

		ServerPlayer fire = hurtable(helper, 10.5, 7.0 / 16, 8.5);
		fire.doTick();
		helper.assertTrue(fire.getHealth() < fire.getMaxHealth(), "a little campfire should burn, at " + spot(helper, fire));
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void littlePowderSnowSwallowsWithoutLeather(GameTestHelper helper) {
		floor(helper);
		row(helper, 5, Blocks.POWDER_SNOW);
		row(helper, 11, Blocks.POWDER_SNOW);
		ServerPlayer sinking = tiny(helper, 4.5, 1, 5.5);
		ServerPlayer booted = tiny(helper, 4.5, 1, 11.5);
		wear(booted, EquipmentSlot.FEET, new ItemStack(Items.LEATHER_BOOTS));
		ServerPlayer dressed = tiny(helper, 8.5, 1, 5.5);
		wear(dressed, EquipmentSlot.CHEST, new ItemStack(Items.LEATHER_CHESTPLATE));
		ticks(sinking, 20);
		ticks(booted, 20);
		ticks(dressed, 20);
		helper.assertTrue(spot(helper, sinking).y < 0.5, "should sink in, not stay at " + spot(helper, sinking));
		helper.assertTrue(sinking.getTicksFrozen() > 0, "should freeze");
		helper.assertTrue(Math.abs(spot(helper, booted).y - 1) < 0.1, "leather boots stand on it, not at " + spot(helper, booted));
		helper.assertValueEqual(dressed.getTicksFrozen(), 0, "frozen ticks in tiny leather");
		helper.succeed();
	}

	// Little pistons

	private static BlockState lever() {
		return Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR).setValue(LeverBlock.FACING, Direction.EAST);
	}

	private static BlockState piston(Direction way) {
		return Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, way);
	}

	private static void pull(GameTestHelper helper, int x) {
		Testing.rightClick(tiny(helper, x + 0.5, 0, 5.5), Testing.hit(helper, BLOCK, Direction.UP, x + 0.5, 0.2, 8.5));
	}

	/** Pistons only find players that are in the world. */
	private static ServerPlayer rider(GameTestHelper helper, double x, double y, double z) {
		ServerPlayer player = tiny(helper, x, y, z);
		helper.getLevel().addNewPlayer(player);
		return player;
	}

	private static void leave(GameTestHelper helper, ServerPlayer player) {
		helper.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleSlimeOnAPistonLaunches(GameTestHelper helper) {
		floor(helper);
		build(helper,
			new BlockPos(4, 0, 8), lever(), new BlockPos(5, 0, 8), piston(Direction.UP),
			new BlockPos(5, 1, 8), Blocks.SLIME_BLOCK.defaultBlockState());
		ServerPlayer player = rider(helper, 5.5, 2, 8.5);
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> pull(helper, 4))
			.thenWaitUntil(() -> {
				helper.assertTrue(Math.abs(player.getDeltaMovement().y - 1.0 / 16) < 1.0E-6, "not launched, moving " + player.getDeltaMovement());
				helper.assertTrue(spot(helper, player).y >= 3, "not lifted, at " + spot(helper, player));
			})
			.thenExecute(() -> leave(helper, player))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleHoneyOnAPistonCarries(GameTestHelper helper) {
		floor(helper);
		// A pixel off the floor, or the honey would try to take the floor with it.
		build(helper,
			new BlockPos(5, 0, 8), lever(), new BlockPos(5, 1, 8), piston(Direction.EAST),
			new BlockPos(6, 1, 8), Blocks.HONEY_BLOCK.defaultBlockState());
		ServerPlayer player = rider(helper, 6.5, 1 + 15.0 / 16, 8.5);
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> pull(helper, 5))
			.thenWaitUntil(() -> helper.assertTrue(Math.abs(spot(helper, player).x - 7.5) < 0.05, "not carried, at " + spot(helper, player)))
			.thenIdle(10)
			.thenExecute(() -> {
				helper.assertTrue(Math.abs(spot(helper, player).x - 7.5) < 0.05, "carried more than once, to " + spot(helper, player));
				leave(helper, player);
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aWallOfLittlePixelsPushesOnce(GameTestHelper helper) {
		floor(helper);
		// The honey takes the planks beside it along, so two pixels run into them at the same time.
		build(helper,
			new BlockPos(5, 0, 8), lever(), new BlockPos(5, 1, 8), piston(Direction.EAST),
			new BlockPos(6, 1, 8), Blocks.HONEY_BLOCK.defaultBlockState(), new BlockPos(6, 1, 9), Blocks.OAK_PLANKS.defaultBlockState());
		ServerPlayer player = rider(helper, 7.3, 1, 9);
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> pull(helper, 5))
			.thenWaitUntil(() -> helper.assertTrue(spot(helper, player).x > 8, "not pushed, at " + spot(helper, player)))
			.thenIdle(10)
			.thenExecute(() -> {
				helper.assertTrue(spot(helper, player).x < 8.4, "pushed too far, to " + spot(helper, player));
				leave(helper, player);
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littlePistonsDoNotPushThroughWalls(GameTestHelper helper) {
		floor(helper);
		build(helper,
			new BlockPos(5, 0, 8), lever(), new BlockPos(5, 1, 8), piston(Direction.EAST),
			new BlockPos(6, 1, 8), Blocks.OAK_PLANKS.defaultBlockState(), new BlockPos(8, 1, 8), Blocks.STONE.defaultBlockState());
		ServerPlayer player = rider(helper, 7.3, 1, 8.5);
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> pull(helper, 5))
			.thenWaitUntil(() -> helper.assertTrue(spot(helper, player).x > 7.5, "not pushed, at " + spot(helper, player)))
			.thenIdle(10)
			.thenExecute(() -> {
				helper.assertTrue(Math.abs(spot(helper, player).x - 7.7) < 1.0E-3, "should stop at the wall, not at " + spot(helper, player));
				leave(helper, player);
			})
			.thenSucceed();
	}
}
