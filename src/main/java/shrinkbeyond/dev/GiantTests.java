package shrinkbeyond.dev;

import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.LeavesBlock;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.core.Direction;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.WalkAnimationState;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.Rules;
import shrinkbeyond.giant.Plowing;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.giant.Bend;
import shrinkbeyond.giant.Bursting;
import shrinkbeyond.giant.BlackHole;
import shrinkbeyond.interact.Carrying;
import shrinkbeyond.giant.Footprints;
import shrinkbeyond.giant.Frost;
import shrinkbeyond.giant.GiantContent;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.giant.FarSight;
import shrinkbeyond.giant.GlobeMap;
import shrinkbeyond.giant.Orbit;
import shrinkbeyond.giant.Pace;
import shrinkbeyond.giant.SkyBodies;
import shrinkbeyond.giant.Stomping;
import shrinkbeyond.giant.StuckArrows;
import shrinkbeyond.giant.Weightless;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.TinyItem;

/** Run these in a development world with "/test runall". They are not part of the finished mod. */
@GameTestNamespace(ShrinkBeyond.ID)
public class GiantTests {
	private static final String YARD = "shrinkbeyond:yard";
	/** The first height above the ground that is built in every test. */
	private static final int GROUND = 3;
	private static final int MIDDLE = 12;

	/** Ground to stand on, and a player of the given size in the middle of it. */
	private static ServerPlayer giant(GameTestHelper helper, double scale) {
		for (int x = 0; x < 24; x++) {
			for (int z = 0; z < 24; z++) {
				helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
				helper.setBlock(new BlockPos(x, 1, z), Blocks.DIRT);
				helper.setBlock(new BlockPos(x, 2, z), Blocks.GRASS_BLOCK);
			}
		}
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "giant"), false);
		ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		player.connection = new ServerGamePacketListenerImpl(helper.getLevel().getServer(), connection, player, cookie);
		Testing.ready(player);
		player.setGameMode(GameType.SURVIVAL);
		player.setOnGround(true);
		player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(MIDDLE, GROUND, MIDDLE))));
		GiantSize.setScale(player, scale);
		player.refreshDimensions();
		return player;
	}

	/** A little wooden house around a spot, with a roof. */
	private static void house(GameTestHelper helper, int centerX, int centerZ) {
		for (int x = -2; x <= 2; x++) {
			for (int z = -2; z <= 2; z++) {
				for (int y = 0; y < 4; y++) {
					if (y == 3 || Math.abs(x) == 2 || Math.abs(z) == 2) {
						helper.setBlock(new BlockPos(centerX + x, GROUND + y, centerZ + z), y == 3 ? Blocks.OAK_PLANKS : Blocks.COBBLESTONE);
					}
				}
			}
		}
	}

	private static int count(GameTestHelper helper, Block block) {
		int count = 0;
		for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 23, 15, 23)) {
			if (helper.getBlockState(pos).is(block)) {
				count++;
			}
		}
		return count;
	}

	@GameTest(structure = YARD, maxTicks = 100)
	public static void growingInAHouseBreaksIt(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 1.0);
		house(helper, MIDDLE, MIDDLE);
		// A chest on a shelf, which has to survive with everything in it.
		BlockPos shelf = new BlockPos(MIDDLE + 1, GROUND + 1, MIDDLE);
		helper.setBlock(shelf, Blocks.OAK_PLANKS);
		helper.setBlock(shelf.above(), Blocks.CHEST);
		helper.getBlockEntity(shelf.above(), ChestBlockEntity.class).setItem(0, new ItemStack(Items.DIAMOND, 5));

		helper.assertTrue(GiantSize.grow(player), "there should be room to grow");
		while (GiantSize.isChanging(player)) {
			GiantSize.advance(player);
			player.refreshDimensions();
			Stomping.tick(player);
		}
		helper.runAfterDelay(20, () -> {
			helper.assertTrue(count(helper, Blocks.COBBLESTONE) <= 20, "the walls should be down, left: " + count(helper, Blocks.COBBLESTONE));
			helper.assertBlockPresent(Blocks.GRASS_BLOCK, new BlockPos(MIDDLE, GROUND - 1, MIDDLE));
			BlockPos floor = new BlockPos(shelf.getX(), GROUND, shelf.getZ());
			helper.assertBlockPresent(Blocks.CHEST, floor);
			ChestBlockEntity chest = helper.getBlockEntity(floor, ChestBlockEntity.class);
			helper.assertValueEqual(chest.getItem(0).getCount(), 5, "diamonds in the chest");
			helper.succeed();
		});
	}

	/** Piles up dirt over the whole yard, leaving a hole one block wide where the player stands. */
	private static void bury(GameTestHelper helper, int deep) {
		for (BlockPos pos : BlockPos.betweenClosed(0, GROUND, 0, 23, GROUND + deep - 1, 23)) {
			if (pos.getX() != MIDDLE || pos.getZ() != MIDDLE) {
				helper.setBlock(pos, Blocks.DIRT);
			}
		}
	}

	@GameTest(structure = YARD, maxTicks = 100)
	public static void growingInAHoleBurstsOutOfIt(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 1.0);
		bury(helper, 3);
		Vec3 spot = player.position();
		helper.assertTrue(GiantSize.grow(player), "there should be a way up");
		while (GiantSize.isChanging(player)) {
			GiantSize.advance(player);
			player.refreshDimensions();
			Stomping.tick(player);
		}
		helper.assertValueEqual(player.position(), spot, "where they stand");
		helper.assertValueEqual(player.getScale(), 4.0F, "size");
		helper.assertTrue(helper.getLevel().noBlockCollision(player, player.getBoundingBox().deflate(0.01)), "nothing left in the way of their body");
		helper.assertBlockPresent(Blocks.GRASS_BLOCK, new BlockPos(MIDDLE, GROUND - 1, MIDDLE));
		helper.assertBlockPresent(Blocks.DIRT, new BlockPos(1, GROUND + 2, 1));
		int low = 0;
		int high = 0;
		for (int x = 0; x < 24; x++) {
			low += helper.getBlockState(new BlockPos(x, GROUND, MIDDLE)).isAir() ? 1 : 0;
			high += helper.getBlockState(new BlockPos(x, GROUND + 2, MIDDLE)).isAir() ? 1 : 0;
		}
		helper.assertTrue(high > low, "the hole should open up towards the top, " + low + " wide below and " + high + " above");
		helper.succeed();
	}

	@GameTest(structure = YARD, maxTicks = 100)
	public static void growingUnderIceBreaksThroughIt(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 1.0);
		for (BlockPos pos : BlockPos.betweenClosed(0, GROUND, 0, 23, GROUND + 2, 23)) {
			helper.setBlock(pos, pos.getY() == GROUND + 2 ? Blocks.ICE : Blocks.WATER);
		}
		Vec3 spot = player.position();
		helper.assertTrue(GiantSize.grow(player), "the ice should not keep them down");
		while (GiantSize.isChanging(player)) {
			GiantSize.advance(player);
			player.refreshDimensions();
			Stomping.tick(player);
		}
		helper.assertValueEqual(player.position(), spot, "where they stand");
		helper.assertValueEqual(player.getScale(), 4.0F, "size");
		helper.assertTrue(helper.getLevel().noBlockCollision(player, player.getBoundingBox().deflate(0.01)), "nothing left in the way of their body");
		helper.assertBlockPresent(Blocks.ICE, new BlockPos(1, GROUND + 2, 1));
		helper.succeed();
	}

	@GameTest(structure = YARD, skyAccess = true)
	public static void iceDoesNotCarryTheBiggerOnes(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 4.0);
		// A frozen pond, and a bit of ice lying on dry land.
		for (BlockPos pos : BlockPos.betweenClosed(0, GROUND, 0, 23, GROUND + 1, 23)) {
			helper.setBlock(pos, pos.getY() == GROUND + 1 ? Blocks.ICE : Blocks.WATER);
		}
		BlockPos onLand = new BlockPos(MIDDLE + 2, GROUND + 1, MIDDLE);
		helper.setBlock(onLand.below(), Blocks.STONE);
		player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(MIDDLE, GROUND + 2, MIDDLE))));
		Stomping.tick(player);
		helper.assertBlockPresent(Blocks.ICE, new BlockPos(MIDDLE, GROUND + 1, MIDDLE));

		helper.assertTrue(GiantSize.grow(player), "there is room for the second size");
		while (GiantSize.isChanging(player)) {
			GiantSize.advance(player);
			player.refreshDimensions();
			Stomping.tick(player);
		}
		helper.assertBlockPresent(Blocks.WATER, new BlockPos(MIDDLE, GROUND + 1, MIDDLE));
		helper.assertBlockPresent(Blocks.WATER, new BlockPos(MIDDLE - 4, GROUND + 1, MIDDLE - 4));
		helper.assertBlockPresent(Blocks.ICE, onLand);
		helper.assertBlockPresent(Blocks.ICE, new BlockPos(1, GROUND + 1, 1));
		helper.succeed();
	}

	@GameTest(structure = YARD, skyAccess = true)
	public static void waterAndLeavesAreNoRoofForTheBiggest(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 16.0);
		for (BlockPos pos : BlockPos.betweenClosed(0, GROUND, 0, 23, GROUND + 5, 23)) {
			helper.setBlock(pos, Blocks.WATER);
		}
		helper.setBlock(new BlockPos(MIDDLE, GROUND + 8, MIDDLE), Blocks.OAK_LEAVES);
		helper.assertTrue(GiantSize.roomToGrow(player).isPresent(), "standing in a river under a branch is still outside");
		helper.setBlock(new BlockPos(MIDDLE, GROUND + 40, MIDDLE), Blocks.STONE);
		for (BlockPos pos : BlockPos.betweenClosed(MIDDLE, GROUND + 41, MIDDLE, MIDDLE, GROUND + 43, MIDDLE)) {
			helper.setBlock(pos, Blocks.OBSIDIAN);
		}
		helper.assertTrue(GiantSize.roomToGrow(player).isPresent(), "they should come up through rock far overhead");
		finishGrowing(helper, player);
		helper.assertTrue(GiantSize.isColossal(player), "not the biggest");
		for (int up = 40; up <= 43; up++) {
			helper.assertBlockPresent(Blocks.AIR, new BlockPos(MIDDLE, GROUND + up, MIDDLE));
		}
		helper.succeed();
	}

	private static void finishGrowing(GameTestHelper helper, ServerPlayer player) {
		helper.assertTrue(GiantSize.grow(player), "did not grow");
		while (GiantSize.isChanging(player)) {
			GiantSize.advance(player);
			player.refreshDimensions();
		}
	}

	/** Deep in a cave there is no coming up, but nobody has to stay small for that. */
	@GameTest(structure = YARD)
	public static void growingDeepDownBreaksThroughAnything(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 1.0);
		for (BlockPos pos : BlockPos.betweenClosed(0, GROUND, 0, 23, GROUND + 16, 23)) {
			helper.setBlock(pos, Blocks.STONE);
		}
		helper.setBlock(new BlockPos(MIDDLE, GROUND, MIDDLE), Blocks.AIR);
		helper.setBlock(new BlockPos(MIDDLE, GROUND + 1, MIDDLE), Blocks.AIR);
		BlockPos hard = new BlockPos(MIDDLE, GROUND + 4, MIDDLE);
		helper.setBlock(hard, Blocks.OBSIDIAN);
		finishGrowing(helper, player);
		helper.assertBlockPresent(Blocks.AIR, hard);
		helper.assertTrue(Math.abs(GiantSize.scaleOf(player) - GiantSize.BIG) < 0.01, "still " + GiantSize.scaleOf(player));
		helper.assertTrue(helper.getLevel().noBlockCollision(player, player.getBoundingBox().deflate(0.01)), "stuck in the rock");

		// Nobody breaks bedrock.
		GiantSize.setScale(player, 1.0);
		player.refreshDimensions();
		for (BlockPos pos : BlockPos.betweenClosed(MIDDLE - 3, GROUND + 3, MIDDLE - 3, MIDDLE + 3, GROUND + 3, MIDDLE + 3)) {
			helper.setBlock(pos, Blocks.BEDROCK);
		}
		helper.assertFalse(GiantSize.grow(player), "grew through bedrock");
		helper.succeed();
	}

	@GameTest(structure = YARD, skyAccess = true)
	public static void onlyTheDugInBurstOut(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 1.0);
		for (BlockPos pos : BlockPos.betweenClosed(MIDDLE + 1, GROUND, 0, MIDDLE + 3, GROUND + 5, 23)) {
			helper.setBlock(pos, Blocks.STONE);
		}
		helper.assertFalse(Bursting.isBuried(player, 4.0), "a cliff next to them");
		bury(helper, 3);
		helper.assertTrue(Bursting.isBuried(player, 4.0), "a hole");
		bury(helper, 15);
		helper.assertFalse(Bursting.isBuried(player, 4.0), "a shaft far too deep to come out of");
		helper.assertTrue(Bursting.isBuried(player, 16.0), "though not for the next size");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void giantsNeedRoomInTheGroundOnly(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 1.0);
		house(helper, MIDDLE, MIDDLE);
		helper.assertTrue(GiantSize.findRoom(player, 4.0, true).isPresent(), "a house should be no reason not to grow");
		helper.assertTrue(GiantSize.findRoom(player, 4.0, false).isEmpty(), "without stomping the roof is in the way");
		AABB inside = player.getBoundingBox().inflate(2.0, 0.0, 2.0);
		helper.assertFalse(helper.getLevel().noCollision(player, inside), "normal players bump into walls");
		GiantSize.setScale(player, 4.0);
		player.refreshDimensions();
		helper.assertFalse(helper.getLevel().noCollision(player, inside), "the first size still bumps into them");
		GiantSize.setScale(player, 3.0);
		player.refreshDimensions();
		helper.assertTrue(helper.getLevel().noCollision(player, inside), "walls give way to someone growing");
		GiantSize.setScale(player, 16.0);
		player.refreshDimensions();
		helper.assertTrue(helper.getLevel().noCollision(player, inside), "and to the biggest giants");
		helper.assertFalse(helper.getLevel().noCollision(player, inside.move(0.0, -0.5, 0.0)), "but not the ground");

		for (int x = -4; x <= 4; x++) {
			for (int z = -4; z <= 4; z++) {
				for (int y = 3; y <= 10; y++) {
					helper.setBlock(new BlockPos(MIDDLE + x * 2, GROUND + y, MIDDLE + z * 2), Blocks.STONE);
				}
			}
		}
		GiantSize.setScale(player, 1.0);
		player.refreshDimensions();
		helper.assertTrue(GiantSize.findRoom(player, 16.0, true).isEmpty(), "there is no room under stone");
		helper.succeed();
	}

	@GameTest(structure = YARD, maxTicks = 100)
	public static void theFirstSizeLeavesHousesStanding(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 4.0);
		house(helper, MIDDLE + 3, MIDDLE);
		int walls = count(helper, Blocks.COBBLESTONE);
		int roof = count(helper, Blocks.OAK_PLANKS);
		Stomping.tick(player);
		Stomping.step(player, true);
		Stomping.land(player, 4.0);
		helper.runAfterDelay(20, () -> {
			helper.assertValueEqual(count(helper, Blocks.COBBLESTONE), walls, "walls");
			helper.assertValueEqual(count(helper, Blocks.OAK_PLANKS), roof, "roof");
			helper.succeed();
		});
	}

	@GameTest(structure = YARD)
	public static void grownLeavesGiveWayToTheFirstSize(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 4.0);
		BlockPos grown = new BlockPos(MIDDLE, GROUND + 3, MIDDLE);
		BlockPos placed = new BlockPos(MIDDLE + 1, GROUND + 3, MIDDLE);
		BlockPos trunk = new BlockPos(MIDDLE - 1, GROUND + 3, MIDDLE);
		helper.setBlock(grown, Blocks.OAK_LEAVES);
		helper.setBlock(placed, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
		helper.setBlock(trunk, Blocks.OAK_LOG);
		helper.assertTrue(solidFor(helper, player, grown).isEmpty(), "grown leaves should neither stop nor carry a giant");
		helper.assertFalse(solidFor(helper, player, placed).isEmpty(), "placed leaves should stay solid");
		helper.assertFalse(solidFor(helper, player, trunk).isEmpty(), "trunks should stay solid");
		Stomping.tick(player);
		helper.assertBlockPresent(Blocks.AIR, grown);
		helper.assertBlockPresent(Blocks.OAK_LEAVES, placed);
		helper.assertBlockPresent(Blocks.OAK_LOG, trunk);
		helper.succeed();
	}

	private static VoxelShape solidFor(GameTestHelper helper, ServerPlayer player, BlockPos pos) {
		BlockPos at = helper.absolutePos(pos);
		return helper.getLevel().getBlockState(at).getCollisionShape(helper.getLevel(), at, CollisionContext.of(player));
	}

	@GameTest(structure = YARD, skyAccess = true)
	public static void walkingIntoACliffBreaksWhatIsTooTallToStepOnto(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 16.0);
		// A ledge three high next to a cliff eight high, both just ahead.
		for (int x = 8; x <= 16; x++) {
			for (int y = 0; y < (x < 12 ? 3 : 8); y++) {
				helper.setBlock(new BlockPos(x, GROUND + y, MIDDLE + 6), Blocks.STONE);
			}
		}
		ServerPlayer small = giant(helper, 4.0);
		Plowing.shove(small, 0.0, 1.0);
		helper.assertBlockPresent(Blocks.STONE, new BlockPos(MIDDLE, GROUND, MIDDLE + 6));

		Plowing.shove(player, 0.0, 1.0);
		for (int y = 0; y < 8; y++) {
			helper.assertBlockPresent(Blocks.AIR, new BlockPos(MIDDLE + 2, GROUND + y, MIDDLE + 6));
		}
		helper.assertBlockPresent(Blocks.STONE, new BlockPos(9, GROUND + 2, MIDDLE + 6));
		helper.assertBlockPresent(Blocks.GRASS_BLOCK, new BlockPos(MIDDLE + 2, GROUND - 1, MIDDLE + 6));
		helper.succeed();
	}

	@GameTest(structure = YARD, skyAccess = true)
	public static void theBreakLeavesNothingToStepOnto(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 16.0);
		for (BlockPos pos : BlockPos.betweenClosed(0, GROUND, MIDDLE + 6, 23, GROUND + 11, MIDDLE + 11)) {
			helper.setBlock(pos, Blocks.STONE);
		}
		Plowing.shove(player, 0.0, 1.0);
		boolean sloped = false;
		for (int x = 0; x < 24; x++) {
			for (int z = MIDDLE + 6; z <= MIDDLE + 11; z++) {
				int left = 0;
				while (left < 12 && !helper.getBlockState(new BlockPos(x, GROUND + left, z)).isAir()) {
					left++;
				}
				helper.assertTrue(left == 0 || left > player.maxUpStep(), "a step " + left + " high was left at " + x + ", " + z);
				sloped |= left > 0 && left < 12;
			}
		}
		helper.assertTrue(sloped, "the sides should slope back");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void jumpingOnAFieldTramplesItUnderTheFeet(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 4.0);
		for (BlockPos pos : BlockPos.betweenClosed(MIDDLE - 3, GROUND - 1, MIDDLE - 3, MIDDLE + 3, GROUND - 1, MIDDLE + 3)) {
			helper.setBlock(pos, Blocks.FARMLAND);
		}
		Stomping.step(player, true);
		helper.assertValueEqual(count(helper, Blocks.FARMLAND), 49, "walking across a field");
		Stomping.land(player, 2.5);
		for (BlockPos pos : BlockPos.betweenClosed(MIDDLE - 1, GROUND - 1, MIDDLE - 1, MIDDLE + 1, GROUND - 1, MIDDLE + 1)) {
			helper.assertFalse(helper.getBlockState(pos).is(Blocks.FARMLAND), "the field under the feet should be gone at " + pos);
		}
		helper.assertValueEqual(count(helper, Blocks.FARMLAND), 40, "field around the feet");
		helper.succeed();
	}

	@GameTest(structure = YARD, maxTicks = 100)
	public static void lyingDownBreaksTheBed(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 4.0);
		BlockPos foot = new BlockPos(MIDDLE + 3, GROUND, MIDDLE);
		BlockState bed = Blocks.BED.pick(DyeColor.RED).defaultBlockState().setValue(AbstractBedBlock.FACING, Direction.EAST);
		helper.setBlock(foot, bed.setValue(AbstractBedBlock.PART, BedPart.FOOT));
		helper.setBlock(foot.east(), bed.setValue(AbstractBedBlock.PART, BedPart.HEAD));
		Vec3 stood = player.position();
		BlockPos at = helper.absolutePos(foot);
		player.gameMode.useItemOn(
			player, helper.getLevel(), ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false)
		);
		helper.assertTrue(player.isSleeping(), "the giant should be lying down");
		helper.runAfterDelay(25, () -> {
			helper.assertBlockPresent(Blocks.AIR, foot);
			helper.assertBlockPresent(Blocks.AIR, foot.east());
			helper.assertItemEntityPresent(Items.BED.pick(DyeColor.RED), foot.east(), 3.0);
			helper.assertFalse(player.isSleeping(), "the giant should be up again");
			helper.assertTrue(player.position().distanceTo(stood) < 0.1, "back where they stood");
			helper.succeed();
		});
	}

	@GameTest(structure = YARD)
	public static void giantsTakeLongSlowSteps(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 4.0);
		float walked = player.moveDist;
		player.move(MoverType.SELF, new Vec3(1.0, -0.1, 0.0));
		helper.assertTrue(Math.abs(player.moveDist - walked - 0.15F) < 0.01F, "a footstep should be heard once per long step, walked " + (player.moveDist - walked));

		WalkAnimationState legs = new WalkAnimationState();
		((Pace) (Object) legs).shrinkbeyond$setPace(0.5F);
		legs.update(1.0F, 1.0F, 1.0F);
		helper.assertValueEqual(legs.position(), 0.5F, "how far legs at half the pace got");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void walkingLeavesTheGroundAlone(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 4.0);
		Stomping.step(player, true);
		Stomping.step(player, false);
		GiantSize.setScale(player, 16.0);
		player.refreshDimensions();
		Stomping.step(player, true);
		Stomping.step(player, false);
		helper.assertValueEqual(count(helper, Blocks.GRASS_BLOCK), 24 * 24, "grass blocks after walking");
		helper.succeed();
	}

	/** Lifts the player off the ground to the given height, as if for a jump, and lets them come down again. */
	private static void fall(ServerPlayer player, Vec3 ground, double height) {
		player.setOnGround(false);
		player.setPos(ground.add(0.0, height, 0.0));
		Stomping.tick(player);
		player.setOnGround(true);
		player.setPos(ground);
		Stomping.tick(player);
	}

	@GameTest(structure = YARD)
	public static void onlyAJumpLandsHard(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 4.0);
		Vec3 ground = player.position();
		Stomping.tick(player);
		fall(player, ground, 1.0);
		helper.assertValueEqual(count(helper, Blocks.GRASS_BLOCK), 24 * 24, "grass after stepping down a ledge");
		fall(player, ground, 2.8);
		helper.assertTrue(count(helper, Blocks.GRASS_BLOCK) < 24 * 24, "a jump should leave prints");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void giantsTakeLessDamage(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 1.0);
		Zombie zombie = EntityTypes.ZOMBIE.create(helper.getLevel(), EntitySpawnReason.COMMAND);
		DamageSource bite = player.damageSources().mobAttack(zombie);
		helper.assertValueEqual(ForgeHooks.onLivingHurt(player, bite, 8.0F), 8.0F, "a hit on a normal player");

		GiantSize.setScale(player, 4.0);
		helper.assertValueEqual(ForgeHooks.onLivingHurt(player, bite, 8.0F), 2.0F, "the same hit on the first size");
		GiantSize.setScale(player, 16.0);
		helper.assertValueEqual(ForgeHooks.onLivingHurt(player, bite, 8.0F), 0.5F, "and on the biggest");
		helper.assertValueEqual(ForgeHooks.onLivingHurt(player, player.damageSources().lava(), 8.0F), 8.0F, "lava is no one's doing");

		ServerPlayer other = giant(helper, 16.0);
		helper.assertValueEqual(ForgeHooks.onLivingHurt(player, player.damageSources().playerAttack(other), 8.0F), 8.0F, "giants hurt each other");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void footprintsFillUpAgain(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 4.0);
		Stomping.land(player, 2.5);
		int dented = 0;
		for (BlockPos pos : BlockPos.betweenClosed(MIDDLE - 3, GROUND - 1, MIDDLE - 3, MIDDLE + 3, GROUND - 1, MIDDLE + 3)) {
			if (helper.getBlockState(pos).getBlock() instanceof PixelBlock) {
				dented++;
				helper.assertTrue(Pixels.read(helper.getLevel(), helper.absolutePos(pos)).count() < 4096, "a footprint is missing pixels");
			}
		}
		helper.assertTrue(dented > 0, "a landing should leave a footprint");

		Footprints.of(helper.getLevel()).heal(helper.getLevel(), helper.getLevel().getGameTime() + 100000);
		helper.assertValueEqual(count(helper, Blocks.GRASS_BLOCK), 24 * 24, "grass blocks after healing");
		helper.succeed();
	}

	@GameTest(structure = YARD, maxTicks = 100)
	public static void landingMakesACrater(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 16.0);
		house(helper, MIDDLE + 6, MIDDLE);
		Chicken chicken = helper.spawn(EntityTypes.CHICKEN, new BlockPos(MIDDLE - 3, GROUND, MIDDLE));
		Stomping.land(player, 8.0);
		helper.assertFalse(chicken.isAlive(), "the chicken should not have survived that");
		helper.assertBlockPresent(Blocks.AIR, new BlockPos(MIDDLE, GROUND - 1, MIDDLE));
		helper.runAfterDelay(20, () -> {
			helper.assertValueEqual(count(helper, Blocks.OAK_PLANKS) < 12, true, "most of the roof gone");
			helper.succeed();
		});
	}

	@GameTest(structure = YARD, environment = "takensun")
	public static void takingTheSunAndPuttingItBack(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 16.0);
		long before = helper.getLevel().getOverworldClockTime();
		Testing.setTime(helper.getLevel(), 6000);
		player.setXRot(-90.0F);
		SkyBodies.punch(player, true);
		boolean outOfReach = !SkyBodies.isGone(true);
		for (int punch = 0; punch < 3; punch++) {
			SkyBodies.loosen(player, true, player.position().add(0.0, 40.0, 0.0));
		}
		ItemStack sun = player.getInventory().getNonEquipmentItems().stream().filter(stack -> stack.is(GiantContent.SUN_ITEM.get())).findFirst().orElse(ItemStack.EMPTY);
		boolean taken = !sun.isEmpty();
		boolean gone = SkyBodies.isGone(true);
		helper.getLevel().environmentAttributes().invalidateTickCache();
		float light = helper.getLevel().environmentAttributes().getDimensionValue(EnvironmentAttributes.SKY_LIGHT_LEVEL);
		player.setItemInHand(InteractionHand.MAIN_HAND, sun);
		sun.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
		boolean back = !SkyBodies.isGone(true);
		Testing.setTime(helper.getLevel(), before);

		helper.assertTrue(outOfReach, "nobody reaches the sun from the ground");
		helper.assertTrue(taken, "three punches should loosen the sun");
		helper.assertTrue(gone, "the sun should be gone");
		helper.assertTrue(light < 5.0F, "as dark as at night without a sun, not " + light);
		helper.assertTrue(back, "holding it up should put it back");
		helper.succeed();
	}

	// The test server has none of the mod's own worlds, so the trip itself can only be tried in a real game.
	@GameTest(structure = YARD)
	public static void onlyTheBiggestCanLeaveTheWorld(GameTestHelper helper) {
		ServerPlayer huge = giant(helper, 16.0);
		helper.assertFalse(Orbit.canEnter(huge), "the second size has a way to go");
		ServerPlayer colossal = giant(helper, 64.0);
		helper.assertTrue(Orbit.canEnter(colossal), "the biggest giants can grow once more");

		BlockPos pos = helper.absolutePos(new BlockPos(MIDDLE, GROUND, MIDDLE));
		BlockState floor = GiantContent.FLOOR.get().defaultBlockState();
		helper.assertFalse(floor.getCollisionShape(helper.getLevel(), pos, CollisionContext.of(huge)).isEmpty(), "the floor carries whoever walks");
		huge.getAbilities().flying = true;
		helper.assertTrue(floor.getCollisionShape(helper.getLevel(), pos, CollisionContext.of(huge)).isEmpty(), "but not whoever floats");
		helper.assertTrue(floor.getShape(helper.getLevel(), pos).isEmpty(), "and cannot be pointed at");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void theBiggestOnlyBumpWithTheirMiddle(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 64.0);
		helper.assertValueEqual(player.getScale(), 64.0F, "how big the biggest look");
		helper.assertTrue(Math.abs(player.getBbWidth() - 0.6F * 16.0F) < 0.01F, "the body is as wide as the size before, got " + player.getBbWidth());
		helper.assertTrue(Math.abs(player.getBbHeight() - 1.8F * 16.0F) < 0.01F, "and as tall, got " + player.getBbHeight());
		helper.assertTrue(Math.abs(player.getEyeHeight() - 1.62F * 64.0F) < 0.01F, "but the eyes are all the way up, got " + player.getEyeHeight());

		// Houses and everyone in them fit inside a foot.
		house(helper, MIDDLE + 6, MIDDLE);
		Chicken chicken = helper.spawnWithNoFreeWill(EntityTypes.CHICKEN, new BlockPos(MIDDLE - 6, GROUND, MIDDLE));
		int walls = count(helper, Blocks.COBBLESTONE);
		Stomping.tick(player);
		Stomping.step(player, true);
		Stomping.step(player, false);
		Stomping.land(player, 40.0);
		helper.runAfterDelay(20, () -> {
			helper.assertTrue(chicken.isAlive(), "nobody gets hurt under feet that big");
			helper.assertValueEqual(count(helper, Blocks.COBBLESTONE), walls, "walls");
			helper.assertValueEqual(count(helper, Blocks.GRASS_BLOCK), 24 * 24, "grass blocks");
			helper.succeed();
		});
	}

	@GameTest(structure = YARD)
	public static void theBiggestDoNotNoticeSmallAttackers(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 64.0);
		Zombie zombie = EntityTypes.ZOMBIE.create(helper.getLevel(), EntitySpawnReason.COMMAND);
		helper.assertFalse(ForgeHooks.onPlayerAttack(player, player.damageSources().mobAttack(zombie), 8.0F), "a zombie at the ankles of the biggest");
		helper.assertTrue(ForgeHooks.onPlayerAttack(player, player.damageSources().lava(), 8.0F), "lava still burns");
		ServerPlayer huge = giant(helper, 16.0);
		helper.assertTrue(ForgeHooks.onPlayerAttack(player, player.damageSources().playerAttack(huge), 8.0F), "a giant of the size before is noticed");
		helper.assertTrue(ForgeHooks.onPlayerAttack(huge, huge.damageSources().mobAttack(zombie), 8.0F), "and that size still notices zombies");
		helper.succeed();
	}

	@GameTest(structure = YARD, maxTicks = 100)
	public static void aJumpOfTheBiggestLeavesACrater(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 64.0);
		Chicken chicken = helper.spawnWithNoFreeWill(EntityTypes.CHICKEN, new BlockPos(MIDDLE - 8, GROUND, MIDDLE));
		helper.setBlock(new BlockPos(MIDDLE + 2, GROUND - 1, MIDDLE), Blocks.COAL_ORE);
		helper.setBlock(new BlockPos(MIDDLE - 2, GROUND - 1, MIDDLE), Blocks.DEEPSLATE);
		Stomping.land(player, 16.0, true);
		helper.assertFalse(chicken.isAlive(), "the chicken should not have survived that");
		helper.assertBlockPresent(Blocks.AIR, new BlockPos(MIDDLE, GROUND - 1, MIDDLE));
		helper.assertValueEqual(count(helper, Blocks.COAL_ORE) + count(helper, Blocks.DEEPSLATE), 0, "ore and deep stone left hanging");
		helper.assertItemEntityPresent(Items.COAL, new BlockPos(MIDDLE + 2, GROUND - 1, MIDDLE), 4.0);
		helper.assertTrue(count(helper, Blocks.GRASS_BLOCK) < 24 * 24 / 2, "most of the grass should be gone, left: " + count(helper, Blocks.GRASS_BLOCK));
		helper.succeed();
	}

	/** One jump of the biggest giants the way the server sees it: off the ground, up, and down again. */
	private static void jump(ServerPlayer player) {
		Vec3 ground = player.position();
		ForgeHooks.onLivingJump(player);
		player.setOnGround(false);
		player.setPos(ground.add(0.0, 16.0, 0.0));
		Stomping.tick(player);
		player.setPos(ground);
		player.setOnGround(true);
		Stomping.tick(player);
	}

	@GameTest(structure = YARD, maxTicks = 100)
	public static void everyJumpOfTheBiggestDigsDeeper(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 64.0);
		for (BlockPos pos : BlockPos.betweenClosed(0, GROUND, 0, 23, GROUND + 8, 23)) {
			helper.setBlock(pos, Blocks.STONE);
		}
		player.setPos(player.position().add(0.0, 9.0, 0.0));
		Stomping.tick(player);
		int before = count(helper, Blocks.STONE);
		for (int jump = 1; jump <= 3; jump++) {
			jump(player);
			int left = count(helper, Blocks.STONE);
			helper.assertTrue(left < before - 50, "jump " + jump + " should dig deeper, stone before " + before + " and after " + left);
			before = left;
			// They end up at the bottom of what they dug.
			while (helper.getLevel().getBlockState(player.blockPosition().below()).isAir()) {
				player.setPos(player.position().add(0.0, -1.0, 0.0));
			}
			Stomping.tick(player);
		}
		helper.succeed();
	}

	@GameTest(structure = YARD, maxTicks = 100)
	public static void aJumpCountsWithoutTheServerSeeingTheTakeOff(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 64.0);
		Vec3 ground = player.position();
		// Coming down off something high is no jump.
		player.setPos(ground.add(0.0, 16.0, 0.0));
		Stomping.tick(player);
		player.setOnGround(false);
		player.setPos(ground.add(0.0, 8.0, 0.0));
		Stomping.tick(player);
		player.setOnGround(true);
		player.setPos(ground);
		Stomping.tick(player);
		helper.assertValueEqual(count(helper, Blocks.GRASS_BLOCK), 24 * 24, "grass after stepping off something");

		player.setOnGround(false);
		player.setPos(ground.add(0.0, 16.0, 0.0));
		Stomping.tick(player);
		player.setOnGround(true);
		player.setPos(ground);
		Stomping.tick(player);
		helper.assertTrue(count(helper, Blocks.GRASS_BLOCK) < 24 * 24 / 2, "a jump should leave a crater, grass left: " + count(helper, Blocks.GRASS_BLOCK));
		helper.succeed();
	}

	/** How many blocks are missing from the top of the stone at this spot. */
	private static int sunk(GameTestHelper helper, int x, int z, int top) {
		int missing = 0;
		while (missing < top && helper.getBlockState(new BlockPos(x, top - missing, z)).isAir()) {
			missing++;
		}
		return missing;
	}

	@GameTest(structure = YARD, maxTicks = 100)
	public static void theLongerTheFallTheBiggerTheCrater(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 16.0);
		int top = GROUND + 11;
		for (BlockPos pos : BlockPos.betweenClosed(0, GROUND, 0, 23, top, 23)) {
			helper.setBlock(pos, Blocks.STONE);
		}
		Vec3 ground = player.position().add(0.0, 12.0, 0.0);
		player.setPos(ground);
		Stomping.tick(player);

		fall(player, ground, 6.0);
		int jumped = sunk(helper, MIDDLE, MIDDLE, top);
		helper.assertTrue(jumped > 0 && jumped <= 3, "a jump leaves a shallow crater, got " + jumped);
		helper.assertValueEqual(sunk(helper, MIDDLE - 11, MIDDLE, top), 0, "a jump does not reach that far");

		fall(player, ground, 100.0);
		int fell = sunk(helper, MIDDLE, MIDDLE, top);
		helper.assertTrue(fell >= 6, "a long fall goes much deeper, got " + fell);
		helper.assertTrue(sunk(helper, MIDDLE - 11, MIDDLE, top) > 0, "and reaches much further");

		// Dropping to the bottom of it is not another landing.
		int left = count(helper, Blocks.STONE);
		fall(player, ground.add(0.0, -fell, 0.0), fell);
		helper.assertValueEqual(count(helper, Blocks.STONE), left, "stone after sinking into the crater");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void evenTheBiggestCannotFallFarSoftly(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 64.0);
		Vec3 ground = player.position();
		player.setPos(ground.add(0.0, 40.0, 0.0));
		Stomping.tick(player);
		player.setOnGround(false);
		player.setPos(ground.add(0.0, 20.0, 0.0));
		Stomping.tick(player);
		player.setOnGround(true);
		player.setPos(ground);
		Stomping.tick(player);
		helper.assertTrue(count(helper, Blocks.GRASS_BLOCK) < 24 * 24 / 2, "a long fall should leave a crater, grass left: " + count(helper, Blocks.GRASS_BLOCK));
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void arrowsInAGiantStayWhereTheyHit(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 4.0);
		player.yBodyRot = 0.0F;
		// From the front, at the height of their knees.
		Arrow arrow = EntityTypes.ARROW.create(helper.getLevel(), EntitySpawnReason.COMMAND);
		arrow.setPos(player.position().add(0.0, 2.0, 3.0));
		arrow.setDeltaMovement(0.0, 0.0, -2.5);
		player.setArrowCount(2);
		ForgeHooks.onLivingDamage(player, player.damageSources().arrow(arrow, null), 1.0F);

		List<StuckArrows.Spot> spots = StuckArrows.of(player);
		helper.assertValueEqual(spots.size(), 3, "spots, with the two arrows from before");
		helper.assertTrue(spots.get(0) == null && spots.get(1) == null, "nobody knows where those hit");
		StuckArrows.Spot spot = spots.get(2);
		helper.assertTrue(Math.abs(spot.at().y - 0.5) < 0.01, "as high up as the knee of a normal player, got " + spot.at().y);
		helper.assertTrue(spot.at().z < -0.3 && spot.way().z > 0.99, "on the front, flying backwards: " + spot);

		ServerPlayer normal = giant(helper, 1.0);
		ForgeHooks.onLivingDamage(normal, normal.damageSources().arrow(arrow, null), 1.0F);
		helper.assertTrue(StuckArrows.of(normal).isEmpty(), "the game takes care of arrows in normal players");
		helper.succeed();
	}

	/** Drifts for so many ticks looking one way, and returns what happened last that was something. */
	private static BlackHole.Happens drift(BlackHole hole, int from, int to, Vec3 view) {
		BlackHole.Happens last = BlackHole.Happens.NOTHING;
		float yaw = view.z < 0.0 ? 180.0F : 0.0F;
		for (int now = from; now < to; now++) {
			BlackHole.Happens happens = hole.tick(now, view, yaw);
			if (happens != BlackHole.Happens.NOTHING) {
				last = happens;
			}
		}
		return last;
	}

	@GameTest(structure = YARD)
	public static void aBlackHoleFindsWhoeverDrifts(GameTestHelper helper) {
		Vec3 north = new Vec3(0.0, 0.0, -1.0);
		Vec3 south = north.scale(-1.0);
		BlackHole hole = new BlackHole(0);
		helper.assertTrue(drift(hole, 0, BlackHole.LIGHT_AFTER, north) == BlackHole.Happens.NOTHING, "nothing for half a minute");
		helper.assertTrue(hole.tick(BlackHole.LIGHT_AFTER, north, 180.0F) == BlackHole.Happens.LIGHT, "then a light");
		helper.assertTrue(hole.way().z > 0.8 && hole.way().y > 0.4, "behind them and above, got " + hole.way());

		// Never below them, where the planet is, whichever way they look.
		for (Vec3 view : new Vec3[] {new Vec3(0.0, 1.0, 0.0), new Vec3(0.0, 0.87, -0.5), new Vec3(0.0, -0.87, -0.5), new Vec3(0.0, -1.0, 0.0)}) {
			BlackHole other = new BlackHole(0);
			other.tick(BlackHole.LIGHT_AFTER, view, 180.0F);
			helper.assertTrue(other.way().y > 0.4, "above them when looking " + view + ", got " + other.way());
			helper.assertTrue(other.way().dot(view) < 0.5, "and not in view when looking " + view);
		}
		int lit = BlackHole.LIGHT_AFTER + 1;
		helper.assertTrue(drift(hole, lit, lit + 100, north) == BlackHole.Happens.NOTHING, "it waits while they look away");
		helper.assertFalse(hole.isPulling(), "and does not pull yet");
		helper.assertTrue(drift(hole, lit + 100, lit + 100 + BlackHole.SEEN_FOR, south) == BlackHole.Happens.PULL, "turning around does it");
		int pulled = lit + 100 + BlackHole.SEEN_FOR;
		helper.assertTrue(drift(hole, pulled, pulled + BlackHole.PULL_TICKS, north) == BlackHole.Happens.NOTHING, "the pull takes a while");
		helper.assertTrue(drift(hole, pulled + BlackHole.PULL_TICKS, pulled + BlackHole.PULL_TICKS + 20, north) == BlackHole.Happens.SWALLOW, "and then they are gone");

		BlackHole unseen = new BlackHole(0);
		int patient = BlackHole.LIGHT_AFTER + BlackHole.PATIENCE;
		helper.assertTrue(drift(unseen, 0, patient + 1, north) == BlackHole.Happens.PULL, "it gets those who never turn around too");
		helper.succeed();
	}

	@GameTest(structure = YARD, maxTicks = 100)
	public static void terracottaWallsBreakOutsideTheBadlands(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 16.0);
		// A wall with a window, and a bit of it left hanging in the air.
		for (int x = MIDDLE + 3; x <= MIDDLE + 5; x++) {
			helper.setBlock(new BlockPos(x, GROUND, MIDDLE), Blocks.DYED_TERRACOTTA.pick(DyeColor.WHITE));
			helper.setBlock(new BlockPos(x, GROUND + 1, MIDDLE), Blocks.GLASS_PANE);
			helper.setBlock(new BlockPos(x, GROUND + 4, MIDDLE), Blocks.DYED_TERRACOTTA.pick(DyeColor.WHITE));
		}
		Stomping.land(player, 8.0);
		helper.runAfterDelay(30, () -> {
			helper.assertValueEqual(count(helper, Blocks.DYED_TERRACOTTA.pick(DyeColor.WHITE)), 0, "terracotta left of the wall");
			helper.assertValueEqual(count(helper, Blocks.GLASS_PANE), 0, "glass left of the window");
			helper.succeed();
		});
	}

	@GameTest(structure = YARD, maxTicks = 100, skyAccess = true)
	public static void itFreezesWithoutTheSunAndThawsWithIt(GameTestHelper helper) {
		giant(helper, 1.0);
		for (int x = 4; x < 8; x++) {
			helper.setBlock(new BlockPos(x, GROUND - 1, 4), Blocks.WATER);
		}
		ServerLevel level = helper.getLevel();
		boolean rained = level.getServer().getWeatherData().isRaining();
		level.getServer().setWeatherParameters(0, 6000, true, false);
		SkyBodies.receive(true, false, true, true);
		boolean here = SkyBodies.isSnowing(level);
		boolean elsewhere = SkyBodies.isSnowing(level.getServer().getLevel(Level.NETHER));
		for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 23, 0, 23)) {
			Frost.precipitate(level, helper.absolutePos(pos));
		}
		int snow = count(helper, Blocks.SNOW);
		int ice = count(helper, Blocks.ICE);
		SkyBodies.receive(false, false, true, false);
		level.getServer().setWeatherParameters(6000, 0, rained, false);
		helper.assertTrue(here && !elsewhere, "it should snow in the overworld and nowhere else");
		helper.assertTrue(snow > 300, "snow should settle everywhere, got " + snow);
		helper.assertValueEqual(ice, 4, "ice on the water");
		for (int i = 0; i < 40; i++) {
			Frost.thaw(level);
		}
		helper.assertValueEqual(count(helper, Blocks.SNOW) + count(helper, Blocks.ICE), 0, "snow and ice left after the sun came back");
		helper.assertValueEqual(count(helper, Blocks.WATER), 4, "water");
		helper.succeed();
	}

	@GameTest(structure = YARD, environment = "blackhole")
	public static void aBlackHolePutsTheSunAndMoonBack(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 1.0);
		for (int punch = 0; punch < 3; punch++) {
			SkyBodies.loosen(player, false, player.position().add(0.0, 5.0, 0.0));
		}
		boolean taken = SkyBodies.isGone(false) && player.getInventory().getNonEquipmentItems().stream().anyMatch(stack -> stack.is(GiantContent.MOON_ITEM.get()));
		// The test player is not on the list of players, so the item is taken out of their pocket by hand.
		SkyBodies.bringBack(helper.getLevel().getServer());
		helper.assertTrue(taken, "the moon should have been taken");
		helper.assertFalse(SkyBodies.isGone(false), "and back in the sky");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void thingsDriftThroughSpace(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 1.0);
		ItemEntity item = new ItemEntity(helper.getLevel(), player.getX(), player.getY() + 5.0, player.getZ(), new ItemStack(Items.APPLE));
		item.setDeltaMovement(0.3 * 0.98, 0.0, 0.0);
		Weightless.keepGoing(item);
		helper.assertTrue(Math.abs(item.getDeltaMovement().x - 0.3) < 1.0E-9, "nothing slows it down, got " + item.getDeltaMovement().x);
		BlockPos pos = helper.absolutePos(new BlockPos(MIDDLE, GROUND, MIDDLE));
		BlockState floor = GiantContent.FLOOR.get().defaultBlockState();
		helper.assertTrue(floor.getCollisionShape(helper.getLevel(), pos, CollisionContext.of(item)).isEmpty(), "and the floor lets it through");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void theSunAndMoonAreWithinArmsReach(GameTestHelper helper) {
		Vec3 top = new Vec3(0.0, Orbit.FLOOR, 0.0);
		Vec3 eyes = top.add(0.0, 1.62, 0.0);
		for (boolean sun : new boolean[] {true, false}) {
			Vec3 body = Orbit.bodySpot(top, 30.0F, sun);
			Vec3 look = body.subtract(eyes).normalize();
			helper.assertTrue(Orbit.isInReach(eyes, look, body, sun), "a giant standing on the planet should reach it");
			helper.assertFalse(Orbit.isInReach(eyes, look.scale(-1.0), body, sun), "but not with their back turned");
			helper.assertFalse(Orbit.isInReach(eyes.add(0.0, 12.0, 0.0), look, body, sun), "or from far away");
		}
		helper.assertTrue(Orbit.bodyWidth(true) > Orbit.bodyWidth(false), "the sun is bigger than the moon");
		helper.succeed();
	}

	@GameTest(structure = YARD, maxTicks = 200, environment = "sunhome")
	public static void theSunPutDownGoesHome(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 16.0);
		for (int punch = 0; punch < 3; punch++) {
			SkyBodies.loosen(player, true, player.position().add(0.0, 40.0, 0.0));
		}
		ItemStack sun = player.getInventory().getNonEquipmentItems().stream().filter(stack -> stack.is(GiantContent.SUN_ITEM.get())).findFirst().orElse(ItemStack.EMPTY);
		player.setItemInHand(InteractionHand.MAIN_HAND, sun);
		BlockPos ground = helper.absolutePos(new BlockPos(MIDDLE + 2, GROUND - 1, MIDDLE));
		sun.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(ground), Direction.UP, ground, false)));
		helper.assertTrue(player.getMainHandItem().isEmpty(), "it should have left their hand");
		helper.assertTrue(SkyBodies.isGone(true), "and still be on its way");
		helper.assertValueEqual(count(helper, GiantContent.SUN.get()), 0, "blocks of the sun left behind");
		helper.assertValueEqual(count(helper, Blocks.GRASS_BLOCK), 24 * 24, "nothing scorched");
		helper.runAfterDelay(SkyBodies.RISE_TICKS + 5, () -> {
			helper.assertFalse(SkyBodies.isGone(true), "the sun should be back");
			helper.succeed();
		});
	}

	@GameTest(structure = YARD, maxTicks = 200, environment = "moonhome")
	public static void theMoonPutDownGoesHomeToo(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 16.0);
		for (int punch = 0; punch < 3; punch++) {
			SkyBodies.loosen(player, false, player.position().add(0.0, 40.0, 0.0));
		}
		ItemStack moon = player.getInventory().getNonEquipmentItems().stream().filter(stack -> stack.is(GiantContent.MOON_ITEM.get())).findFirst().orElse(ItemStack.EMPTY);
		player.setItemInHand(InteractionHand.MAIN_HAND, moon);
		BlockPos ground = helper.absolutePos(new BlockPos(MIDDLE + 2, GROUND - 1, MIDDLE));
		moon.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(ground), Direction.UP, ground, false)));
		helper.assertTrue(player.getMainHandItem().isEmpty(), "it should have left their hand");
		helper.assertTrue(SkyBodies.isGone(false), "and still be on its way");
		helper.assertValueEqual(count(helper, GiantContent.MOON.get()), 0, "blocks of the moon left behind");
		helper.runAfterDelay(SkyBodies.RISE_TICKS + 5, () -> {
			helper.assertFalse(SkyBodies.isGone(false), "the moon should be back");
			helper.succeed();
		});
	}

	@GameTest(structure = YARD, environment = "left_alone")
	public static void nothingComesLooseWhereGiantsLeaveThingsAlone(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 16.0);
		GameRules rules = helper.getLevel().getGameRules();
		rules.set(Rules.GIANT_STOMPING.get(), false, helper.getLevel().getServer());
		for (int punch = 0; punch < 6; punch++) {
			SkyBodies.loosen(player, true, player.position().add(0.0, 40.0, 0.0));
			SkyBodies.loosen(player, false, player.position().add(0.0, 40.0, 0.0));
		}
		boolean held = !SkyBodies.isGone(true) && !SkyBodies.isGone(false);
		rules.set(Rules.GIANT_STOMPING.get(), true, helper.getLevel().getServer());
		helper.assertTrue(held, "the sky should stay as it is");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void thePlanetShowsWhatWasThere(GameTestHelper helper) {
		// The test world is a desert.
		helper.setBiome(Biomes.PLAINS);
		ServerPlayer player = giant(helper, 64.0);
		double radius = 200.0;
		float[] spot = new float[2];
		for (int[] pixel : new int[][] {{300, 700}, {800, 400}, {520, 510}}) {
			Vec3 offset = GlobeMap.offset(pixel[0], pixel[1], radius);
			double distance = offset.horizontalDistance();
			double angle = distance / radius;
			GlobeMap.project(Math.sin(angle) * offset.x / distance, Math.cos(angle), Math.sin(angle) * offset.z / distance, spot);
			helper.assertTrue(Math.abs(spot[0] * GlobeMap.SIZE - pixel[0] - 0.5) < 0.1 && Math.abs(spot[1] * GlobeMap.SIZE - pixel[1] - 0.5) < 0.1, "back to the same pixel");
		}
		helper.assertTrue(GlobeMap.offset(2, 2, radius) == null, "the corners are not part of the round map");
		GlobeMap.paint(helper.getLevel(), player.position(), radius).thenAccept(packed -> {
			byte[] picture = GlobeMap.unpack(packed);
			int middle = (GlobeMap.SIZE / 2 * GlobeMap.SIZE + GlobeMap.SIZE / 2) * 3;
			int red = picture[middle] & 255;
			int green = picture[middle + 1] & 255;
			int blue = picture[middle + 2] & 255;
			helper.getLevel().getServer().execute(() -> {
				helper.assertTrue(packed.length < 1000000, "the picture has to fit into one message, got " + packed.length);
				helper.assertTrue(green > red && green > blue, "grass in the middle, got " + red + " " + green + " " + blue);
				helper.succeed();
			});
		});
	}

	/** Finishes a mushroom the way the game does after the chewing. */
	private static void eat(ServerPlayer player, Item mushroom) {
		ItemStack stack = new ItemStack(mushroom);
		ForgeEventFactory.onItemUseFinish(player, stack.copy(), 0, stack.finishUsingItem(player.level(), player));
	}

	// The biggest size needs the sky overhead, which tests are usually boxed off from.
	@GameTest(structure = YARD, skyAccess = true)
	public static void mushroomsGoOneSizeUpAndDown(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 1.0);
		eat(player, Items.BROWN_MUSHROOM);
		helper.assertValueEqual(GiantSize.target(player), GiantSize.BIG, "size after a brown mushroom");

		ServerPlayer huge = giant(helper, 16.0);
		eat(huge, Items.BROWN_MUSHROOM);
		helper.assertValueEqual(GiantSize.target(huge), GiantSize.COLOSSAL, "size after a brown mushroom at 16 times");
		GiantSize.setScale(huge, 64.0);
		eat(huge, Items.RED_MUSHROOM);
		helper.assertValueEqual(GiantSize.target(huge), GiantSize.HUGE, "size after a red mushroom at 64 times");
		GiantSize.setScale(huge, 16.0);
		eat(huge, Items.RED_MUSHROOM);
		helper.assertValueEqual(GiantSize.target(huge), GiantSize.BIG, "size after one more red mushroom");
		GiantSize.setScale(huge, 4.0);
		eat(huge, Items.RED_MUSHROOM);
		helper.assertValueEqual(GiantSize.target(huge), 1.0, "size after the last red mushroom");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void giantsCanStillJump(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 4.0);
		double ground = player.getY();
		player.setJumping(true);
		player.aiStep();
		helper.assertTrue(player.getY() > ground + 0.5, "a giant should be able to jump");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void giantsJumpOutOfShallowWater(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 4.0);
		for (int x = MIDDLE - 2; x <= MIDDLE + 2; x++) {
			for (int z = MIDDLE - 2; z <= MIDDLE + 2; z++) {
				helper.setBlock(new BlockPos(x, GROUND, z), Blocks.WATER);
			}
		}
		double ground = player.getY();
		player.baseTick();
		player.setOnGround(true);
		player.setJumping(true);
		player.aiStep();
		helper.assertTrue(player.isInWater(), "the giant should be standing in water");
		helper.assertTrue(player.getY() > ground + 0.5, "a giant should be able to jump out of a puddle");
		helper.succeed();
	}

	private static float exhaustion(ServerPlayer player) {
		return Testing.saved(player).getFloatOr("foodExhaustionLevel", 0.0F);
	}

	@GameTest(structure = YARD)
	public static void giantsGetNoHungrierThanAnyoneElse(GameTestHelper helper) {
		ServerPlayer normal = giant(helper, 1.0);
		ServerPlayer huge = giant(helper, 16.0);
		for (ServerPlayer player : List.of(normal, huge)) {
			player.setSprinting(true);
		}
		// One stride each, and the giant's is four times as long.
		normal.checkMovementStatistics(1.0, 0.0, 0.0);
		huge.checkMovementStatistics(4.0, 0.0, 0.0);
		float usual = exhaustion(normal);
		helper.assertTrue(usual > 0.0F, "running should use hunger");
		helper.assertTrue(Math.abs(exhaustion(huge) - usual) < 0.001F, "a giant's stride should cost the same, got " + exhaustion(huge));
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void brownMushroomsThatCannotWorkStayUneaten(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 1.0);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BROWN_MUSHROOM));
		for (int x = -8; x <= 8; x++) {
			for (int z = -8; z <= 8; z++) {
				helper.setBlock(new BlockPos(MIDDLE + x, GROUND + 3, MIDDLE + z), Blocks.BEDROCK);
			}
		}
		player.startUsingItem(InteractionHand.MAIN_HAND);
		helper.assertFalse(player.isUsingItem(), "someone with no room should not start eating");

		for (int x = -8; x <= 8; x++) {
			for (int z = -8; z <= 8; z++) {
				helper.setBlock(new BlockPos(MIDDLE + x, GROUND + 3, MIDDLE + z), Blocks.AIR);
			}
		}
		player.startUsingItem(InteractionHand.MAIN_HAND);
		helper.assertTrue(player.isUsingItem(), "someone who can grow should");
		helper.succeed();
	}

	@GameTest(structure = YARD, skyAccess = true)
	public static void theNextMushroomGoesDownWhileStillGrowing(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 16.0);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BROWN_MUSHROOM, 2));
		helper.assertTrue(GiantSize.grow(player), "there is room for the biggest size");
		player.startUsingItem(InteractionHand.MAIN_HAND);
		helper.assertTrue(player.isUsingItem(), "holding on to eat should not stop at the biggest size");
		helper.assertTrue(player.getUseItemRemainingTicks() > GiantSize.ticksStillGrowing(player), "it should not be swallowed before the growing is done");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void theGameRuleMakesGiantsHarmless(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 16.0);
		Chicken chicken = helper.spawnWithNoFreeWill(EntityTypes.CHICKEN, new BlockPos(MIDDLE, GROUND, MIDDLE));
		GameRules rules = helper.getLevel().getGameRules();
		rules.set(Rules.GIANT_STOMPING.get(), false, helper.getLevel().getServer());
		Stomping.land(player, 20.0);
		boolean alive = chicken.isAlive();
		boolean whole = helper.getBlockState(new BlockPos(MIDDLE, GROUND - 1, MIDDLE)).is(Blocks.GRASS_BLOCK);
		rules.set(Rules.GIANT_STOMPING.get(), true, helper.getLevel().getServer());
		helper.assertTrue(alive, "nothing should be squashed with the rule off");
		helper.assertTrue(whole, "the ground should stay with the rule off");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void theBendCanBeUndone(GameTestHelper helper) {
		double curve = Bend.curveFor(16.0);
		helper.assertValueEqual(Bend.curveFor(1.0), 0.0, "normal players see a flat world");
		// With their eyes 104 blocks up, the biggest giants see a round horizon, but a gentle one, and the picture of the
		// far land still reaches it just before it is painted again.
		double radius = 1.0 / Bend.curveFor(64.0);
		double angle = Math.acos(radius / (radius + 1.62 * 64.0));
		helper.assertTrue(Math.toDegrees(angle) > 15.0 && Math.toDegrees(angle) < 27.0, "the horizon drops " + Math.toDegrees(angle));
		helper.assertTrue(radius * angle + FarSight.REPAINT < Math.PI * FarSight.FAR_LAND, "the horizon is " + radius * angle + " blocks out");
		for (Vec3 spot : new Vec3[] {new Vec3(0.0, 5.0, 0.0), new Vec3(30.0, 0.0, -40.0), new Vec3(-150.0, 20.0, 90.0)}) {
			helper.assertTrue(Bend.unbend(Bend.bend(spot, curve), curve).distanceTo(spot) < 1.0E-6, "bending and unbending " + spot);
		}
		helper.assertTrue(Bend.bend(new Vec3(100.0, 0.0, 0.0), curve).y < -2.0, "far away ground should be lower");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void aFootprintBreaksIntoWhatItWas(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 4.0);
		for (int x = 0; x < 24; x++) {
			for (int z = 0; z < 24; z++) {
				helper.setBlock(new BlockPos(x, 2, z), Blocks.SAND);
			}
		}
		Stomping.land(player, 2.5);
		BlockPos print = BlockPos.betweenClosedStream(new BlockPos(0, 2, 0), new BlockPos(23, 2, 23))
			.map(BlockPos::immutable)
			.filter(pos -> Pixels.read(helper.getLevel(), helper.absolutePos(pos)).count() < 4096)
			.filter(pos -> !helper.getBlockState(pos).isAir() && !helper.getBlockState(pos).is(Blocks.SAND))
			.findFirst()
			.orElse(null);
		helper.assertTrue(print != null, "a landing should leave a footprint in sand");
		AABB around = new AABB(helper.absolutePos(print)).inflate(1.0);
		helper.getLevel().getEntitiesOfClass(ItemEntity.class, around).forEach(ItemEntity::discard);
		ServerPlayer digger = Testing.survivor(helper, new Vec3(print.getX() + 0.5, 3.0, print.getZ() + 0.5), Items.AIR);
		digger.gameMode.destroyBlock(helper.absolutePos(print));
		var drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, around).stream().map(ItemEntity::getItem).toList();
		helper.assertTrue(drops.size() == 1 && ItemStack.isSameItemSameComponents(drops.get(0), new ItemStack(Items.SAND)), "plain sand, not " + drops);
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void aTinyBuildAGiantFlattensCanBePickedUp(GameTestHelper helper) {
		ServerPlayer player = giant(helper, GiantSize.HUGE);
		BlockPos built = new BlockPos(MIDDLE + 1, GROUND, MIDDLE);
		PixelGrid.Editor editor = PixelGrid.EMPTY.edit();
		editor.set(PixelGrid.index(3, 0, 3), Pixel.built(Blocks.OAK_PLANKS.defaultBlockState()));
		editor.set(PixelGrid.index(5, 0, 3), Pixel.built(Blocks.OAK_PLANKS.defaultBlockState()));
		Pixels.write(helper.getLevel(), helper.absolutePos(built), editor.build());
		Stomping.land(player, 2.5);
		helper.succeedWhen(() -> {
			helper.assertBlockPresent(Blocks.AIR, built);
			int planks = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(built)).inflate(6.0)).stream()
				.map(ItemEntity::getItem)
				.filter(stack -> TinyItem.isTiny(stack) && TinyItem.grow(stack).is(Items.OAK_PLANKS))
				.mapToInt(ItemStack::getCount)
				.sum();
			helper.assertTrue(planks == 2, "two tiny planks, not " + planks);
		});
	}

	@GameTest(structure = YARD)
	public static void aCarriedFriendSitsOnTheShoulderOfAnySize(GameTestHelper helper) {
		ServerPlayer carrier = giant(helper, 1.0);
		ServerPlayer rider = Testing.tiny(helper, new Vec3(MIDDLE, GROUND, MIDDLE), Items.AIR);
		Vec3 usual = shoulder(carrier, rider);
		for (double scale : new double[] {4.0, 16.0, GiantSize.COLOSSAL}) {
			GiantSize.setScale(carrier, scale);
			carrier.refreshDimensions();
			Vec3 seat = shoulder(carrier, rider);
			helper.assertTrue(seat.distanceTo(usual.scale(scale)) < 0.01 * scale, "at " + scale + " they sit at " + seat + ", not " + usual.scale(scale));
		}
		helper.succeed();
	}

	private static Vec3 shoulder(ServerPlayer carrier, ServerPlayer rider) {
		return Carrying.seat(carrier, rider).add(rider.getVehicleAttachmentPoint(carrier)).subtract(carrier.position());
	}
}
