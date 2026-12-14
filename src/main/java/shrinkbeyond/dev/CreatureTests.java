package shrinkbeyond.dev;

import static shrinkbeyond.dev.Testing.EMPTY;

import net.minecraft.core.BlockPos;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.sensing.Sensor;
import net.minecraft.world.entity.ai.sensing.SensorType;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.size.TinyNameTag;
import shrinkbeyond.size.TinySize;

/** Creatures and bodies around tiny players. */
@GameTestNamespace(ShrinkBeyond.ID)
public class CreatureTests {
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

	/** Animals and shots only find players who are in the world. */
	private static void join(GameTestHelper helper, ServerPlayer player) {
		helper.getLevel().addNewPlayer(player);
	}

	private static void leave(GameTestHelper helper, ServerPlayer player) {
		helper.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
	}

	@GameTest(structure = EMPTY)
	public static void animalsFollowFoodHeldByTheTiny(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		// Further apart than monsters notice someone tiny from.
		Cow cow = helper.spawn(EntityTypes.COW, new BlockPos(0, 2, 0));
		Goat goat = helper.spawn(EntityTypes.GOAT, new BlockPos(0, 2, 0));
		Zombie zombie = helper.spawn(EntityTypes.ZOMBIE, new BlockPos(0, 2, 0));
		ServerPlayer player = tiny(helper, new Vec3(4.5, 2, 4.5));
		join(helper, player);

		TemptGoal follow = cow.goalSelector.getAvailableGoals().stream().map(WrappedGoal::getGoal)
			.filter(TemptGoal.class::isInstance).map(TemptGoal.class::cast).findFirst().orElseThrow();
		boolean emptyHanded = follow.canUse();
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WHEAT));
		boolean cowComes = follow.canUse();
		Sensor<? super Goat> smell = SensorType.FOOD_TEMPTATIONS.create();
		for (int i = 0; i < 40; i++) {
			smell.tick(level, goat);
		}
		boolean goatComes = goat.getBrain().getMemory(MemoryModuleType.TEMPTING_PLAYER).orElse(null) == player;
		TargetingConditions hunt = TargetingConditions.forCombat().range(16.0).ignoreLineOfSight();
		boolean hunted = hunt.test(level, zombie, player);
		TinySize.setScale(player, 1.0);
		boolean huntedBig = hunt.test(level, zombie, player);
		leave(helper, player);

		helper.assertFalse(emptyHanded, "nothing to follow without food");
		helper.assertTrue(cowComes, "a cow should follow wheat held by someone tiny");
		helper.assertTrue(goatComes, "so should a goat");
		helper.assertFalse(hunted, "a zombie still notices someone tiny late");
		helper.assertTrue(huntedBig, "and anyone else from afar");
		helper.succeed();
	}

	/** Whether a shot flying past at this distance to the side finds them, for both ways the game looks. */
	private static boolean shotAt(GameTestHelper helper, ServerPlayer target, double aside) {
		Vec3 from = target.position().add(-1.0, 0.05, aside);
		Vec3 way = new Vec3(2.0, 0.0, 0.0);
		Snowball ball = new Snowball(helper.getLevel(), from.x, from.y, from.z, new ItemStack(Items.SNOWBALL));
		ball.setDeltaMovement(way);
		// The game leaves no room around anyone for what has only just been thrown.
		ball.tickCount = 20;
		boolean thrown = ProjectileUtil.getHitResultOnMoveVector(ball, entity -> entity == target).getType() == HitResult.Type.ENTITY;
		boolean arrow = ProjectileUtil.getEntityHitResult(
			helper.getLevel(), ball, from, from.add(way), new AABB(from, from.add(way)).inflate(1.0), entity -> entity == target
		) != null;
		helper.assertTrue(thrown == arrow, "thrown things and arrows should agree at " + aside);
		return arrow;
	}

	@GameTest(structure = EMPTY)
	public static void shotsHaveToReachTheTiny(GameTestHelper helper) {
		floor(helper);
		ServerPlayer small = tiny(helper, new Vec3(2.5, 2, 1.5));
		ServerPlayer large = big(helper, new Vec3(2.5, 2, 3.5));
		join(helper, small);
		join(helper, large);
		boolean middle = shotAt(helper, small, 0.0);
		boolean graze = shotAt(helper, small, 0.03);
		boolean wide = shotAt(helper, small, 0.1);
		boolean nearBig = shotAt(helper, large, 0.5);
		leave(helper, small);
		leave(helper, large);

		helper.assertTrue(middle, "a shot through someone tiny hits");
		helper.assertTrue(graze, "so does one that just about touches them");
		helper.assertFalse(wide, "one that passes widths away does not");
		helper.assertTrue(nearBig, "anyone else has the same room around them as before");
		helper.succeed();
	}

	/** How fast the first one moves off after walking into the second. */
	private static double shoved(Entity first, Entity second) {
		first.setDeltaMovement(Vec3.ZERO);
		second.setDeltaMovement(Vec3.ZERO);
		first.push(second);
		return Math.abs(first.getDeltaMovement().x);
	}

	@GameTest(structure = EMPTY)
	public static void theTinyBarelyShoveTheBig(GameTestHelper helper) {
		floor(helper);
		Vec3 middle = new Vec3(2.5, 2, 2.5);
		Vec3 beside = middle.add(0.3, 0, 0);
		Cow cow = helper.spawn(EntityTypes.COW, new BlockPos(2, 2, 2));
		cow.setPos(helper.absoluteVec(middle));
		Villager villager = helper.spawn(EntityTypes.VILLAGER, new BlockPos(2, 2, 2));
		villager.setPos(helper.absoluteVec(middle));
		ServerPlayer large = big(helper, beside);
		ServerPlayer small = tiny(helper, beside);

		for (Entity creature : new Entity[] {cow, villager}) {
			double byBig = shoved(creature, large);
			double bigBack = large.getDeltaMovement().x;
			double byTiny = shoved(creature, small);
			double tinyBack = small.getDeltaMovement().x;
			helper.assertTrue(byBig > 0.02, "a normal player still shoves, " + byBig);
			helper.assertTrue(byTiny < byBig / 100, "someone tiny barely does, " + byTiny);
			helper.assertTrue(Math.abs(tinyBack - bigBack / 16) < 1.0E-6, "and is moved as before, " + tinyBack);
			// The other way around: the big one walking into the tiny one.
			shoved(small, creature);
			helper.assertTrue(creature.getDeltaMovement().length() < byBig / 100, "whoever walks into whom");
		}
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void twoTinyOnesShoveLikeAnyone(GameTestHelper helper) {
		floor(helper);
		Vec3 middle = new Vec3(2.5, 2, 2.5);
		double normal = shoved(big(helper, middle), big(helper, middle.add(0.3, 0, 0)));
		double small = shoved(tiny(helper, middle), tiny(helper, middle.add(0.3 / 16, 0, 0)));
		helper.assertTrue(Math.abs(small - normal / 16) < 1.0E-6, "the same for their size, not " + small * 16 + " against " + normal);
		// Closer than the game bothers with between big ones, but not for their size.
		helper.assertTrue(shoved(tiny(helper, middle), tiny(helper, middle.add(0.005, 0, 0))) > 0.0, "also when close together");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void namesSitOnTinyHeads(GameTestHelper helper) {
		double head = tiny(helper, new Vec3(2.5, 2, 2.5)).getBbHeight();
		double tiny = TinySize.TINY_SCALE;
		double big = TinyNameTag.letters(tiny, 1.0);
		helper.assertTrue(big < 0.2 && big > tiny, "small over someone tiny, but still readable for someone big, not " + big);
		double gap = TinyNameTag.height(head, tiny, big) - TinyNameTag.LETTERS * big - head;
		helper.assertTrue(gap > 0.0 && gap < tiny, "just above the head for someone big looking, not " + gap + " up");
		helper.assertTrue(TinyNameTag.letters(tiny, tiny) == tiny, "all of it shrunk for someone tiny looking");
		double small = TinyNameTag.height(head, tiny, tiny) - head;
		helper.assertTrue(Math.abs(small - TinyNameTag.ABOVE_HEAD * tiny) < 1.0E-9, "and just as far up for their size");
		helper.assertTrue(TinyNameTag.letters(1.0, 1.0) == 1.0 && TinyNameTag.letters(1.0, tiny) == 1.0, "a normal name stays as it was");
		helper.assertTrue(Math.abs(TinyNameTag.height(1.8, 1.0, 1.0) - 2.3) < 1.0E-9, "and the game's own place for anyone else");
		helper.succeed();
	}
}
