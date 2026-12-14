package shrinkbeyond.dev;

import net.minecraft.core.component.DataComponents;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.giant.GiantTravel;

/** What giants can reach, and how they get from one place to another. */
@GameTestNamespace(ShrinkBeyond.ID)
public class GiantReachTests {
	private static final String YARD = "shrinkbeyond:yard";
	private static final int GROUND = 3;
	private static final int MIDDLE = 12;

	/** Flat ground, and a survival player of this size on it. */
	private static ServerPlayer giant(GameTestHelper helper, double scale, int x, int z) {
		for (int i = 0; i < 24; i++) {
			for (int j = 0; j < 24; j++) {
				helper.setBlock(new BlockPos(i, GROUND - 1, j), Blocks.STONE);
			}
		}
		ServerPlayer player = Testing.survivor(helper, Vec3.atBottomCenterOf(new BlockPos(x, GROUND, z)), Items.AIR);
		GiantSize.setScale(player, scale);
		player.refreshDimensions();
		return player;
	}

	private static boolean hasRoom(ServerPlayer player) {
		return player.level().noBlockCollision(player, player.getBoundingBox().deflate(0.02));
	}

	@GameTest(structure = YARD)
	public static void standingGiantsHitCreaturesAtTheirFeet(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 16.0, 4, MIDDLE);
		Pig pig = helper.spawnWithNoFreeWill(EntityTypes.PIG, new BlockPos(14, GROUND, MIDDLE));
		float health = pig.getHealth();
		player.connection.handleAttack(new ServerboundAttackPacket(pig.getId()));
		helper.assertTrue(pig.getHealth() < health, "a 16x giant hits a pig standing near them");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void giantSpearsReachTheGround(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 8.0, 4, MIDDLE);
		// As far off for someone that size as three blocks are for anyone else.
		Pig pig = helper.spawnWithNoFreeWill(EntityTypes.PIG, new BlockPos(22, GROUND, MIDDLE));
		Pig close = helper.spawnWithNoFreeWill(EntityTypes.PIG, new BlockPos(6, GROUND, MIDDLE));
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SPEAR));
		player.lookAt(EntityAnchorArgument.Anchor.EYES, pig.getBoundingBox().getCenter());
		player.setYHeadRot(player.getYRot());
		player.getMainHandItem().get(DataComponents.PIERCING_WEAPON).attack(player, EquipmentSlot.MAINHAND);
		helper.assertTrue(pig.getHealth() < pig.getMaxHealth(), "out of reach");
		helper.assertValueEqual(close.getHealth(), close.getMaxHealth(), "one they did not aim at");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void theBiggestGiantsReachTheGround(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 64.0, MIDDLE, MIDDLE);
		BlockPos floor = new BlockPos(MIDDLE + 8, GROUND - 1, MIDDLE);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.TORCH));
		Vec3 top = helper.absoluteVec(Vec3.atBottomCenterOf(floor.above()));
		player.connection.handleUseItemOn(new ServerboundUseItemOnPacket(InteractionHand.MAIN_HAND, new BlockHitResult(top, Direction.UP, helper.absolutePos(floor), false), 0));
		helper.assertBlockPresent(Blocks.TORCH, floor.above());
		Pig pig = helper.spawnWithNoFreeWill(EntityTypes.PIG, new BlockPos(MIDDLE - 8, GROUND, MIDDLE));
		float health = pig.getHealth();
		player.connection.handleAttack(new ServerboundAttackPacket(pig.getId()));
		helper.assertTrue(pig.getHealth() < health, "a 64x giant hits a pig on the ground");
		helper.succeed();
	}

	/** An obsidian frame this big inside, lit with flint and steel the way a player does it. */
	private static void portal(GameTestHelper helper, ServerPlayer player, BlockPos corner, int wide, int high) {
		for (int x = -1; x <= wide; x++) {
			for (int y = -1; y <= high; y++) {
				boolean frame = x < 0 || x == wide || y < 0 || y == high;
				helper.setBlock(corner.offset(x, y, 0), frame ? Blocks.OBSIDIAN : Blocks.AIR);
			}
		}
		Vec3 at = player.position();
		Testing.move(helper, player, Vec3.atBottomCenterOf(corner.offset(0, 0, 2)));
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
		BlockPos below = corner.below();
		Testing.rightClick(player, new BlockHitResult(helper.absoluteVec(Vec3.atBottomCenterOf(corner)), Direction.UP, helper.absolutePos(below), false));
		player.setPos(at);
		helper.assertBlockPresent(Blocks.NETHER_PORTAL, corner);
	}

	/** Stands in the portal for as long as it takes, if it takes them at all. */
	private static void standInPortal(ServerPlayer player, Level from) {
		for (int tick = 0; tick < 100 && player.level() == from; tick++) {
			player.applyEffectsFromBlocks(player.position(), player.position());
			player.baseTick();
		}
	}

	@GameTest(structure = YARD)
	public static void portalsTakeGiantsWhoFit(GameTestHelper helper) {
		ServerPlayer player = Testing.ready(helper.makeMockServerPlayerInLevel());
		for (int x = 0; x < 24; x++) {
			for (int z = 0; z < 24; z++) {
				helper.setBlock(new BlockPos(x, GROUND - 1, z), Blocks.STONE);
			}
		}
		Testing.move(helper, player, Vec3.atBottomCenterOf(new BlockPos(4, GROUND, 4)));
		GiantSize.setScale(player, GiantSize.BIG);
		player.refreshDimensions();
		BlockPos small = new BlockPos(4, GROUND + 1, 8);
		portal(helper, player, small, 2, 3);
		BlockPos big = new BlockPos(12, GROUND + 1, 16);
		portal(helper, player, big, 3, 8);

		Level home = player.level();
		Testing.move(helper, player, new Vec3(small.getX() + 1.0, small.getY(), small.getZ() + 0.5));
		standInPortal(player, home);
		helper.assertTrue(player.level() == home, "a portal too small for them leaves them be");

		player.setPortalCooldown(0);
		Testing.move(helper, player, new Vec3(big.getX() + 1.5, big.getY(), big.getZ() + 0.5));
		standInPortal(player, home);
		helper.assertTrue(player.level().dimension() == Level.NETHER, "a big enough portal takes them to the Nether");
		helper.assertTrue(hasRoom(player), "and they are not stuck in anything there");
		helper.assertValueEqual(player.getScale(), 4.0F, "size");
		helper.getLevel().getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void commandsTakeGiantsBetweenWorlds(GameTestHelper helper) {
		ServerPlayer player = Testing.ready(helper.makeMockServerPlayerInLevel());
		Testing.move(helper, player, Vec3.atBottomCenterOf(new BlockPos(MIDDLE, GROUND, MIDDLE)));
		GiantSize.setScale(player, GiantSize.HUGE);
		player.refreshDimensions();
		ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
		BlockPos spot = BlockPos.containing(player.getX() / 8.0, 40, player.getZ() / 8.0);
		// A solid lump of rock where the command puts them.
		for (BlockPos pos : BlockPos.betweenClosed(spot.offset(-6, -1, -6), spot.offset(6, 30, 6))) {
			nether.setBlock(pos, Blocks.NETHERRACK.defaultBlockState(), Block.UPDATE_CLIENTS);
		}
		helper.getLevel().getServer().getCommands().performPrefixedCommand(
			player.createCommandSourceStack().withPermission(LevelBasedPermissionSet.GAMEMASTER),
			"execute in minecraft:the_nether run tp @s " + spot.getX() + " " + spot.getY() + " " + spot.getZ()
		);
		helper.assertTrue(player.level() == nether, "the command takes them to the Nether");
		helper.assertTrue(hasRoom(player), "and not into the rock");
		helper.getLevel().getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void endPortalsAndGatewaysNeedRoomToo(GameTestHelper helper) {
		ServerPlayer big = giant(helper, 4.0, 4, 4);
		ServerPlayer huge = giant(helper, 16.0, 4, 4);
		BlockPos middle = new BlockPos(MIDDLE, GROUND, MIDDLE);
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-1, 0, -1), middle.offset(1, 0, 1))) {
			helper.getLevel().setBlock(helper.absolutePos(pos), Blocks.END_PORTAL.defaultBlockState(), Block.UPDATE_CLIENTS);
		}
		BlockPos at = helper.absolutePos(middle);
		helper.assertTrue(GiantTravel.fits(helper.getLevel().getBlockState(at), helper.getLevel(), at, big), "a 4x giant fits in an End portal");
		helper.assertTrue(!GiantTravel.fits(helper.getLevel().getBlockState(at), helper.getLevel(), at, huge), "a 16x giant does not");
		helper.assertTrue(!GiantTravel.fits(Blocks.END_GATEWAY.defaultBlockState(), helper.getLevel(), at, big), "nobody that big fits in a gateway");
		helper.succeed();
	}

	/** Throws a pearl from the hand and waits until it has landed. */
	private static ThrownEnderpearl throwPearl(GameTestHelper helper, ServerPlayer player, Vec3 at) {
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.ENDER_PEARL));
		Vec3 way = helper.absoluteVec(at).subtract(player.getEyePosition());
		player.setYRot((float) Math.toDegrees(Math.atan2(-way.x, way.z)));
		player.setXRot((float) Math.toDegrees(-Math.atan2(way.y, way.horizontalDistance())));
		player.gameMode.useItem(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
		return helper.getLevel()
			.getEntitiesOfClass(ThrownEnderpearl.class, player.getBoundingBox().inflate(8.0), pearl -> pearl.getOwner() == player)
			.getFirst();
	}

	@GameTest(structure = YARD, maxTicks = 100)
	public static void pearlsTakeGiantsOnlyWhereTheyFit(GameTestHelper helper) {
		ServerPlayer open = giant(helper, 4.0, 4, 4);
		Vec3 start = open.position();
		ThrownEnderpearl toWall = throwPearl(helper, open, new Vec3(20.0, GROUND + 3, 4.5));
		for (int z = 0; z < 9; z++) {
			for (int y = 0; y < 12; y++) {
				helper.setBlock(new BlockPos(18, GROUND + y, z), Blocks.STONE);
			}
		}

		// A room with a ceiling far too low for them, and a pearl thrown in at its open side.
		ServerPlayer indoors = giant(helper, 4.0, 4, 18);
		Vec3 outside = indoors.position();
		for (int x = 10; x < 22; x++) {
			for (int z = 14; z < 23; z++) {
				helper.setBlock(new BlockPos(x, GROUND + 2, z), Blocks.STONE);
				if (x == 21 || z == 14 || z == 22) {
					helper.setBlock(new BlockPos(x, GROUND, z), Blocks.STONE);
					helper.setBlock(new BlockPos(x, GROUND + 1, z), Blocks.STONE);
				}
			}
		}
		ThrownEnderpearl intoRoom = throwPearl(helper, indoors, new Vec3(20.5, GROUND + 0.5, 18.5));

		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(toWall.isRemoved() && intoRoom.isRemoved(), "the pearls land"))
			.thenExecute(() -> {
				helper.assertTrue(open.position().distanceTo(start) > 5.0, "the pearl at the wall takes them there");
				helper.assertTrue(hasRoom(open), "and not into the wall");
				helper.assertTrue(hasRoom(indoors), "the pearl into the room leaves them with room");
				BlockPos now = helper.relativePos(indoors.blockPosition());
				helper.assertTrue(indoors.position().equals(outside) || now.getX() < 10, "and not in the room, but at " + now);
			})
			.thenSucceed();
	}

	/** How far a move of one block gets someone standing in this. */
	private static double through(GameTestHelper helper, ServerPlayer player, Block block) {
		BlockPos feet = new BlockPos(MIDDLE, GROUND, MIDDLE);
		helper.setBlock(feet.below(), Blocks.GRASS_BLOCK);
		helper.setBlock(feet, block == Blocks.SWEET_BERRY_BUSH ? block.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 3) : block.defaultBlockState());
		Testing.move(helper, player, Vec3.atBottomCenterOf(feet));
		player.applyEffectsFromBlocks(player.position(), player.position());
		double x = player.getX();
		player.move(MoverType.SELF, new Vec3(0.2, 0.0, 0.0));
		return player.getX() - x;
	}

	@GameTest(structure = YARD)
	public static void nothingSmallTrapsAGiant(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 4.0, MIDDLE, MIDDLE);
		ServerPlayer normal = giant(helper, 1.0, MIDDLE, MIDDLE);
		helper.assertTrue(through(helper, normal, Blocks.COBWEB) < 0.15, "a cobweb holds a normal player");
		for (Block trap : new Block[] {Blocks.COBWEB, Blocks.SWEET_BERRY_BUSH, Blocks.WITHER_ROSE, Blocks.POWDER_SNOW}) {
			float health = player.getHealth();
			helper.assertTrue(through(helper, player, trap) > 0.19, "a giant walks on through " + trap.getName().getString());
			for (int tick = 0; tick < 5; tick++) {
				player.xOld = player.getX() - 0.1;
				player.move(MoverType.SELF, Vec3.ZERO);
				player.baseTick();
				player.aiStep();
			}
			helper.assertTrue(player.getHealth() >= health, "unhurt by " + trap.getName().getString());
			helper.assertTrue(!player.hasEffect(MobEffects.WITHER), "not withering");
			helper.assertValueEqual(player.getTicksFrozen(), 0, "frozen");
		}
		helper.succeed();
	}

	/** How far one tick of gliding level goes. */
	private static double glide(ServerPlayer player) {
		player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
		player.setPos(player.position().add(0.0, 40.0, 0.0));
		player.setOnGround(false);
		player.setYRot(0.0F);
		player.setXRot(0.0F);
		player.startFallFlying();
		player.setDeltaMovement(new Vec3(0.0, 0.0, 1.0));
		Vec3 from = player.position();
		player.travel(Vec3.ZERO);
		return player.getZ() - from.z;
	}

	/** How far one tick of climbing a vine gets, once under way. */
	private static double climb(GameTestHelper helper, ServerPlayer player) {
		BlockPos feet = new BlockPos(MIDDLE, GROUND, MIDDLE);
		for (int y = 0; y < 8; y++) {
			helper.getLevel().setBlock(helper.absolutePos(feet.above(y)), Blocks.TWISTING_VINES_PLANT.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}
		Testing.move(helper, player, Vec3.atBottomCenterOf(feet));
		player.setDeltaMovement(Vec3.ZERO);
		player.setJumping(true);
		player.travel(Vec3.ZERO);
		double y = player.getY();
		player.travel(Vec3.ZERO);
		player.setJumping(false);
		return player.getY() - y;
	}

	private static double levitate(GameTestHelper helper, ServerPlayer player) {
		Testing.move(helper, player, new Vec3(4.5, GROUND + 1, 4.5));
		player.setDeltaMovement(Vec3.ZERO);
		player.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 200));
		for (int tick = 0; tick < 20; tick++) {
			player.travel(Vec3.ZERO);
		}
		player.removeEffect(MobEffects.LEVITATION);
		return player.getDeltaMovement().y;
	}

	@GameTest(structure = YARD)
	public static void giantsGlideClimbAndFloatAtTheirOwnPace(GameTestHelper helper) {
		ServerPlayer normal = giant(helper, 1.0, MIDDLE, MIDDLE);
		ServerPlayer player = giant(helper, 4.0, MIDDLE, MIDDLE);
		double pace = GiantSize.pace(player);

		double climbs = climb(helper, player) / climb(helper, normal);
		helper.assertTrue(Math.abs(climbs - pace) < 0.2, "climbing " + climbs + " times as fast");
		double floats = levitate(helper, player) / levitate(helper, normal);
		helper.assertTrue(Math.abs(floats - pace) < 0.1, "floating " + floats + " times as fast");
		double glides = glide(player) / glide(normal);
		helper.assertTrue(Math.abs(glides - pace) < 0.05, "gliding " + glides + " times as fast");
		helper.succeed();
	}

	@GameTest(structure = YARD, maxTicks = 200)
	public static void experienceFliesToGiants(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 16.0, 6, MIDDLE);
		helper.getLevel().addNewPlayer(player);
		Vec3 at = helper.absoluteVec(new Vec3(17.5, GROUND, MIDDLE + 0.5));
		ExperienceOrb orb = new ExperienceOrb(helper.getLevel(), at.x, at.y, at.z, 5);
		orb.setDeltaMovement(Vec3.ZERO);
		helper.getLevel().addFreshEntity(orb);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(player.getBoundingBox().inflate(1.0, 0.5, 1.0).intersects(orb.getBoundingBox()), "the orb comes to the giant"))
			.thenExecute(() -> helper.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED))
			.thenSucceed();
	}
}
