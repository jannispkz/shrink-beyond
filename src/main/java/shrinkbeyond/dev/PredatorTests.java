package shrinkbeyond.dev;

import static shrinkbeyond.dev.Testing.EMPTY;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Fox;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import shrinkbeyond.ShrinkBeyond;

/**
 * Frogs, cats and foxes against tiny players. Each of these has a batch of its own, so that the hunters of one never
 * find the players of another.
 */
@GameTestHolder(ShrinkBeyond.ID)
public class PredatorTests {
	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 5; x++) {
			for (int z = 0; z < 5; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	/** A player in the world, past the first three seconds in which newcomers cannot be hurt. */
	private static ServerPlayer join(GameTestHelper helper, ServerPlayer player) {
		helper.getLevel().addNewPlayer(player);
		for (int tick = 0; tick < 80; tick++) {
			player.tick();
		}
		return player;
	}

	private static ServerPlayer prey(GameTestHelper helper, Vec3 at) {
		return join(helper, Testing.tiny(helper, at, Items.AIR));
	}

	private static void leave(GameTestHelper helper, ServerPlayer player, Entity... others) {
		helper.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
		for (Entity other : others) {
			other.discard();
		}
	}

	@GameTest(template = EMPTY, batch = "frog", timeoutTicks = 600)
	public static void aFrogCatchesTheTinyAndLetsThemGo(GameTestHelper helper) {
		floor(helper);
		Frog frog = helper.spawn(EntityType.FROG, new BlockPos(1, 2, 2));
		ServerPlayer player = prey(helper, new Vec3(3.0, 2, 2.5));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(frog.getPose() == Pose.USING_TONGUE, "the tongue should come out"))
			.thenExecute(() -> helper.assertTrue(frog.getTongueTarget().orElse(null) == player, "after the player"))
			.thenWaitUntil(() -> helper.assertTrue(player.getHealth() < 20.0F, "caught"))
			.thenExecute(() -> helper.assertValueEqual(player.getHealth(), 19.0F, "health after a nip"))
			.thenWaitUntil(() -> helper.assertTrue(frog.getPose() != Pose.USING_TONGUE, "spat out"))
			.thenExecute(() -> {
				helper.assertTrue(frog.getTongueTarget().isEmpty(), "let go");
				helper.assertTrue(player.getDeltaMovement().horizontalDistance() > 0.1, "and thrown clear, " + player.getDeltaMovement());
			})
			.thenExecuteFor(150, () -> helper.assertTrue(frog.getPose() != Pose.USING_TONGUE && player.getHealth() == 19.0F, "then left alone"))
			.thenExecute(() -> leave(helper, player, frog))
			.thenSucceed();
	}

	/** The hunter pounces once, takes this much, and then leaves them be. */
	private static void hunted(GameTestHelper helper, Mob hunter, ServerPlayer player) {
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(player.getHealth() < 20.0F, "it should get them, now at " + hunter.position().distanceTo(player.position())))
			.thenExecute(() -> helper.assertValueEqual(player.getHealth(), 18.0F, "health after one swipe"))
			.thenExecuteFor(150, () -> helper.assertValueEqual(player.getHealth(), 18.0F, "health afterwards"))
			.thenExecute(() -> leave(helper, player, hunter))
			.thenSucceed();
	}

	@GameTest(template = EMPTY, batch = "cat", timeoutTicks = 600)
	public static void aWildCatPouncesOnTheTiny(GameTestHelper helper) {
		floor(helper);
		Cat cat = helper.spawn(EntityType.CAT, new BlockPos(0, 2, 0));
		hunted(helper, cat, prey(helper, new Vec3(3.5, 2, 3.5)));
	}

	@GameTest(template = EMPTY, batch = "fox", timeoutTicks = 600)
	public static void aFoxPouncesOnTheTiny(GameTestHelper helper) {
		floor(helper);
		Fox fox = helper.spawn(EntityType.FOX, new BlockPos(0, 2, 0));
		hunted(helper, fox, prey(helper, new Vec3(3.5, 2, 3.5)));
	}

	@GameTest(template = EMPTY, batch = "lastheart", timeoutTicks = 600)
	public static void huntersNeverTakeTheLastHealth(GameTestHelper helper) {
		floor(helper);
		Cat cat = helper.spawn(EntityType.CAT, new BlockPos(0, 2, 0));
		ServerPlayer player = prey(helper, new Vec3(3.5, 2, 3.5));
		player.setHealth(2.0F);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(player.getHealth() < 2.0F, "a swipe"))
			.thenExecute(() -> helper.assertTrue(player.isAlive() && player.getHealth() >= 1.0F, "but not the last of it, " + player.getHealth()))
			.thenExecute(() -> leave(helper, player, cat))
			.thenSucceed();
	}

	@GameTest(template = EMPTY, batch = "unbothered", timeoutTicks = 600)
	public static void someAreNeverHunted(GameTestHelper helper) {
		floor(helper);
		Frog frog = helper.spawn(EntityType.FROG, new BlockPos(1, 2, 2));
		Cat wild = helper.spawn(EntityType.CAT, new BlockPos(0, 2, 0));
		Cat tame = helper.spawn(EntityType.CAT, new BlockPos(4, 2, 0));
		tame.setTame(true, false);
		ServerPlayer creative = prey(helper, new Vec3(2.8, 2, 2.5));
		creative.setGameMode(GameType.CREATIVE);
		ServerPlayer big = join(helper, Testing.survivor(helper, new Vec3(2.5, 2, 3.5), Items.AIR));
		ServerPlayer[] small = {null};
		helper.startSequence()
			.thenExecuteFor(150, () -> helper.assertTrue(
				frog.getPose() != Pose.USING_TONGUE && creative.getHealth() == 20.0F && big.getHealth() == 20.0F,
				"creative and normal players are left alone"))
			.thenExecute(() -> {
				wild.discard();
				frog.discard();
				helper.getLevel().removePlayerImmediately(creative, Entity.RemovalReason.DISCARDED);
				helper.getLevel().removePlayerImmediately(big, Entity.RemovalReason.DISCARDED);
				small[0] = prey(helper, new Vec3(2.5, 2, 2.5));
			})
			.thenExecuteFor(150, () -> helper.assertTrue(small[0].getHealth() == 20.0F,
				"a tame cat hunts nobody, but health " + small[0].getHealth() + " by " + small[0].getLastDamageSource() + " " + (small[0].getLastDamageSource() == null ? "" : small[0].getLastDamageSource().getEntity())))
			.thenExecute(() -> leave(helper, small[0], tame))
			.thenSucceed();
	}

	/** The batch of its own also keeps the change of difficulty away from every other test. */
	@GameTest(template = EMPTY, batch = "peaceful", timeoutTicks = 600)
	public static void peacefulMeansPeaceful(GameTestHelper helper) {
		floor(helper);
		helper.getLevel().getServer().setDifficulty(Difficulty.PEACEFUL, true);
		Frog frog = helper.spawn(EntityType.FROG, new BlockPos(1, 2, 2));
		Cat cat = helper.spawn(EntityType.CAT, new BlockPos(0, 2, 0));
		Fox fox = helper.spawn(EntityType.FOX, new BlockPos(4, 2, 0));
		ServerPlayer player = prey(helper, new Vec3(3.0, 2, 2.5));
		helper.startSequence()
			.thenExecuteFor(150, () -> helper.assertTrue(frog.getPose() != Pose.USING_TONGUE && player.getHealth() == 20.0F, "nobody hunts"))
			.thenExecute(() -> {
				helper.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
				leave(helper, player, frog, cat, fox);
			})
			.thenSucceed();
	}
}
