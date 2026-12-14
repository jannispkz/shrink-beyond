package shrinkbeyond.dev;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.SleepStatus;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.giant.Plowing;
import shrinkbeyond.giant.Stomping;

/** Giants with others. Not part of the finished mod. */
@GameTestNamespace(ShrinkBeyond.ID)
public class CompanyTests {
	private static final String YARD = "shrinkbeyond:yard";
	private static final int GROUND = 3;
	private static final int MIDDLE = 12;

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 24; x++) {
			for (int z = 0; z < 24; z++) {
				helper.setBlock(new BlockPos(x, GROUND - 1, z), Blocks.GRASS_BLOCK);
			}
		}
	}

	private static ServerPlayer player(GameTestHelper helper, int x, int z, double scale) {
		ServerPlayer player = Testing.survivor(helper, new Vec3(x + 0.5, GROUND, z + 0.5), Items.AIR);
		if (scale > 1.0) {
			GiantSize.setScale(player, scale);
			player.refreshDimensions();
		}
		return player;
	}

	/** Past the moment after joining in which nothing can hurt them. */
	private static void settle(ServerPlayer player) {
		for (int i = 0; i < 61; i++) {
			player.tick();
		}
	}

	@GameTest(structure = YARD)
	public static void giantsDoNotHoldUpTheNight(GameTestHelper helper) {
		floor(helper);
		ServerPlayer giant = player(helper, 4, 4, 4.0);
		ServerPlayer sleeper = player(helper, 10, 10, 1.0);
		helper.setBlock(new BlockPos(10, GROUND, 10), Blocks.BED.red());
		sleeper.startSleeping(helper.absolutePos(new BlockPos(10, GROUND, 10)));
		SleepStatus night = new SleepStatus();
		night.update(List.of(giant, sleeper));
		helper.assertTrue(night.areEnoughSleeping(100), "the giant should not count");
		night.update(List.of(giant, sleeper, player(helper, 8, 8, 1.0)));
		helper.assertFalse(night.areEnoughSleeping(100), "someone normal who is up still counts");
		night.update(List.of(giant));
		helper.assertFalse(night.areEnoughSleeping(100), "a giant alone sleeps through nothing");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void phantomsLeaveGiantsAlone(GameTestHelper helper) {
		floor(helper);
		ServerPlayer giant = player(helper, 4, 4, 4.0);
		ServerPlayer other = player(helper, 10, 10, 1.0);
		helper.assertTrue(ForgeEventFactory.onPlayerSpawnPhantom(giant, 2).getResult().isDenied(), "none come for a giant");
		helper.assertFalse(ForgeEventFactory.onPlayerSpawnPhantom(other, 2).getResult().isDenied(), "they do for others");
		Phantom phantom = helper.spawn(EntityTypes.PHANTOM, new BlockPos(5, GROUND + 8, 5));
		helper.assertValueEqual(giant.getVisibilityPercent(helper.getLevel(), phantom), 0.0, "how much a phantom sees of a giant");
		helper.assertValueEqual(other.getVisibilityPercent(helper.getLevel(), phantom), 1.0, "and of someone normal");
		phantom.discard();
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void bigCreaturesHitGiantsHarder(GameTestHelper helper) {
		floor(helper);
		ServerPlayer giant = player(helper, 4, 4, 4.0);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, new BlockPos(6, GROUND, 6));
		Warden warden = helper.spawnWithNoFreeWill(EntityTypes.WARDEN, new BlockPos(9, GROUND, 9));
		float small = hurtBy(giant, zombie);
		float big = hurtBy(giant, warden);
		float golem = hurtBy(giant, helper.spawnWithNoFreeWill(EntityTypes.IRON_GOLEM, new BlockPos(12, GROUND, 12)));
		float ravager = hurtBy(giant, helper.spawnWithNoFreeWill(EntityTypes.RAVAGER, new BlockPos(16, GROUND, 16)));
		float wither = hurtBy(giant, EntityTypes.WITHER.create(helper.getLevel(), EntitySpawnReason.COMMAND));
		helper.assertValueEqual(small, 2.5F, "a zombie is player sized");
		helper.assertTrue(big > small * 1.4F && golem > small * 1.7F && ravager > small * 2.0F && wither > small * 1.4F,
			"warden " + big + ", golem " + golem + ", ravager " + ravager + ", wither " + wither);
		ServerPlayer friend = player(helper, 8, 4, 4.0);
		helper.assertValueEqual(hurtBy(giant, friend), 10.0F, "giants still hurt each other");

		settle(giant);
		giant.setHealth(20.0F);
		warden.doHurtTarget(helper.getLevel(), giant);
		helper.assertTrue(20.0F - giant.getHealth() > 30.0F / 4.0F + 1.0F, "a real hit from a warden: " + (20.0F - giant.getHealth()));
		helper.succeed();
	}

	private static float hurtBy(ServerPlayer giant, LivingEntity attacker) {
		var source = attacker instanceof ServerPlayer player ? giant.damageSources().playerAttack(player) : giant.damageSources().mobAttack(attacker);
		return ForgeHooks.onLivingHurt(giant, source, 10.0F);
	}

	@GameTest(structure = YARD, maxTicks = 200)
	public static void aCrouchingGiantStepsOnNothing(GameTestHelper helper) {
		floor(helper);
		ServerPlayer giant = player(helper, MIDDLE, MIDDLE, GiantSize.HUGE);
		giant.setYRot(0.0F);
		List<LivingEntity> underfoot = new java.util.ArrayList<>();
		for (EntityType<? extends Mob> type : List.of(EntityTypes.VILLAGER, EntityTypes.COW, EntityTypes.WOLF)) {
			underfoot.add(helper.spawnWithNoFreeWill(type, new BlockPos(MIDDLE + 2, GROUND, MIDDLE)));
		}
		// A floor with nothing under it, and a wall.
		BlockPos plank = new BlockPos(MIDDLE - 2, GROUND - 1, MIDDLE);
		helper.setBlock(plank, Blocks.OAK_PLANKS);
		helper.setBlock(plank.below(), Blocks.AIR);
		BlockPos wall = new BlockPos(MIDDLE, GROUND, MIDDLE + 2);
		helper.setBlock(wall, Blocks.COBBLESTONE);
		BlockPos leaves = new BlockPos(MIDDLE, GROUND + 3, MIDDLE);
		helper.setBlock(leaves, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, false).setValue(LeavesBlock.DISTANCE, 1));

		giant.setShiftKeyDown(true);
		Stomping.step(giant, true);
		Stomping.step(giant, false);
		Stomping.tick(giant);
		Plowing.shove(giant, 0.0, 1.0);
		for (LivingEntity victim : underfoot) {
			helper.assertValueEqual(victim.getHealth(), victim.getMaxHealth(), "health of " + victim.getType().toShortString());
		}
		helper.assertTrue(holds(helper, giant, wall), "a wall holds a crouching giant back");
		helper.assertFalse(holds(helper, giant, leaves), "leaves do not");
		GiantSize.setScale(giant, GiantSize.COLOSSAL);
		helper.assertFalse(holds(helper, giant, wall), "the very biggest harm nothing by stepping through");
		GiantSize.setScale(giant, GiantSize.HUGE);
		// What a giant breaks comes down a moment later, so this has to wait.
		helper.startSequence().thenIdle(30).thenExecute(() -> standUp(helper, giant, underfoot, plank, wall, leaves))
			.thenWaitUntil(() -> helper.assertFalse(helper.getBlockState(wall).is(Blocks.COBBLESTONE), "walking normally still breaks the wall"))
			.thenSucceed();
	}

	private static void standUp(GameTestHelper helper, ServerPlayer giant, List<LivingEntity> underfoot, BlockPos plank, BlockPos wall, BlockPos leaves) {
		helper.assertBlockPresent(Blocks.OAK_PLANKS, plank);
		helper.assertBlockPresent(Blocks.COBBLESTONE, wall);
		helper.assertBlockPresent(Blocks.OAK_LEAVES, leaves);

		giant.setShiftKeyDown(false);
		helper.assertFalse(holds(helper, giant, wall), "standing, they walk through it again");
		Stomping.step(giant, true);
		Stomping.step(giant, false);
		helper.assertTrue(underfoot.stream().anyMatch(victim -> victim.getHealth() < victim.getMaxHealth() || !victim.isAlive()), "walking normally still squashes");
		Stomping.tick(giant);
	}

	private static boolean holds(GameTestHelper helper, ServerPlayer giant, BlockPos pos) {
		return !helper.getBlockState(pos).getCollisionShape(helper.getLevel(), helper.absolutePos(pos), CollisionContext.of(giant)).isEmpty();
	}

	@GameTest(structure = YARD)
	public static void aGiantCarriesANormalFriend(GameTestHelper helper) {
		floor(helper);
		ServerPlayer small = player(helper, MIDDLE, MIDDLE + 2, 1.0);
		ServerPlayer big = player(helper, MIDDLE, MIDDLE, 4.0);
		big.interactOn(small, InteractionHand.MAIN_HAND, Vec3.ZERO);
		small.interactOn(big, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertFalse(small.isPassenger(), "the first size is too small for that");

		ServerPlayer giant = player(helper, MIDDLE, MIDDLE, GiantSize.HUGE);
		giant.interactOn(small, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(small.getVehicle() == giant, "an empty hand should pick them up");
		giant.positionRider(small);
		double up = small.getY() - giant.getY();
		helper.assertTrue(up > 20.0 && up < 24.0, "up on the shoulder, not " + up);
		ForgeEventFactory.onPlayerPostTick(small);
		helper.assertTrue(small.getVehicle() == giant, "and stay there");

		// Put down on a clicked block, the way a tiny one is.
		giant.setShiftKeyDown(true);
		BlockPos ground = new BlockPos(MIDDLE + 6, GROUND - 1, MIDDLE);
		Testing.rightClick(giant, Testing.hit(helper, ground, Direction.UP, 8, 16, 8));
		helper.assertFalse(small.isPassenger(), "sneak clicking puts them down");
		helper.assertTrue(small.position().distanceTo(helper.absoluteVec(Testing.pixel(ground, 8, 16, 8))) < 1.0E-4, "on the spot that was clicked");

		giant.setShiftKeyDown(false);
		small.interactOn(giant, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(small.getVehicle() == giant, "they can hop on by themselves");
		small.setShiftKeyDown(true);
		small.rideTick();
		helper.assertFalse(small.isPassenger(), "and sneaking hops off");
		helper.assertTrue(small.getY() - giant.getY() > 20.0, "they should drop from the shoulder, not from " + (small.getY() - giant.getY()) + " up");
		small.setPos(giant.position());

		small.setShiftKeyDown(false);
		small.interactOn(giant, InteractionHand.MAIN_HAND, Vec3.ZERO);
		giant.positionRider(small);
		GiantSize.setScale(giant, GiantSize.BIG);
		giant.refreshDimensions();
		ForgeEventFactory.onPlayerPostTick(small);
		helper.assertFalse(small.isPassenger(), "a shrinking giant lets go");
		helper.assertTrue(Math.abs(small.getY() - giant.getY()) < 0.1, "and they are set down on the floor");

		ServerPlayer other = player(helper, MIDDLE + 3, MIDDLE, GiantSize.HUGE);
		GiantSize.setScale(giant, GiantSize.HUGE);
		giant.refreshDimensions();
		giant.interactOn(other, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertFalse(other.isPassenger(), "giants are not carried");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void potionsBarelyReachAGiant(GameTestHelper helper) {
		floor(helper);
		ServerPlayer normal = player(helper, 4, 4, 1.0);
		ServerPlayer big = player(helper, 10, 10, 4.0);
		ServerPlayer huge = player(helper, 16, 16, GiantSize.HUGE);
		for (ServerPlayer drinker : List.of(normal, big, huge)) {
			drink(drinker, PotionContents.createItemStack(Items.POTION, Potions.STRONG_SWIFTNESS));
		}
		MobEffectInstance full = normal.getEffect(MobEffects.SPEED);
		MobEffectInstance less = big.getEffect(MobEffects.SPEED);
		MobEffectInstance least = huge.getEffect(MobEffects.SPEED);
		helper.assertTrue(full.getAmplifier() == 1 && full.getDuration() == 1800, "normal players get all of it: " + full);
		helper.assertTrue(less.getAmplifier() == 0 && less.getDuration() == 450, "a giant a quarter: " + less);
		helper.assertTrue(least.getAmplifier() == 0 && least.getDuration() == 113, "a bigger one a sixteenth: " + least);

		drink(big, new ItemStack(Items.GOLDEN_APPLE));
		helper.assertTrue(big.getEffect(MobEffects.REGENERATION).getDuration() == 25, "food too: " + big.getEffect(MobEffects.REGENERATION));

		big.setHealth(10.0F);
		normal.setHealth(10.0F);
		drink(big, PotionContents.createItemStack(Items.POTION, Potions.HEALING));
		drink(normal, PotionContents.createItemStack(Items.POTION, Potions.HEALING));
		helper.assertValueEqual(normal.getHealth(), 14.0F, "healing on someone normal");
		helper.assertValueEqual(big.getHealth(), 11.0F, "healing on a giant");

		settle(big);
		// The extra hearts from the apple would take the hit.
		big.setAbsorptionAmount(0.0F);
		big.setHealth(20.0F);
		// Harm by their own hand needs fighting between players, which the test server has off. This is the same potion
		// the way an arrow tipped with it gives it.
		MobEffects.INSTANT_DAMAGE.value().applyEffectTick(helper.getLevel(), big, 0);
		helper.assertValueEqual(big.getHealth(), 18.5F, "after harm");

		// Thrown by someone small it is weakened once, not twice.
		big.setHealth(20.0F);
		big.damageCooldownTime = 0;
		Witch witch = helper.spawnWithNoFreeWill(EntityTypes.WITCH, new BlockPos(6, GROUND, 6));
		ThrownSplashPotion bottle = new ThrownSplashPotion(helper.getLevel(), witch, PotionContents.createItemStack(Items.SPLASH_POTION, Potions.HARMING));
		MobEffects.INSTANT_DAMAGE.value().applyInstantaneousEffect(helper.getLevel(), bottle, witch, big, 0, 1.0);
		helper.assertValueEqual(big.getHealth(), 18.5F, "after a thrown one");
		helper.succeed();
	}

	private static void drink(ServerPlayer player, ItemStack stack) {
		player.setItemInHand(InteractionHand.MAIN_HAND, stack);
		player.setItemInHand(InteractionHand.MAIN_HAND, stack.finishUsingItem(player.level(), player));
	}

	// On its own, so that the giant does not frighten the animals of other tests.
	@GameTest(structure = YARD, environment = "frightened", maxTicks = 400)
	public static void animalsRunFromHugeGiants(GameTestHelper helper) {
		floor(helper);
		ServerPlayer giant = player(helper, MIDDLE, MIDDLE, GiantSize.HUGE);
		giant.setShiftKeyDown(true);
		helper.getLevel().addNewPlayer(giant);
		Cow cow = helper.spawn(EntityTypes.COW, new BlockPos(MIDDLE + 3, GROUND, MIDDLE));
		Villager villager = helper.spawn(EntityTypes.VILLAGER, new BlockPos(MIDDLE - 3, GROUND, MIDDLE));
		Wolf pet = helper.spawn(EntityTypes.WOLF, new BlockPos(MIDDLE, GROUND, MIDDLE + 3));
		pet.tame(giant);
		Cow led = helper.spawn(EntityTypes.COW, new BlockPos(MIDDLE, GROUND, MIDDLE - 3));
		led.setLeashedTo(giant, true);

		helper.assertFalse(flees(cow), "nobody runs from a crouching giant");
		helper.assertFalse(flees(villager), "villagers neither");
		villager.setVillagerData(villager.getVillagerData().withProfession(helper.getLevel().registryAccess(), VillagerProfession.FARMER).withLevel(2));
		villager.setPos(giant.position().add(2.0, 0.0, 0.0));
		giant.interactOn(villager, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(villager.getTradingPlayer() == giant, "a crouching giant can trade");
		giant.setShiftKeyDown(false);
		helper.assertFalse(flees(villager), "and is not run away from in the middle of it");
		villager.setTradingPlayer(null);
		giant.closeContainer();

		helper.assertTrue(flees(cow), "a standing one is frightening");
		helper.assertTrue(flees(villager), "to villagers too");
		helper.assertFalse(flees(pet), "not to their own pet");
		helper.assertFalse(flees(led), "nor to what they lead");
		GiantSize.setScale(giant, GiantSize.BIG);
		helper.assertFalse(flees(cow), "the first size is not that frightening");
		GiantSize.setScale(giant, GiantSize.HUGE);

		double cowWas = cow.distanceTo(giant);
		double villagerWas = villager.distanceTo(giant);
		helper.succeedWhen(() -> {
			helper.assertTrue(cow.distanceTo(giant) > cowWas + 3.0, "the cow should run: " + cow.distanceTo(giant) + " from " + cowWas);
			helper.assertTrue(villager.distanceTo(giant) > villagerWas + 3.0, "the villager should run: " + villager.distanceTo(giant) + " from " + villagerWas);
			helper.getLevel().removePlayerImmediately(giant, Entity.RemovalReason.DISCARDED);
		});
	}

	private static boolean flees(Mob mob) {
		return mob.goalSelector.getAvailableGoals().stream()
			.filter(goal -> goal.getGoal().getClass().getSimpleName().equals("FleeGiantGoal"))
			// Where to run is picked at random, and now and then no spot is found.
			.anyMatch(goal -> {
				for (int i = 0; i < 20; i++) {
					if (goal.getGoal().canUse()) {
						return true;
					}
				}
				return false;
			});
	}
}
