package shrinkbeyond.dev;

import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.depth.Journey;
import shrinkbeyond.giant.Bend;
import shrinkbeyond.giant.Bursting;
import shrinkbeyond.giant.GiantHand;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.giant.GiantTravel;
import shrinkbeyond.giant.Plowing;
import shrinkbeyond.giant.Stomping;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.size.TinySize;

/** Where giants go, what they see on the way, and what is left behind them. Not part of the finished mod. */
@GameTestNamespace(ShrinkBeyond.ID)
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
			player.level().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
		}
	}

	/** A spot in the Nether that no other test uses. */
	private static BlockPos below(GameTestHelper helper, int away) {
		BlockPos here = helper.absolutePos(BlockPos.ZERO);
		return new BlockPos(here.getX() / 8 + away, 64, here.getZ() / 8);
	}

	/** A survival player who is on the server, and can be sent to other worlds. */
	private static ServerPlayer traveller(GameTestHelper helper, GameType mode, double scale) {
		ServerPlayer player = Testing.ready(helper.makeMockServerPlayerInLevel());
		player.setGameMode(mode);
		Testing.move(helper, player, Vec3.atBottomCenterOf(new BlockPos(2, GROUND, 2)));
		GiantSize.setScale(player, scale);
		player.refreshDimensions();
		return player;
	}

	private static boolean hasRoom(ServerPlayer player) {
		return player.level().noBlockCollision(player, player.getBoundingBox().deflate(0.02));
	}

	@GameTest(structure = YARD)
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

	@GameTest(structure = YARD)
	public static void onlyAWorldWithASkyIsRound(GameTestHelper helper) {
		helper.assertTrue(Bend.curveFor(helper.getLevel(), 16.0) > 0.0, "the overworld curves");
		helper.assertValueEqual(Bend.curveFor(helper.getLevel().getServer().getLevel(Level.NETHER), 16.0), 0.0, "the Nether");
		helper.assertValueEqual(Bend.curveFor(helper.getLevel().getServer().getLevel(Level.END), 64.0), 0.0, "the End");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void giantsCanBeHitAnywhere(GameTestHelper helper) {
		floor(helper);
		for (double scale : new double[] {4.0, 16.0, 64.0}) {
			ServerPlayer viewer = traveller(helper, GameType.SURVIVAL, scale);
			ServerPlayer friend = traveller(helper, GameType.SURVIVAL, scale);
			Testing.move(helper, friend, new Vec3(2.5 + scale * 1.2, GROUND, 2.5));
			Vec3 eye = viewer.getEyePosition();
			Vec3 view = new Vec3(1.0, 0.0, 0.0);
			EntityHitResult hit = Bend.pickEntity(viewer, eye, view, viewer.entityInteractionRange(), viewer.position(), Bend.curveFor(scale));
			helper.assertTrue(hit != null && hit.getEntity() == friend, "a " + scale + "x giant finds the face of another");
			Vec3 chest = friend.position().add(0.0, scale * 1.2, 0.0);
			Vec3 before = chest.add(-scale, 0.0, 0.0);
			EntityHitResult shot = ProjectileUtil.getEntityHitResult(helper.getLevel(), viewer, before, chest, new AABB(before, chest).inflate(1.0), Entity::isPickable, 0.3F);
			helper.assertTrue(shot != null && shot.getEntity() == friend, "a shot hits the chest of a " + scale + "x giant");
			helper.getLevel().getServer().getPlayerList().remove(viewer);
			helper.getLevel().getServer().getPlayerList().remove(friend);
		}
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void aimingAtCreaturesFollowsTheBend(GameTestHelper helper) {
		floor(helper);
		ServerPlayer viewer = player(helper, new Vec3(2.5, GROUND, MIDDLE + 0.5), 1.0);
		Pig pig = helper.spawnWithNoFreeWill(EntityTypes.PIG, new BlockPos(20, GROUND, MIDDLE));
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

	@GameTest(structure = YARD, environment = "nether_plow", maxTicks = 200)
	public static void underARoofAGiantPlowsATunnel(GameTestHelper helper) {
		ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
		BlockPos at = below(helper, 6000);
		fill(nether, at.offset(-24, 0, -24), at.offset(24, 40, 24), Blocks.AIR);
		fill(nether, at.offset(-24, -1, -24), at.offset(24, -1, 24), Blocks.NETHERRACK);
		fill(nether, at.offset(6, 0, -8), at.offset(9, 11, 8), Blocks.NETHERRACK);
		BlockPos high = at.offset(7, 44, 0);
		fill(nether, high, high, Blocks.NETHERRACK);
		ServerPlayer giant = traveller(helper, GameType.SURVIVAL, 1.0);
		giant.teleportTo(nether, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(), -90.0F, 0.0F, true);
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

	@GameTest(structure = YARD, environment = "nether_roof")
	public static void arrivingGiantsStayUnderTheNetherRoof(GameTestHelper helper) {
		ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
		BlockPos at = below(helper, 9000);
		fill(nether, new BlockPos(at.getX() - 18, 86, at.getZ() - 18), new BlockPos(at.getX() + 18, 126, at.getZ() + 18), Blocks.NETHERRACK);
		fill(nether, new BlockPos(at.getX() - 18, 127, at.getZ() - 18), new BlockPos(at.getX() + 18, 127, at.getZ() + 18), Blocks.BEDROCK);
		// In adventure mode there is no bursting out.
		ServerPlayer giant = traveller(helper, GameType.ADVENTURE, 4.0);
		helper.getLevel().getServer().getCommands().performPrefixedCommand(
			giant.createCommandSourceStack().withPermission(LevelBasedPermissionSet.GAMEMASTER),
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

	@GameTest(structure = YARD, environment = "quiet", maxTicks = 100)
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

	@GameTest(structure = YARD)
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

	@GameTest(structure = YARD, environment = "giant_rider", maxTicks = 100)
	public static void aRiderGoesThroughWithAGiant(GameTestHelper helper) {
		floor(helper);
		ServerPlayer carrier = player(helper, new Vec3(4.5, GROUND, 4.5), 4.0);
		ServerPlayer rider = Testing.tiny(helper, new Vec3(4.5, GROUND, 4.5), Items.AIR);
		helper.getLevel().addNewPlayer(carrier);
		helper.getLevel().addNewPlayer(rider);
		helper.assertTrue(rider.startRiding(carrier, true, true), "up on the shoulder");
		BlockPos at = below(helper, 12000);
		ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
		// The very thing a portal does with whoever steps into it.
		carrier.teleport(new TeleportTransition(nether, new Vec3(at.getX(), 100.0, at.getZ()), Vec3.ZERO, 0.0F, 0.0F, TeleportTransition.DO_NOTHING));
		helper.startSequence()
			.thenWaitUntil(() -> {
				helper.assertTrue(rider.level() == nether, "left behind");
				helper.assertTrue(rider.getVehicle() == carrier, "off the shoulder");
			})
			.thenExecute(() -> leave(rider, carrier))
			.thenSucceed();
	}

	@GameTest(structure = YARD)
	public static void growingOnAShoulderStartsOnTheGround(GameTestHelper helper) {
		floor(helper);
		ServerPlayer carrier = player(helper, new Vec3(MIDDLE + 0.5, GROUND, MIDDLE + 0.5), 16.0);
		ServerPlayer rider = player(helper, new Vec3(MIDDLE + 0.5, GROUND, MIDDLE + 0.5), 1.0);
		helper.assertTrue(rider.startRiding(carrier, true, true), "up on the shoulder");
		carrier.positionRider(rider);
		double ground = carrier.getY();
		helper.assertTrue(rider.getY() > ground + 20.0, "high up");
		helper.assertTrue(GiantSize.grow(rider), "there is room to grow");
		helper.assertTrue(!rider.isPassenger() && rider.getY() < ground + 2.0, "they grow standing on the ground, not at " + (rider.getY() - ground));
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void somebodyTinyOnAShoulderGrowsOnTheGroundToo(GameTestHelper helper) {
		floor(helper);
		ServerPlayer carrier = player(helper, new Vec3(MIDDLE + 0.5, GROUND, MIDDLE + 0.5), 16.0);
		ServerPlayer rider = Testing.tiny(helper, new Vec3(MIDDLE + 0.5, GROUND, MIDDLE + 0.5), Items.AIR);
		helper.assertTrue(rider.startRiding(carrier, true, true), "up on the shoulder");
		carrier.positionRider(rider);
		double ground = carrier.getY();
		helper.assertTrue(rider.getY() > ground + 20.0, "high up");
		helper.assertTrue(TinySize.grow(rider), "there is room to grow");
		helper.assertTrue(!rider.isPassenger() && rider.getY() < ground + 2.0, "they grow standing on the ground, not at " + (rider.getY() - ground));
		helper.succeed();
	}

	/** Or the mushroom would feed them for nothing: it is given back when there is no room. */
	@GameTest(structure = YARD)
	public static void nobodyTinyStartsToGrowOnAShoulderUnderALowCeiling(GameTestHelper helper) {
		floor(helper);
		Vec3 spot = new Vec3(MIDDLE + 0.5, GROUND, MIDDLE + 0.5);
		ServerPlayer carrier = player(helper, spot, 1.0);
		ServerPlayer rider = Testing.tiny(helper, spot, Items.AIR);
		helper.assertTrue(rider.startRiding(carrier, true, true), "up on the shoulder");
		carrier.positionRider(rider);
		helper.assertTrue(Journey.hasRoomToGrow(rider), "room in the open");
		BlockState ceiling = Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
		for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(MIDDLE - 2, GROUND + 1, MIDDLE - 2), new BlockPos(MIDDLE + 2, GROUND + 1, MIDDLE + 2))) {
			helper.setBlock(pos, ceiling);
		}
		helper.assertTrue(Journey.hasRoomToGrow(rider), "a slab should give way");
		for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(MIDDLE - 2, GROUND + 1, MIDDLE - 2), new BlockPos(MIDDLE + 2, GROUND + 1, MIDDLE + 2))) {
			helper.setBlock(pos, Blocks.BEDROCK);
		}
		helper.assertFalse(Journey.hasRoomToGrow(rider), "room under the bedrock");
		helper.assertFalse(TinySize.grow(rider), "grew under the bedrock");
		helper.assertTrue(rider.getVehicle() == carrier && TinySize.isTiny(rider), "still up there and tiny");
		helper.succeed();
	}

	/** A friend would fall down there, also the next time they come back when it was the server that stopped. */
	@GameTest(structure = YARD)
	public static void aGiantAcrossARavineSetsTheirFriendDownBesideIt(GameTestHelper helper) {
		floor(helper);
		for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(MIDDLE - 3, GROUND - 1, 0), new BlockPos(MIDDLE + 3, GROUND - 1, 23))) {
			helper.setBlock(pos, Blocks.AIR);
		}
		for (double size : new double[] {GiantSize.HUGE, GiantSize.COLOSSAL}) {
			ServerPlayer giant = player(helper, new Vec3(MIDDLE + 0.5, GROUND, MIDDLE + 0.5), size);
			for (boolean tiny : new boolean[] {false, true}) {
				ServerPlayer friend = tiny ? Testing.tiny(helper, new Vec3(MIDDLE + 0.5, GROUND, MIDDLE + 0.5), Items.AIR) : player(helper, new Vec3(MIDDLE + 0.5, GROUND, MIDDLE + 0.5), 1.0);
				helper.assertTrue(friend.startRiding(giant, true, true), "up on the shoulder");
				giant.positionRider(friend);
				giant.ejectPassengers();
				helper.assertTrue(friend.getY() == giant.getY(), "set down on the ground, not " + (friend.getY() - giant.getY()) + " from it, by size " + size);
				helper.assertTrue(helper.getLevel().getBlockState(BlockPos.containing(friend.position()).below()).is(Blocks.STONE), "nothing to stand on beside size " + size);
				helper.assertTrue(helper.getLevel().noCollision(friend), "stuck beside size " + size);
			}
		}
		helper.succeed();
	}

	/** The floor of a pool is a floor too, but lava is no place to be put, and nobody likes to get wet either. */
	@GameTest(structure = YARD)
	public static void nobodyIsSetDownInThePoolInFrontOfTheirFriend(GameTestHelper helper) {
		for (Block pool : new Block[] {Blocks.WATER, Blocks.LAVA}) {
			floor(helper);
			for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(MIDDLE - 3, GROUND - 2, MIDDLE - 2), new BlockPos(MIDDLE + 3, GROUND - 2, MIDDLE + 5))) {
				helper.setBlock(pos, Blocks.STONE);
			}
			for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(MIDDLE - 2, GROUND - 1, MIDDLE + 1), new BlockPos(MIDDLE + 2, GROUND - 1, MIDDLE + 4))) {
				helper.setBlock(pos, pool);
			}
			for (double size : new double[] {1.0, GiantSize.HUGE}) {
				// The giant has the middle of the pool between their feet.
				Vec3 spot = new Vec3(MIDDLE + 0.5, GROUND, size > 1.0 ? MIDDLE + 3.0 : MIDDLE + 0.65);
				ServerPlayer carrier = player(helper, spot, size);
				carrier.setYRot(0.0F);
				ServerPlayer rider = size > 1.0 ? player(helper, spot, 1.0) : Testing.tiny(helper, spot, Items.AIR);
				helper.assertTrue(rider.startRiding(carrier, true, true), "up on the shoulder");
				carrier.positionRider(rider);
				carrier.ejectPassengers();
				helper.assertTrue(rider.getY() == carrier.getY(), "in the " + pool + " beside size " + size + ", " + (rider.getY() - carrier.getY()) + " up");
				helper.assertTrue(helper.getLevel().getBlockState(BlockPos.containing(rider.position()).below()).is(Blocks.STONE), "over the " + pool + " beside size " + size);
			}
		}
		helper.succeed();
	}

	/** Magma burns whoever stands on it, also when it is little or was dug into. */
	@GameTest(structure = YARD)
	public static void nobodyTinyIsSetDownOnMagma(GameTestHelper helper) {
		floor(helper);
		BlockPos front = new BlockPos(MIDDLE, GROUND - 1, MIDDLE + 1);
		PixelGrid.Editor editor = Pixels.read(helper.getLevel(), helper.absolutePos(front)).edit();
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				editor.set(PixelGrid.index(x, 15, z), Pixel.built(Blocks.MAGMA_BLOCK.defaultBlockState()));
			}
		}
		Pixels.write(helper.getLevel(), helper.absolutePos(front), editor.build());
		Vec3 spot = new Vec3(MIDDLE + 0.5, GROUND, MIDDLE + 0.65);
		ServerPlayer carrier = player(helper, spot, 1.0);
		carrier.setYRot(0.0F);
		ServerPlayer rider = Testing.tiny(helper, spot, Items.AIR);
		helper.assertTrue(rider.startRiding(carrier, true, true), "up on the shoulder");
		carrier.positionRider(rider);
		carrier.setShiftKeyDown(true);
		Testing.rightClick(carrier, Testing.hit(helper, front, Direction.UP, 8, 16, 8));
		helper.assertTrue(rider.getVehicle() == carrier, "put down on magma");
		carrier.ejectPassengers();
		helper.assertTrue(rider.getZ() < helper.absolutePos(front).getZ(), "climbed down onto magma");
		helper.succeed();
	}

	/** They would stand right in the flame. */
	@GameTest(structure = YARD)
	public static void nobodyTinyIsSetDownOnAFlame(GameTestHelper helper) {
		floor(helper);
		BlockPos front = new BlockPos(MIDDLE, GROUND, MIDDLE + 1);
		Vec3 spot = new Vec3(MIDDLE + 0.5, GROUND, MIDDLE + 0.65);
		ServerPlayer carrier = player(helper, spot, 1.0);
		ServerPlayer rider = Testing.tiny(helper, spot, Items.AIR);
		helper.assertTrue(rider.startRiding(carrier, true, true), "up on the shoulder");
		carrier.positionRider(rider);
		carrier.setShiftKeyDown(true);
		for (boolean burns : new boolean[] {true, false}) {
			helper.setBlock(front, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.LIT, burns));
			Testing.rightClick(carrier, Testing.hit(helper, front, Direction.UP, 8, 6, 8));
			helper.assertTrue(rider.isPassenger() == burns, "on the candle, lit: " + burns);
		}
		helper.succeed();
	}

	/** The inside of a barrel is dry, but its lid is shut. */
	@GameTest(structure = YARD)
	public static void nobodyClimbsDownThroughTheLidOfABarrel(GameTestHelper helper) {
		floor(helper);
		for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(MIDDLE - 2, GROUND - 1, MIDDLE - 2), new BlockPos(MIDDLE + 2, GROUND - 1, MIDDLE + 2))) {
			helper.setBlock(pos, Blocks.BARREL);
			helper.setBlock(pos.above(), Blocks.WATER);
		}
		Vec3 spot = new Vec3(MIDDLE + 0.5, GROUND, MIDDLE + 0.5);
		ServerPlayer carrier = player(helper, spot, 1.0);
		ServerPlayer rider = Testing.tiny(helper, spot, Items.AIR);
		helper.assertTrue(rider.startRiding(carrier, true, true), "up on the shoulder");
		carrier.positionRider(rider);
		carrier.ejectPassengers();
		helper.assertTrue(rider.getY() > carrier.getY() - 0.01, "inside the barrel, " + (rider.getY() - carrier.getY()) + " up");
		helper.succeed();
	}

	/** A giant can carry somebody who carries somebody. */
	@GameTest(structure = YARD)
	public static void theUppermostOfThreeGrowsOnTheGroundToo(GameTestHelper helper) {
		floor(helper);
		Vec3 spot = new Vec3(MIDDLE + 0.5, GROUND, MIDDLE + 0.5);
		ServerPlayer giant = player(helper, spot, GiantSize.HUGE);
		ServerPlayer carrier = player(helper, spot, 1.0);
		ServerPlayer rider = Testing.tiny(helper, spot, Items.AIR);
		helper.assertTrue(rider.startRiding(carrier, true, true) && carrier.startRiding(giant, true, true), "up on the shoulders");
		giant.positionRider(carrier);
		carrier.positionRider(rider);
		helper.assertTrue(rider.getY() > giant.getY() + 20.0, "high up");
		helper.assertTrue(TinySize.grow(rider), "there is room to grow");
		helper.assertTrue(!rider.isPassenger() && rider.getY() < giant.getY() + 2.0, "grows " + (rider.getY() - giant.getY()) + " up");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void aFriendIsNotLetGoOfHighUpAWall(GameTestHelper helper) {
		floor(helper);
		for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(MIDDLE - 1, GROUND, MIDDLE + 7), new BlockPos(MIDDLE + 1, GROUND + 15, MIDDLE + 7))) {
			helper.setBlock(pos, Blocks.STONE);
		}
		Vec3 spot = new Vec3(MIDDLE + 0.5, GROUND, MIDDLE + 0.5);
		ServerPlayer giant = player(helper, spot, GiantSize.HUGE);
		giant.setShiftKeyDown(true);
		ServerPlayer friend = player(helper, spot, 1.0);
		helper.assertTrue(friend.startRiding(giant, true, true), "up on the shoulder");
		giant.positionRider(friend);
		BlockPos wall = new BlockPos(MIDDLE, GROUND + 14, MIDDLE + 7);
		// Nothing below that wall: they stay where they are.
		for (int y = GROUND - 1; y >= 0; y--) {
			for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(MIDDLE - 1, y, MIDDLE + 5), new BlockPos(MIDDLE + 1, y, MIDDLE + 6))) {
				helper.setBlock(pos, Blocks.AIR);
			}
		}
		Testing.rightClick(giant, Testing.hit(helper, wall, Direction.NORTH, 8, 8, 0));
		helper.assertTrue(friend.getVehicle() == giant, "let go of over nothing");
		floor(helper);
		friend.stopRiding();
		helper.assertTrue(friend.startRiding(giant, true, true), "up on the shoulder again");
		giant.positionRider(friend);
		Testing.rightClick(giant, Testing.hit(helper, wall, Direction.NORTH, 8, 8, 0));
		helper.assertTrue(friend.getVehicle() == null, "still up there");
		helper.assertTrue(friend.getY() == giant.getY(), "let go of " + (friend.getY() - giant.getY()) + " blocks up");
		helper.assertTrue(friend.getZ() > giant.getZ() + 5.0, "not at the wall");
		helper.succeed();
	}

	/** The very biggest walk right through walls, and can stop in the middle of one. */
	@GameTest(structure = YARD)
	public static void aFriendGetsOutOfTheWallThatTheBiggestStandIn(GameTestHelper helper) {
		floor(helper);
		for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(MIDDLE - 2, GROUND, MIDDLE - 2), new BlockPos(MIDDLE + 2, GROUND + 4, MIDDLE + 2))) {
			helper.setBlock(pos, Blocks.OAK_PLANKS);
		}
		Vec3 spot = new Vec3(MIDDLE + 0.5, GROUND, MIDDLE + 0.5);
		ServerPlayer giant = player(helper, spot, GiantSize.COLOSSAL);
		ServerPlayer friend = player(helper, spot, 1.0);
		helper.assertTrue(friend.startRiding(giant, true, true), "up on the shoulder");
		giant.positionRider(friend);
		giant.ejectPassengers();
		helper.assertTrue(helper.getLevel().noCollision(friend), "stuck in the wall");
		helper.assertTrue(Math.abs(friend.getY() - giant.getY() - 5.0) < 0.01, "not on top of it but " + (friend.getY() - giant.getY()) + " up");
		helper.succeed();
	}

	/** A server that stops saves everybody before they leave, and lets only every other one go the usual way. */
	@GameTest(structure = YARD)
	public static void whoeverIsChangingWhenTheServerStopsIsSavedAtTheirNewSize(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, new Vec3(4.5, GROUND, 4.5), 1.0);
		ServerPlayer giant = player(helper, new Vec3(MIDDLE + 0.5, GROUND, MIDDLE + 0.5), 1.0);
		TinySize.shrink(player);
		GiantSize.grow(giant);
		helper.assertTrue(TinySize.isChanging(player) && GiantSize.isChanging(giant), "not on their way");
		List<ServerPlayer> everybody = List.of(player, giant);
		everybody.forEach(TinySize::finishChanging);
		everybody.forEach(GiantSize::finishChanging);
		helper.assertTrue(TinySize.isTiny(player) && !TinySize.isChanging(player), "saved at " + TinySize.scaleOf(player));
		helper.assertTrue(GiantSize.scaleOf(giant) == GiantSize.BIG && !GiantSize.isChanging(giant), "saved at " + GiantSize.scaleOf(giant));
		helper.succeed();
	}

	/** Or the mushroom would feed them for nothing, as it is given back when there is no room to grow. */
	@GameTest(structure = YARD)
	public static void nobodyStartsToGrowOnAShoulderWithoutRoomBelow(GameTestHelper helper) {
		floor(helper);
		Vec3 spot = new Vec3(MIDDLE + 0.5, GROUND, MIDDLE + 0.5);
		ServerPlayer giant = player(helper, spot, GiantSize.HUGE);
		ServerPlayer friend = player(helper, spot, 1.0);
		helper.assertTrue(friend.startRiding(giant, true, true), "up on the shoulder");
		giant.positionRider(friend);
		Vec3 seat = friend.position();
		helper.assertTrue(GiantSize.roomToGrow(friend).isPresent(), "no room in the open");
		for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(MIDDLE - 2, GROUND - 1, MIDDLE - 2), new BlockPos(MIDDLE + 2, GROUND + 3, MIDDLE + 2))) {
			boolean inside = Math.abs(pos.getX() - MIDDLE) < 2 && Math.abs(pos.getZ() - MIDDLE) < 2 && pos.getY() >= GROUND && pos.getY() < GROUND + 3;
			helper.setBlock(pos, inside ? Blocks.AIR : Blocks.BEDROCK);
		}
		helper.assertTrue(GiantSize.roomToGrow(friend).isEmpty(), "room inside a little house");
		helper.assertTrue(friend.position().equals(seat), "moved by asking");
		friend.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BROWN_MUSHROOM));
		friend.startUsingItem(InteractionHand.MAIN_HAND);
		helper.assertFalse(friend.isUsingItem(), "started to eat");
		helper.assertFalse(GiantSize.grow(friend), "grew in there");
		helper.assertTrue(friend.getVehicle() == giant, "taken off the shoulder");
		helper.succeed();
	}

	/** Snow in front of a friend leaves too little room on top of it, but they can still grow at the friend's feet. */
	@GameTest(structure = YARD)
	public static void aStepInFrontOfAFriendKeepsNobodyFromGrowing(GameTestHelper helper) {
		floor(helper);
		for (int x = MIDDLE - 2; x <= MIDDLE + 2; x++) {
			for (int z = MIDDLE - 2; z <= MIDDLE + 2; z++) {
				helper.setBlock(new BlockPos(x, GROUND + 2, z), Blocks.STONE);
				if (z > MIDDLE) {
					helper.setBlock(new BlockPos(x, GROUND, z), Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 3));
				}
			}
		}
		Vec3 spot = new Vec3(MIDDLE + 0.5, GROUND, MIDDLE + 0.69);
		ServerPlayer carrier = player(helper, spot, 1.0);
		carrier.setYRot(0.0F);
		ServerPlayer rider = Testing.tiny(helper, spot, Items.AIR);
		helper.assertTrue(rider.startRiding(carrier, true, true), "up on the shoulder");
		carrier.positionRider(rider);
		helper.assertTrue(Journey.hasRoomToGrow(rider), "no room at the feet of their friend");
		helper.assertTrue(TinySize.grow(rider), "did not grow");
		helper.assertTrue(!rider.isPassenger() && Math.abs(rider.getY() - carrier.getY()) < 0.01, "grows " + (rider.getY() - carrier.getY()) + " up");
		helper.succeed();
	}

	// Open sky: the box around a test area is closed at the top, right where a giant this big has their chest.
	@GameTest(structure = YARD, environment = "quiet", skyAccess = true)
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
	@GameTest(structure = YARD, environment = "quiet", skyAccess = true)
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

	@GameTest(structure = YARD, environment = "called_off", maxTicks = 100)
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

	@GameTest(structure = YARD, environment = "stopping")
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
