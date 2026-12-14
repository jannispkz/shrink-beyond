package shrinkbeyond.dev;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.TurtleEggBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestNamespace;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.size.Soaked;
import shrinkbeyond.size.Soaked;

/** Knocks, pulls and shoves, for giants and for the tiny. Not part of the finished mod. */
@GameTestNamespace(ShrinkBeyond.ID)
public class ShoveTests {
	private static final String EMPTY = Testing.EMPTY;

	private static ServerPlayer giant(GameTestHelper helper, Vec3 at, double scale) {
		ServerPlayer player = Testing.survivor(helper, at, Items.AIR);
		GiantSize.setScale(player, scale);
		player.refreshDimensions();
		return player;
	}

	private static ServerPlayer normal(GameTestHelper helper, Vec3 at) {
		return Testing.survivor(helper, at, Items.AIR);
	}

	/** Past the moment after joining in which nothing can hurt them. */
	private static void settle(ServerPlayer player) {
		for (int i = 0; i < 61; i++) {
			player.tick();
		}
	}

	/** As strong as TNT right under them, but it only throws this one, so the tests around are left alone. */
	private static double thrownUp(GameTestHelper helper, ServerPlayer player) {
		helper.getLevel().addNewPlayer(player);
		player.setDeltaMovement(Vec3.ZERO);
		Vec3 from = player.position().add(0.0, 0.01, 0.0);
		helper.getLevel().explode(null, null, new ExplosionDamageCalculator() {
			@Override
			public boolean shouldDamageEntity(Explosion explosion, Entity entity) {
				return false;
			}

			@Override
			public float getKnockbackMultiplier(Entity entity) {
				return entity == player ? 1.0F : 0.0F;
			}
		}, from.x, from.y, from.z, 4.0F, false, Level.ExplosionInteraction.NONE);
		double up = player.getDeltaMovement().y;
		helper.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
		return up;
	}

	/** How much of the throw is left to a giant, next to what the same body would get without standing firm. */
	private static double left(GameTestHelper helper, double scale) {
		Vec3 at = new Vec3(2.5, 2, 2.5);
		double thrown = thrownUp(helper, giant(helper, at, scale));
		ServerPlayer light = giant(helper, at, scale);
		light.getAttribute(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE).removeModifiers();
		return thrown / thrownUp(helper, light);
	}

	@GameTest(structure = EMPTY)
	public static void blastsHardlyThrowGiants(GameTestHelper helper) {
		double big = left(helper, 4.0);
		double biggest = left(helper, 64.0);
		helper.assertTrue(Math.abs(big - 0.5) < 0.01, "a 4 times giant half as hard, " + big);
		helper.assertTrue(Math.abs(biggest - 0.125) < 0.01, "the biggest an eighth, " + biggest);
		ServerPlayer back = giant(helper, new Vec3(2.5, 2, 2.5), 64.0);
		GiantSize.setScale(back, 1.0);
		helper.assertValueEqual(back.getAttributeValue(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE), 0.0, "nothing stays when normal again");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void smallBodiesDoNotBudgeGiants(GameTestHelper helper) {
		ServerPlayer friend = normal(helper, new Vec3(3.0, 2, 2.5));
		ServerPlayer plain = normal(helper, new Vec3(2.5, 2, 2.5));
		double usual = pushedBy(plain, friend);
		helper.assertTrue(usual > 0.01, "friends push each other, " + usual);
		ServerPlayer big = giant(helper, new Vec3(2.5, 2, 2.5), 4.0);
		double on = pushedBy(big, friend) / usual;
		helper.assertTrue(Math.abs(on - 1.0 / 16.0) < 0.01, "a friend hardly moves a giant, " + on);
		ServerPlayer huge = giant(helper, new Vec3(2.5, 2, 2.5), 64.0);
		Chicken chicken = helper.spawnWithNoFreeWill(EntityTypes.CHICKEN, new BlockPos(3, 2, 2));
		chicken.setPos(helper.absoluteVec(new Vec3(3.0, 2, 2.5)));
		helper.assertTrue(pushedBy(huge, chicken) < usual * 0.001, "a chicken does not move the biggest");
		// The giant still shoves the small.
		friend.setDeltaMovement(Vec3.ZERO);
		big.push(friend);
		helper.assertTrue(friend.getDeltaMovement().horizontalDistance() > usual * 0.9, "the friend gets all of it, " + friend.getDeltaMovement());
		// Two as big as each other push each other as two normal ones do.
		ServerPlayer other = giant(helper, new Vec3(3.0, 2, 2.5), 4.0);
		double between = pushedBy(big, other) / usual;
		helper.assertTrue(Math.abs(between - 1.0) < 0.01, "two giants, " + between);
		helper.succeed();
	}

	private static double pushedBy(ServerPlayer pushed, Entity pusher) {
		pushed.setDeltaMovement(Vec3.ZERO);
		pusher.push(pushed);
		return pushed.getDeltaMovement().horizontalDistance();
	}

	@GameTest(structure = EMPTY)
	public static void aCrowdDoesNotCrushGiants(GameTestHelper helper) {
		ServerPlayer big = giant(helper, new Vec3(2.5, 2, 2.5), 4.0);
		ServerPlayer small = normal(helper, new Vec3(2.5, 2, 2.5));
		settle(big);
		settle(small);
		big.setHealth(20.0F);
		small.setHealth(20.0F);
		big.hurt(big.damageSources().cramming(), 6.0F);
		small.hurt(small.damageSources().cramming(), 6.0F);
		helper.assertValueEqual(big.getHealth(), 20.0F, "the giant");
		helper.assertTrue(small.getHealth() < 20.0F, "someone normal is squeezed");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void bubblesAndCactusLeaveGiantsAlone(GameTestHelper helper) {
		ServerPlayer big = giant(helper, new Vec3(2.5, 2, 2.5), 4.0);
		ServerPlayer small = normal(helper, new Vec3(2.5, 2, 2.5));
		for (ServerPlayer player : new ServerPlayer[] {big, small}) {
			settle(player);
			player.setHealth(20.0F);
			player.setDeltaMovement(Vec3.ZERO);
			player.onAboveBubbleColumn(false, player.blockPosition());
			player.onInsideBubbleColumn(false);
		}
		helper.assertValueEqual(big.getDeltaMovement().y, 0.0, "a column does not lift a giant");
		helper.assertTrue(small.getDeltaMovement().y > 0.1, "it does lift others");

		BlockPos cactus = new BlockPos(2, 2, 2);
		helper.setBlock(cactus.below(), Blocks.SAND);
		helper.setBlock(cactus, Blocks.CACTUS);
		BlockPos at = helper.absolutePos(cactus);
		big.damageCooldownTime = 0;
		small.damageCooldownTime = 0;
		helper.getLevel().getBlockState(at).entityInside(helper.getLevel(), at, big, InsideBlockEffectApplier.NOOP, true);
		helper.getLevel().getBlockState(at).entityInside(helper.getLevel(), at, small, InsideBlockEffectApplier.NOOP, true);
		helper.assertValueEqual(big.getHealth(), 20.0F, "cactus does not prick a giant");
		helper.assertTrue(small.getHealth() < 20.0F, "it does prick others");
		helper.succeed();
	}

	/** How fast a riptide trident sends someone off. */
	private static double dash(GameTestHelper helper, ServerPlayer player) {
		ItemStack trident = new ItemStack(Items.TRIDENT);
		trident.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.RIPTIDE), 1);
		player.setItemInHand(InteractionHand.MAIN_HAND, trident);
		wet(player);
		player.setDeltaMovement(Vec3.ZERO);
		trident.getItem().releaseUsing(trident, helper.getLevel(), player, trident.getUseDuration(player) - 20);
		return player.getDeltaMovement().horizontalDistance();
	}

	/** A riptide trident only works in water or rain, and nothing ticks these players into noticing either. */
	private static void wet(ServerPlayer player) {
		((Soaked) player).shrinkbeyond$setSoaked(true);
	}

	@GameTest(structure = EMPTY)
	public static void giantsDashFurtherWithRiptide(GameTestHelper helper) {
		Vec3 at = new Vec3(2.5, 2, 2.5);
		double usual = dash(helper, normal(helper, at));
		helper.assertTrue(usual > 0.5, "riptide sends someone normal off, " + usual);
		double times = dash(helper, giant(helper, at, 16.0)) / usual;
		helper.assertTrue(Math.abs(times - 4.0) < 0.05, "a 16 times giant goes at their pace, " + times);
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void carefulGiantsSpareFieldsAndEggs(GameTestHelper helper) {
		BlockPos field = new BlockPos(1, 2, 1);
		BlockPos eggs = new BlockPos(3, 2, 3);
		BlockState tilled = Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE, 7);
		helper.setBlock(field, tilled);
		helper.setBlock(eggs.below(), Blocks.SAND);
		helper.setBlock(eggs, Blocks.TURTLE_EGG.defaultBlockState().setValue(TurtleEggBlock.EGGS, 4));
		ServerPlayer big = giant(helper, new Vec3(2.5, 3, 2.5), 4.0);
		big.setShiftKeyDown(true);
		for (int i = 0; i < 40; i++) {
			fallOn(helper, field, big);
			fallOn(helper, eggs, big);
		}
		helper.assertBlockPresent(Blocks.FARMLAND, field);
		helper.assertBlockProperty(eggs, TurtleEggBlock.EGGS, 4);
		big.setShiftKeyDown(false);
		for (int i = 0; i < 40; i++) {
			fallOn(helper, field, big);
			fallOn(helper, eggs, big);
		}
		helper.assertBlockPresent(Blocks.DIRT, field);
		BlockState left = helper.getBlockState(eggs);
		helper.assertTrue(!left.is(Blocks.TURTLE_EGG) || left.getValue(TurtleEggBlock.EGGS) < 4, "eggs crack under a giant who does not look");
		helper.succeed();
	}

	private static void fallOn(GameTestHelper helper, BlockPos block, ServerPlayer player) {
		BlockPos at = helper.absolutePos(block);
		BlockState state = helper.getLevel().getBlockState(at);
		state.getBlock().fallOn(helper.getLevel(), state, at, player, 3.0F);
	}

	@GameTest(structure = EMPTY)
	public static void aGolemTossesTheTinyByTheirSize(GameTestHelper helper) {
		IronGolem golem = helper.spawnWithNoFreeWill(EntityTypes.IRON_GOLEM, new BlockPos(1, 2, 1));
		double usual = tossed(golem, normal(helper, new Vec3(3.5, 2, 3.5)));
		double small = tossed(golem, Testing.tiny(helper, new Vec3(3.5, 2, 3.5), Items.AIR));
		helper.assertTrue(usual > 0.4, "a golem tosses someone normal up, " + usual);
		helper.assertTrue(small < usual / 8.0, "someone tiny only by their size, " + small);
		golem.discard();
		helper.succeed();
	}

	private static double tossed(IronGolem golem, ServerPlayer player) {
		settle(player);
		player.setHealth(20.0F);
		player.setOnGround(true);
		player.setDeltaMovement(Vec3.ZERO);
		golem.doHurtTarget(player.level(), player);
		return player.getDeltaMovement().y;
	}

	@GameTest(structure = EMPTY)
	public static void aNormalRodDoesNotFlingTheTiny(GameTestHelper helper) {
		ServerPlayer angler = normal(helper, new Vec3(2.5, 2, 2.5));
		double usual = reeledIn(helper, angler, normal(helper, new Vec3(2.5, 2, 2.5)));
		double small = reeledIn(helper, angler, Testing.tiny(helper, new Vec3(2.5, 2, 2.5), Items.AIR));
		helper.assertTrue(usual > 2.0, "from far off a rod yanks someone normal hard, " + usual);
		helper.assertTrue(small > 0.1 && small < 1.81, "someone tiny no faster than a piston flings them, " + small);
		helper.succeed();
	}

	/** The pull on someone hooked 30 blocks away from whoever holds the rod. */
	private static double reeledIn(GameTestHelper helper, ServerPlayer angler, ServerPlayer caught) {
		FishingHook hook = new FishingHook(angler, helper.getLevel(), 0, 0);
		hook.setPos(angler.position().add(30.0, 0.0, 0.0));
		caught.setDeltaMovement(Vec3.ZERO);
		call(FishingHook.class, "pullEntity", hook, caught);
		hook.discard();
		return caught.getDeltaMovement().horizontalDistance();
	}

	/** The roar, the wings and the boom push with the game's plain push, which already fits the tiny. */
	@GameTest(structure = EMPTY)
	public static void shovesFitTheTinyAndHardlyMoveGiants(GameTestHelper helper) {
		Ravager ravager = helper.spawnWithNoFreeWill(EntityTypes.RAVAGER, new BlockPos(1, 2, 1));
		EnderDragon dragon = EntityTypes.ENDER_DRAGON.create(helper.getLevel(), EntitySpawnReason.COMMAND);
		Vec3 at = new Vec3(4.5, 2, 4.5);
		ServerPlayer small = Testing.tiny(helper, at, Items.AIR);
		ServerPlayer plain = normal(helper, at);
		ServerPlayer big = giant(helper, at, 4.0);
		ServerPlayer huge = giant(helper, at, 64.0);

		double usual = roared(ravager, plain);
		helper.assertTrue(usual > 0.3, "a roar shoves someone normal, " + usual);
		helper.assertTrue(roared(ravager, small) < usual / 8.0, "the tiny only by their size");
		double on = roared(ravager, big) / usual;
		helper.assertTrue(Math.abs(on - 0.5) < 0.01, "a giant stands as firm as against a blow, " + on);
		helper.assertValueEqual(roared(ravager, huge), 0.0, "the biggest do not notice it");
		helper.assertTrue(GiantSize.shoveLeft(huge, huge.damageSources().mobAttack(dragon)) > 0.1, "a dragon they do notice");
		ravager.discard();
		helper.succeed();
	}

	private static double roared(Ravager ravager, ServerPlayer player) {
		player.setDeltaMovement(Vec3.ZERO);
		call(Ravager.class, "strongKnockback", ravager, player);
		return player.getDeltaMovement().horizontalDistance();
	}

	private static void call(Class<?> owner, String name, Object on, Entity argument) {
		try {
			ObfuscationReflectionHelper.findMethod(owner, name, Entity.class).invoke(on, argument);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}
}
