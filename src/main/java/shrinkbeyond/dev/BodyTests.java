package shrinkbeyond.dev;

import shrinkbeyond.interact.Touching;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Block;
import static shrinkbeyond.dev.Testing.EMPTY;
import static shrinkbeyond.dev.Testing.pixel;

import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.gametest.GameTestHolder;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.interact.Webs;
import shrinkbeyond.size.TinySize;

/** Carrying, cobwebs, slime, honey, pistons and the things a tiny body works. */
@GameTestHolder(ShrinkBeyond.ID)
public class BodyTests {
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 5; x++) {
			for (int z = 0; z < 5; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	private static ServerPlayer big(GameTestHelper helper, Vec3 at) {
		return Testing.survivor(helper, at, Items.AIR);
	}

	private static ServerPlayer tiny(GameTestHelper helper, Vec3 at) {
		return Testing.tiny(helper, at, Items.AIR);
	}

	/** How high someone is above the floor of the test area, in blocks. */
	private static double height(GameTestHelper helper, Entity entity) {
		return entity.getY() - helper.absoluteVec(new Vec3(0.0, 2.0, 0.0)).y;
	}

	private static boolean wasToldAboutRiders(ServerPlayer player) {
		EmbeddedChannel channel = (EmbeddedChannel) player.connection.getConnection().channel();
		boolean told = channel.outboundMessages().stream().anyMatch(message -> message instanceof ClientboundSetPassengersPacket);
		channel.outboundMessages().clear();
		return told;
	}

	private static void pickUp(GameTestHelper helper, ServerPlayer carrier, ServerPlayer rider) {
		carrier.interactOn(rider, InteractionHand.MAIN_HAND);
		helper.assertTrue(rider.getVehicle() == carrier, "an empty hand should pick someone tiny up");
	}

	@GameTest(template = EMPTY)
	public static void carryingOnTheShoulder(GameTestHelper helper) {
		floor(helper);
		ServerPlayer carrier = big(helper, new Vec3(2.5, 2, 2.5));
		ServerPlayer rider = tiny(helper, new Vec3(2.5, 2, 3.2));
		pickUp(helper, carrier, rider);
		helper.assertTrue(wasToldAboutRiders(carrier), "the carrier has to hear about their rider");

		carrier.positionRider(rider);
		double up = rider.getY() - carrier.getY();
		helper.assertTrue(up > 1.3 && up < 1.45, "the rider should sit on the shoulder, not " + up + " up");
		helper.assertTrue(carrier.getBoundingBox().inflate(0, 1, 0).intersects(rider.getBoundingBox()), "and stay inside the carrier's width");
		helper.assertFalse(rider.isInWall(), "the shoulder is not a wall");

		helper.assertTrue(ForgeEventFactory.onLivingFall(rider, 3.0F, 1.0F).isCanceled(), "the carrier's falls must not hurt the rider");

		rider.setShiftKeyDown(true);
		rider.rideTick();
		helper.assertFalse(rider.isPassenger(), "sneaking hops off");
		helper.assertTrue(Math.abs(height(helper, rider)) < 1.0E-4, "down on the floor, not " + height(helper, rider) + " up");
		helper.assertTrue(rider.distanceTo(carrier) < 1.0F, "next to the carrier");
		helper.assertTrue(wasToldAboutRiders(carrier), "the carrier has to hear that they are gone");

		// The game lets go of the key when it takes them off.
		rider.setShiftKeyDown(true);
		carrier.interactOn(rider, InteractionHand.MAIN_HAND);
		helper.assertFalse(rider.isPassenger(), "someone sneaking is left alone");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void puttingARiderDown(GameTestHelper helper) {
		floor(helper);
		ServerPlayer carrier = big(helper, new Vec3(2.5, 2, 2.5));
		ServerPlayer rider = tiny(helper, new Vec3(2.5, 2, 3.2));
		pickUp(helper, carrier, rider);
		BlockPos ground = new BlockPos(3, 1, 3);
		Testing.rightClick(carrier, Testing.hit(helper, ground, Direction.UP, 4, 16, 4));
		helper.assertTrue(rider.getVehicle() == carrier, "without sneaking nothing happens");
		carrier.setShiftKeyDown(true);
		Testing.rightClick(carrier, Testing.hit(helper, ground, Direction.UP, 4, 16, 4));
		helper.assertFalse(rider.isPassenger(), "sneak clicking puts them down");
		helper.assertTrue(rider.position().distanceTo(helper.absoluteVec(pixel(ground, 4, 16, 4))) < 1.0E-4, "on the spot that was clicked");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void whoCannotBeCarried(GameTestHelper helper) {
		floor(helper);
		ServerPlayer carrier = big(helper, new Vec3(2.5, 2, 2.5));
		ServerPlayer speck = tiny(helper, new Vec3(2.5, 2, 3.2));
		TinySize.setScale(speck, TinySize.SPECK_SCALE);
		speck.refreshDimensions();
		carrier.interactOn(speck, InteractionHand.MAIN_HAND);
		helper.assertFalse(speck.isPassenger(), "specks cannot be carried");

		ServerPlayer rider = tiny(helper, new Vec3(2.5, 2, 3.2));
		carrier.setItemInHand(InteractionHand.MAIN_HAND, Items.STICK.getDefaultInstance());
		carrier.interactOn(rider, InteractionHand.MAIN_HAND);
		helper.assertFalse(rider.isPassenger(), "only with an empty hand");
		carrier.setItemInHand(InteractionHand.MAIN_HAND, Items.AIR.getDefaultInstance());
		pickUp(helper, carrier, rider);

		TinySize.setScale(carrier, TinySize.TINY_SCALE);
		rider.doTick();
		helper.assertFalse(rider.isPassenger(), "a carrier who shrinks drops them");

		TinySize.setScale(carrier, 1.0);
		pickUp(helper, carrier, rider);
		ForgeEventFactory.firePlayerLoggedOut(carrier);
		helper.assertFalse(rider.isPassenger(), "leaving lets go first");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void cobwebsHoldUntilSomeoneHelps(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.COBWEB);
		ServerPlayer player = tiny(helper, pixel(BLOCK, 8, 0, 4));
		Vec3 start = player.position();
		walk(player, 40);
		helper.assertTrue(player.position().distanceTo(start) < 0.03, "stuck, but moved " + player.position().distanceTo(start));
		helper.assertTrue(Webs.isStuck(player), "should know it is stuck");

		ServerPlayer friend = big(helper, new Vec3(2.5, 2, 1.0));
		friend.interactOn(player, InteractionHand.MAIN_HAND);
		helper.assertFalse(player.isPassenger(), "the first click frees, it does not pick up");
		helper.assertFalse(Webs.isStuck(player), "freed");
		start = player.position();
		walk(player, 40);
		helper.assertTrue(player.getZ() - start.z > 0.3, "walking out, but only moved " + (player.getZ() - start.z));
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void clickingTheWebFreesWhoIsInIt(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.COBWEB);
		ServerPlayer player = tiny(helper, pixel(BLOCK, 8, 0, 8));
		helper.getLevel().addNewPlayer(player);
		ServerPlayer friend = big(helper, new Vec3(2.5, 2, 1.0));
		Testing.rightClick(friend, Testing.hit(helper, BLOCK, Direction.NORTH, 8, 8, 0));
		boolean freed = !Webs.isStuck(player);
		helper.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
		helper.assertTrue(freed, "clicking the web should free them");
		helper.succeed();
	}

	/** Holds the forward key, facing south. */
	private static void walk(ServerPlayer player, int ticks) {
		for (int i = 0; i < ticks; i++) {
			player.zza = 1.0F;
			player.doTick();
		}
	}

	@GameTest(template = EMPTY)
	public static void slimeBouncesHigher(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK.below(), Blocks.SLIME_BLOCK);
		// Dropped from about a jump up, holding the jump button the whole time.
		ServerPlayer player = tiny(helper, pixel(BLOCK, 8, 1.2, 8));
		player.setOnGround(false);
		player.setJumping(true);
		double highest = 0;
		for (int i = 0; i < 200; i++) {
			player.doTick();
			highest = Math.max(highest, height(helper, player));
		}
		helper.assertTrue(highest > 0.9 && highest < 1.6, "should bounce about a block high, not " + highest);

		float fall = ForgeEventFactory.onLivingFall(player, 1.2F, 1.0F).getDistance();
		helper.assertTrue(fall > 5.0F, "without a bounce reported by their game, falls count as usual");
		Testing.move(helper, player, pixel(BLOCK, 8, 0, 8));
		land(player, 1.2F);
		Testing.move(helper, player, new Vec3(1.5, 2, 1.5));
		fall = ForgeEventFactory.onLivingFall(player, 1.2F, 1.0F).getDistance();
		helper.assertTrue(fall == 0.0F, "coming down after a bounce is soft, not " + fall);
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void honeyCanBeClimbed(GameTestHelper helper) {
		floor(helper);
		BlockPos honey = new BlockPos(2, 2, 3);
		helper.setBlock(honey, Blocks.HONEY_BLOCK);
		helper.setBlock(honey.above(), Blocks.HONEY_BLOCK);
		ServerPlayer player = tiny(helper, pixel(honey, 8, 0, 0.5));
		walk(player, 30);
		double reached = height(helper, player);
		helper.assertTrue(reached > 0.5 && reached < 1.5, "should be climbing slowly, but is " + reached + " up");

		player.setShiftKeyDown(true);
		player.zza = 0.0F;
		for (int i = 0; i < 20; i++) {
			player.doTick();
		}
		helper.assertTrue(Math.abs(height(helper, player) - reached) < 0.1, "sneaking holds on");
		player.setShiftKeyDown(false);
		walk(player, 80);
		helper.assertTrue(height(helper, player) > 1.9, "should get to the top, but is " + height(helper, player) + " up");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void pistonsFling(GameTestHelper helper) {
		floor(helper);
		BlockPos piston = new BlockPos(2, 2, 1);
		helper.setBlock(piston, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.SOUTH));
		ServerPlayer player = tiny(helper, pixel(piston.south(), 8, 0, 1));
		helper.getLevel().addNewPlayer(player);
		helper.setBlock(piston.north(), Blocks.REDSTONE_BLOCK);
		helper.runAfterDelay(8, () -> {
			Vec3 movement = player.getDeltaMovement();
			helper.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
			helper.assertTrue(movement.z > 0.2 && movement.y > 0.0, "should be flung south and up, not " + movement);
			helper.succeed();
		});
	}

	@GameTest(template = EMPTY)
	public static void jumpingOnANoteBlock(GameTestHelper helper) {
		helper.setBlock(BLOCK.below(), Blocks.NOTE_BLOCK);
		ServerPlayer player = tiny(helper, pixel(BLOCK, 8, 0, 8));
		int before = notes(player);
		land(player, 0.07F);
		helper.assertValueEqual(notes(player), before + 1, "notes after jumping on it");
		land(player, 0.01F);
		helper.assertValueEqual(notes(player), before + 1, "notes after barely moving");
		player.setShiftKeyDown(true);
		land(player, 0.07F);
		helper.assertValueEqual(notes(player), before + 1, "notes after sneaking onto it");

		ServerPlayer other = big(helper, pixel(BLOCK, 8, 0, 8));
		int quiet = notes(other);
		land(other, 1.0F);
		helper.assertValueEqual(notes(other), quiet, "notes of a big player");
		helper.succeed();
	}

	private static void land(ServerPlayer player, float fallen) {
		player.fallDistance = fallen;
		player.doCheckFallDamage(0, 0, 0, true);
	}

	private static int notes(ServerPlayer player) {
		return player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_NOTEBLOCK));
	}

	@GameTest(template = EMPTY)
	public static void runningIntoALever(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.LEVER.defaultBlockState().setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.FLOOR));
		ServerPlayer player = tiny(helper, pixel(BLOCK, 8, 0, 8));
		player.doTick();
		helper.assertBlockProperty(BLOCK, LeverBlock.POWERED, true);
		player.doTick();
		helper.assertBlockProperty(BLOCK, LeverBlock.POWERED, true);
		Testing.move(helper, player, pixel(BLOCK, 1, 0, 1));
		player.doTick();
		Testing.move(helper, player, pixel(BLOCK, 8, 0, 8));
		player.doTick();
		helper.assertBlockProperty(BLOCK, LeverBlock.POWERED, false);

		Testing.move(helper, player, pixel(BLOCK, 1, 0, 1));
		player.doTick();
		player.setShiftKeyDown(true);
		Testing.move(helper, player, pixel(BLOCK, 8, 0, 8));
		player.doTick();
		helper.assertBlockProperty(BLOCK, LeverBlock.POWERED, false);
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void jumpingOnAButton(GameTestHelper helper) {
		floor(helper);
		BlockState button = Blocks.STONE_BUTTON.defaultBlockState().setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.FLOOR);
		helper.setBlock(BLOCK, button);
		ServerPlayer player = tiny(helper, pixel(BLOCK, 8, 1.2, 8));
		player.doTick();
		helper.assertBlockProperty(BLOCK, ButtonBlock.POWERED, false);
		player.fallDistance = 0.1F / 16.0F;
		Touching.landed(player, helper.getBlockState(BLOCK.below()), helper.absolutePos(BLOCK.below()));
		helper.assertBlockProperty(BLOCK, ButtonBlock.POWERED, false);
		player.fallDistance = 1.2F / 16.0F;
		Touching.landed(player, helper.getBlockState(BLOCK.below()), helper.absolutePos(BLOCK.below()));
		helper.assertBlockProperty(BLOCK, ButtonBlock.POWERED, true);
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void thinThingsAreInTheWay(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = tiny(helper, pixel(BLOCK, 8, 0, 1));
		for (Block thing : new Block[] {Blocks.TORCH, Blocks.OAK_SIGN, Blocks.LEVER, Blocks.STONE_BUTTON, Blocks.DANDELION, Blocks.SKELETON_SKULL, Blocks.LANTERN, Blocks.WHITE_BANNER}) {
			BlockState state = thing instanceof FaceAttachedHorizontalDirectionalBlock
				? thing.defaultBlockState().setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.FLOOR)
				: thing.defaultBlockState();
			helper.setBlock(BLOCK, state);
			Vec3 offset = state.getOffset(helper.getLevel(), helper.absolutePos(BLOCK));
			Testing.move(helper, player, pixel(BLOCK, 8 + offset.x * 16, 0, 8 + offset.z * 16));
			helper.assertFalse(helper.getLevel().noCollision(player), thing + " should be solid");
		}
		helper.setBlock(BLOCK, Blocks.BELL);
		for (int z = 1; z < 16; z++) {
			Testing.move(helper, player, pixel(BLOCK, 8, 0, z));
			helper.assertTrue(helper.getLevel().noCollision(player), "should walk under the bell, stuck at " + z);
		}
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void torchesBurnWhatStandsOnThem(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.TORCH);
		ServerPlayer beside = tiny(helper, pixel(BLOCK, 6.5, 0, 8));
		beside.doTick();
		helper.assertTrue(beside.getHealth() == beside.getMaxHealth(), "next to a torch is fine");
		ServerPlayer on = tiny(helper, pixel(BLOCK, 8, 10, 8));
		float before = on.getHealth();
		// Newcomers cannot be hurt for the first three seconds.
		for (int tick = 0; tick < 80; tick++) {
			on.tick();
			on.doTick();
		}
		helper.assertTrue(on.getHealth() < before, "on top of it burns, at " + on.position().subtract(helper.absoluteVec(pixel(BLOCK, 0, 0, 0))));
		helper.succeed();
	}
}
