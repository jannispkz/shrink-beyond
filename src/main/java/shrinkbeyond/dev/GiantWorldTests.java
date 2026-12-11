package shrinkbeyond.dev;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.giant.Bend;
import shrinkbeyond.giant.Bursting;
import shrinkbeyond.giant.GiantHand;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.giant.GiantTravel;
import shrinkbeyond.giant.Plowing;
import shrinkbeyond.giant.Stomping;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.Pixels;

/** Where giants go, what they see on the way, and what is left behind them. Not part of the finished mod. */
@GameTestHolder(ShrinkBeyond.ID)
public class GiantWorldTests {
	private static final String YARD = "shrinkbeyond:yard";
	private static final int GROUND = 3;
	private static final int MIDDLE = 12;

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 24; x++) {
			for (int z = 0; z < 24; z++) {
				helper.setBlock(new BlockPos(x, GROUND - 1, z), Blocks.STONE);
			}
		}
	}

	private static ServerPlayer player(GameTestHelper helper, Vec3 at, double scale) {
		ServerPlayer player = Testing.survivor(helper, at, Items.AIR);
		if (scale > 1.0) {
			GiantSize.setScale(player, scale);
			player.refreshDimensions();
		}
		return player;
	}

	/** Blocks set straight into the world, which can be far outside the test area. */
	private static void fill(ServerLevel level, BlockPos from, BlockPos to, Block block) {
		for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
			level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}
	}

	private static void leave(ServerPlayer... players) {
		for (ServerPlayer player : players) {
			player.serverLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
		}
	}

	/** A spot in the Nether that no other test uses. */
	private static BlockPos below(GameTestHelper helper, int away) {
		BlockPos here = helper.absolutePos(BlockPos.ZERO);
		return new BlockPos(here.getX() / 8 + away, 64, here.getZ() / 8);
	}

	/** A survival player who is on the server, and can be sent to other worlds. */
	private static ServerPlayer traveller(GameTestHelper helper, GameType mode, double scale) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(mode);
		Testing.move(helper, player, Vec3.atBottomCenterOf(new BlockPos(2, GROUND, 2)));
		GiantSize.setScale(player, scale);
		player.refreshDimensions();
		return player;
	}

	private static boolean hasRoom(ServerPlayer player) {
		return player.level().noBlockCollision(player, player.getBoundingBox().deflate(0.02));
	}

	@GameTest(template = YARD)
	public static void aGiantOnTheRimGoesThroughTheEndFountain(GameTestHelper helper) {
		floor(helper);
		BlockPos middle = new BlockPos(MIDDLE, GROUND, MIDDLE);
		// The way home as the game builds it: a ring of portal in a rim of bedrock, around a pillar.
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-3, 0, -3), middle.offset(3, 0, 3))) {
			if (pos.closerThan(middle, 3.5)) {
				Block block = pos.closerThan(middle, 2.5) ? Blocks.END_PORTAL : Blocks.BEDROCK;
				helper.getLevel().setBlock(helper.absolutePos(pos), block.defaultBlockState(), Block.UPDATE_CLIENTS);
			}
		}
		for (int up = 0; up < 4; up++) {
			helper.setBlock(middle.above(up), Blocks.BEDROCK);
		}
		ServerPlayer giant = traveller(helper, GameType.SURVIVAL, 4.0);
		BlockPos ring = helper.absolutePos(middle.east(2));
		helper.assertTrue(GiantTravel.fits(helper.getLevel().getBlockState(ring), helper.getLevel(), ring, giant), "a 4x giant fits in it");
		ServerPlayer huge = player(helper, Vec3.atBottomCenterOf(middle.east(6)), 16.0);
		helper.assertTrue(!GiantTravel.fits(helper.getLevel().getBlockState(ring), helper.getLevel(), ring, huge), "a 16x giant does not");

		Level home = giant.level();
		Testing.move(helper, giant, new Vec3(MIDDLE + 2.4, GROUND + 1, MIDDLE + 0.5));
		giant.setOnGround(true);
		for (int tick = 0; tick < 100 && giant.level() == home; tick++) {
			GiantTravel.stepIn(giant);
			giant.baseTick();
		}
		helper.assertTrue(giant.level().dimension() == Level.END, "standing over it takes them");
		helper.getLevel().getServer().getPlayerList().remove(giant);
		helper.succeed();
	}

	@GameTest(template = YARD)
	public static void onlyAWorldWithASkyIsRound(GameTestHelper helper) {
		helper.assertTrue(Bend.curveFor(helper.getLevel(), 16.0) > 0.0, "the overworld curves");
		helper.assertValueEqual(Bend.curveFor(helper.getLevel().getServer().getLevel(Level.NETHER), 16.0), 0.0, "the Nether");
		helper.assertValueEqual(Bend.curveFor(helper.getLevel().getServer().getLevel(Level.END), 64.0), 0.0, "the End");
		helper.succeed();
	}

	@GameTest(template = YARD)
	public static void aimingAtCreaturesFollowsTheBend(GameTestHelper helper) {
		floor(helper);
		ServerPlayer viewer = player(helper, new Vec3(2.5, GROUND, MIDDLE + 0.5), 1.0);
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(20, GROUND, MIDDLE));
		// Far more bent than any giant sees it, so that a few steps make a difference.
		double curve = 1.0 / 60.0;
		Vec3 eye = viewer.getEyePosition();
		Vec3 middle = viewer.position();
		Vec3 seen = Bend.bend(pig.getBoundingBox().getCenter().subtract(middle), curve).add(middle);
		Vec3 view = seen.subtract(eye).normalize();
		helper.assertTrue(pig.getBoundingBox().clip(eye, eye.add(view.scale(40.0))).isEmpty(), "a straight line misses it");
		EntityHitResult hit = Bend.pickEntity(viewer, eye, view, 40.0, middle, curve);
		helper.assertTrue(hit != null && hit.getEntity() == pig, "aiming where it is drawn picks it");
		Vec3 real = pig.getBoundingBox().getCenter().subtract(eye).normalize();
		helper.assertTrue(Bend.pickEntity(viewer, eye, real, 40.0, middle, curve) == null, "aiming above it does not");
		pig.discard();
		helper.succeed();
	}

	@GameTest(template = YARD, batch = "netherPlow", timeoutTicks = 200)
	public static void underARoofAGiantPlowsATunnel(GameTestHelper helper) {
		ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
		BlockPos at = below(helper, 6000);
		fill(nether, at.offset(-24, 0, -24), at.offset(24, 40, 24), Blocks.AIR);
		fill(nether, at.offset(-24, -1, -24), at.offset(24, -1, 24), Blocks.NETHERRACK);
		fill(nether, at.offset(6, 0, -8), at.offset(9, 11, 8), Blocks.NETHERRACK);
		BlockPos high = at.offset(7, 44, 0);
		fill(nether, high, high, Blocks.NETHERRACK);
		ServerPlayer giant = traveller(helper, GameType.SURVIVAL, 1.0);
		giant.teleportTo(nether, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, -90.0F, 0.0F);
		GiantSize.setScale(giant, GiantSize.HUGE);
		giant.refreshDimensions();
		Plowing.shove(giant, 1.0, 0.0);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(nether.getBlockState(at.offset(6, 2, 0)).isAir(), "the wall gives way"))
			.thenIdle(5)
			.thenExecute(() -> {
				helper.assertTrue(nether.getBlockState(high).is(Blocks.NETHERRACK), "what is high above their head stays");
				helper.getLevel().getServer().getPlayerList().remove(giant);
			})
			.thenSucceed();
	}

	@GameTest(template = YARD, batch = "netherRoof")
	public static void arrivingGiantsStayUnderTheNetherRoof(GameTestHelper helper) {
		ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
		BlockPos at = below(helper, 9000);
		fill(nether, new BlockPos(at.getX() - 18, 86, at.getZ() - 18), new BlockPos(at.getX() + 18, 126, at.getZ() + 18), Blocks.NETHERRACK);
		// In adventure mode there is no bursting out.
		ServerPlayer giant = traveller(helper, GameType.ADVENTURE, 4.0);
		helper.getLevel().getServer().getCommands().performPrefixedCommand(
			giant.createCommandSourceStack().withPermission(2),
			"execute in minecraft:the_nether run tp @s " + at.getX() + " 112 " + at.getZ()
		);
		helper.assertTrue(giant.level() == nether, "the command takes them to the Nether");
		helper.assertTrue(giant.getBoundingBox().maxY <= 128.0, "under the roof, not at " + giant.getY());
		helper.assertTrue(hasRoom(giant), "and not in the rock");
		helper.getLevel().getServer().getPlayerList().remove(giant);
		helper.succeed();
	}

	/** A dug block with its top layer gone, as a footprint leaves it. */
	private static void trample(ServerLevel level, BlockPos pos) {
		PixelGrid.Editor edit = Pixels.read(level, pos).edit();
		for (int x = 0; x < PixelGrid.SIZE; x++) {
			for (int z = 0; z < PixelGrid.SIZE; z++) {
				edit.set(PixelGrid.index(x, PixelGrid.SIZE - 1, z), Blocks.AIR.defaultBlockState());
			}
		}
		Pixels.write(level, pos, edit.build());
	}

	@GameTest(template = YARD, batch = "quiet", timeoutTicks = 100)
	public static void cratersTakeTroddenGroundToo(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos top = helper.absolutePos(new BlockPos(MIDDLE, 44, MIDDLE));
		fill(level, top.offset(-10, -4, -10), top.offset(10, 0, 10), Blocks.DIRT);
		trample(level, top);
		trample(level, top.east(2));
		helper.assertTrue(level.getBlockState(top).is(Pixels.BLOCK.get()), "trodden ground is made of pixels");
		ServerPlayer giant = player(helper, new Vec3(MIDDLE + 0.5, 45, MIDDLE + 0.5), 16.0);
		Stomping.land(giant, 8.0);
		helper.startSequence()
			.thenWaitUntil(() -> {
				helper.assertTrue(level.getBlockState(top).isAir() && level.getBlockState(top.below()).isAir(), "the middle is dug out");
				helper.assertTrue(level.getBlockState(top.east(2)).isAir(), "no spike left where a print was");
			})
			.thenSucceed();
	}

	@GameTest(template = YARD)
	public static void giantsBurstOutFromUnderDugGround(GameTestHelper helper) {
		floor(helper);
		for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(MIDDLE - 3, GROUND + 2, MIDDLE - 3), new BlockPos(MIDDLE + 3, GROUND + 2, MIDDLE + 3))) {
			helper.setBlock(pos, Blocks.DIRT);
			trample(helper.getLevel(), helper.absolutePos(pos));
		}
		ServerPlayer buried = player(helper, new Vec3(MIDDLE + 0.5, GROUND, MIDDLE + 0.5), 1.0);
		helper.assertTrue(Bursting.isBuried(buried, 4.0), "dug earth overhead is still earth to come up through");
		helper.succeed();
	}

	@GameTest(template = YARD, batch = "giantRider", timeoutTicks = 100)
	public static void aRiderGoesThroughWithAGiant(GameTestHelper helper) {
		floor(helper);
		ServerPlayer carrier = player(helper, new Vec3(4.5, GROUND, 4.5), 4.0);
		ServerPlayer rider = Testing.tiny(helper, new Vec3(4.5, GROUND, 4.5), Items.AIR);
		helper.getLevel().addNewPlayer(carrier);
		helper.getLevel().addNewPlayer(rider);
		helper.assertTrue(rider.startRiding(carrier, true), "up on the shoulder");
		BlockPos at = below(helper, 12000);
		ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
		// The very thing a portal does with whoever steps into it.
		carrier.changeDimension(new DimensionTransition(nether, new Vec3(at.getX(), 100.0, at.getZ()), Vec3.ZERO, 0.0F, 0.0F, DimensionTransition.DO_NOTHING));
		helper.startSequence()
			.thenWaitUntil(() -> {
				helper.assertTrue(rider.level() == nether, "left behind");
				helper.assertTrue(rider.getVehicle() == carrier, "off the shoulder");
			})
			.thenExecute(() -> leave(rider, carrier))
			.thenSucceed();
	}

	@GameTest(template = YARD)
	public static void growingOnAShoulderStartsOnTheGround(GameTestHelper helper) {
		floor(helper);
		ServerPlayer carrier = player(helper, new Vec3(MIDDLE + 0.5, GROUND, MIDDLE + 0.5), 16.0);
		ServerPlayer rider = player(helper, new Vec3(MIDDLE + 0.5, GROUND, MIDDLE + 0.5), 1.0);
		helper.assertTrue(rider.startRiding(carrier, true), "up on the shoulder");
		carrier.positionRider(rider);
		double ground = carrier.getY();
		helper.assertTrue(rider.getY() > ground + 20.0, "high up");
		helper.assertTrue(GiantSize.grow(rider), "there is room to grow");
		helper.assertTrue(!rider.isPassenger() && rider.getY() < ground + 2.0, "they grow standing on the ground, not at " + (rider.getY() - ground));
		helper.succeed();
	}

	// Open sky: the box around a test area is closed at the top, right where a giant this big has their chest.
	@GameTest(template = YARD, batch = "quiet", skyAccess = true)
	public static void shrinkingOverAHouseStepsClearOfIt(GameTestHelper helper) {
		floor(helper);
		BlockPos corner = new BlockPos(MIDDLE - 2, GROUND, MIDDLE - 2);
		for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(4, 3, 4))) {
			BlockPos in = pos.subtract(corner);
			if (in.getY() == 3 || in.getX() == 0 || in.getX() == 4 || in.getZ() == 0 || in.getZ() == 4) {
				helper.setBlock(pos, Blocks.COBBLESTONE);
			}
		}
		Vec3 over = new Vec3(MIDDLE + 0.5, GROUND, MIDDLE + 0.5);
		ServerPlayer giant = player(helper, over, 64.0);
		GiantSize.shrink(giant);
		for (int tick = 0; tick < 40; tick++) {
			GiantSize.advance(giant);
		}
		giant.refreshDimensions();
		helper.assertValueEqual(giant.getScale(), 16.0F, "size");
		for (int tick = 0; tick < 3; tick++) {
			Stomping.tick(giant);
		}
		helper.assertBlockPresent(Blocks.COBBLESTONE, corner);
		helper.assertBlockPresent(Blocks.COBBLESTONE, corner.offset(2, 3, 2));
		helper.assertTrue(giant.position().distanceTo(helper.absoluteVec(over)) > 5.0, "they stepped aside");
		helper.assertTrue(hasRoom(giant), "into the open");
		helper.succeed();
	}

	// Open sky: the box around a test area is closed at the top, right where a giant this big has their chest.
	@GameTest(template = YARD, batch = "quiet", skyAccess = true)
	public static void shrinkingBesideACliffStaysPut(GameTestHelper helper) {
		floor(helper);
		for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(17, GROUND, 6), new BlockPos(19, GROUND + 11, 18))) {
			helper.setBlock(pos, Blocks.STONE);
		}
		// Their side a hand's width from the rock.
		ServerPlayer giant = player(helper, new Vec3(17.0 - 4.9, GROUND, MIDDLE + 0.5), 64.0);
		Vec3 before = giant.position();
		GiantSize.shrink(giant);
		for (int tick = 0; tick < 40; tick++) {
			GiantSize.advance(giant);
		}
		helper.assertTrue(giant.position().equals(before), "natural rock next to them is nothing to step away from");
		helper.succeed();
	}

	private static boolean isLyingAround(ServerLevel level, BlockPos near, Item item) {
		return !level.getEntitiesOfClass(ItemEntity.class, new AABB(near).inflate(24.0), found -> found.getItem().is(item)).isEmpty();
	}

	@GameTest(template = YARD, batch = "calledOff", timeoutTicks = 100)
	public static void aPunchCalledOffStillLeavesWhatItGot(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		// High up, where a punch as wide as this reaches nobody else.
		BlockPos middle = helper.absolutePos(new BlockPos(MIDDLE, 150, MIDDLE));
		BlockPos high = middle.above(15);
		fill(level, high.offset(-1, 0, -1), high.offset(1, 0, 1), Blocks.STONE);
		ServerPlayer giant = player(helper, new Vec3(MIDDLE + 0.5, 151, MIDDLE + 0.5), 64.0);
		GiantHand.dug(giant, middle, Blocks.STONE.defaultBlockState(), Direction.UP, false);
		helper.assertTrue(level.getBlockState(high).isAir(), "the top of it is gone at once");
		helper.assertTrue(!isLyingAround(level, middle, Items.COBBLESTONE), "and given when the punch is done");
		giant.disconnect();
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(isLyingAround(level, middle, Items.COBBLESTONE), "what they got is left behind"))
			.thenSucceed();
	}

	@GameTest(template = YARD, batch = "stopping")
	public static void whatIsStillFallingIsLeftBeforeSaving(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos stand = helper.absolutePos(new BlockPos(4, 100, MIDDLE));
		fill(level, stand.offset(-6, -1, -8), stand.offset(20, -1, 8), Blocks.STONE);
		BlockPos from = stand.offset(4, 0, -6);
		BlockPos to = from.offset(11, 9, 11);
		fill(level, from, to, Blocks.OAK_PLANKS);
		ServerPlayer giant = player(helper, new Vec3(4.5, 100, MIDDLE + 0.5), 16.0);
		Stomping.tick(giant);
		helper.assertTrue(!level.getBlockState(from).isAir(), "it takes a while to come down");
		Stomping.finishWork();
		for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
			helper.assertTrue(level.getBlockState(pos).isAir(), "all of it is down");
		}
		helper.assertTrue(isLyingAround(level, from, Items.OAK_PLANKS), "and nothing is lost");
		helper.succeed();
	}
}
