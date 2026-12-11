package shrinkbeyond.dev;

import static shrinkbeyond.dev.Testing.EMPTY;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.sensing.TemptingSensor;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.windcharge.WindCharge;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinyAnimals;
import shrinkbeyond.size.TinySize;

/** Tiny players with creatures and friends: being thrown, feeding tiny animals, picking up and being stepped on. */
@GameTestHolder(ShrinkBeyond.ID)
public class FriendsTests {
	/** Apart from the rest: these put players into the world, and giants next door would crush the animals. */
	private static final String BATCH = "company";
	/** How fast a big piston sends someone tiny sideways and up. */
	private static final double ALONG = 1.8;
	private static final double UP = 0.6;
	private static final BlockPos MIDDLE = new BlockPos(2, 2, 2);

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 5; x++) {
			for (int z = 0; z < 5; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	private static void pen(GameTestHelper helper) {
		floor(helper);
		for (int i = 0; i < 5; i++) {
			for (int y = 2; y < 4; y++) {
				helper.setBlock(new BlockPos(i, y, 0), Blocks.STONE);
				helper.setBlock(new BlockPos(i, y, 4), Blocks.STONE);
				helper.setBlock(new BlockPos(0, y, i), Blocks.STONE);
				helper.setBlock(new BlockPos(4, y, i), Blocks.STONE);
			}
		}
	}

	private static ServerPlayer tiny(GameTestHelper helper, double x, double z) {
		return Testing.tiny(helper, new Vec3(x, 2, z), Items.AIR);
	}

	private static ServerPlayer big(GameTestHelper helper, double x, double z) {
		return Testing.survivor(helper, new Vec3(x, 2, z), Items.AIR);
	}

	private static void ticks(ServerPlayer player, int count) {
		for (int tick = 0; tick < count; tick++) {
			player.doTick();
		}
	}

	private static void leave(GameTestHelper helper, ServerPlayer player) {
		helper.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
	}

	// Being thrown

	/** A player in the world, and what is sent to their own game. */
	private record Listener(ServerPlayer player, EmbeddedChannel channel) {
		/** How hard the explosions since the last time told their game to throw them. */
		Vec3 told() {
			this.channel.runPendingTasks();
			Vec3 sum = Vec3.ZERO;
			for (Object sent = this.channel.readOutbound(); sent != null; sent = this.channel.readOutbound()) {
				if (sent instanceof ClientboundExplodePacket blast) {
					sum = sum.add(blast.getKnockbackX(), blast.getKnockbackY(), blast.getKnockbackZ());
				}
			}
			return sum;
		}
	}

	private static Listener listener(GameTestHelper helper, boolean small) {
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "listener"), false);
		ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		EmbeddedChannel channel = new EmbeddedChannel(connection);
		player.connection = new ServerGamePacketListenerImpl(helper.getLevel().getServer(), connection, player, cookie);
		player.setGameMode(GameType.SURVIVAL);
		player.setPos(helper.absoluteVec(new Vec3(2.5, 2, 2.5)));
		player.setOnGround(true);
		if (small) {
			TinySize.setScale(player, TinySize.TINY_SCALE);
			player.refreshDimensions();
		}
		helper.getLevel().addNewPlayer(player);
		return new Listener(player, channel);
	}

	/** As strong as TNT, but it only throws this one player, so the tests around are left alone. */
	private static void blast(GameTestHelper helper, ServerPlayer player, Vec3 from) {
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
	}

	@GameTest(template = EMPTY, batch = BATCH)
	public static void tntThrowsTheTinyNoHigherThanAPiston(GameTestHelper helper) {
		floor(helper);
		Listener small = listener(helper, true);
		ServerPlayer player = small.player();
		small.told();
		Vec3 under = player.position().add(0.0, 0.01, 0.0);
		blast(helper, player, under);
		double up = player.getDeltaMovement().y;
		helper.assertTrue(Math.abs(up - UP) < 0.01, "thrown up well but no further than a piston, not " + up);
		double told = small.told().y;
		helper.assertTrue(Math.abs(told - up) < 0.01, "their game hears the same, not " + told);

		// Several at once do not add up.
		blast(helper, player, under);
		blast(helper, player, under);
		helper.assertTrue(player.getDeltaMovement().y < UP + 0.01, "more TNT, " + player.getDeltaMovement().y);
		told = small.told().y;
		helper.assertTrue(told < 0.01, "their game hears of nothing more, not " + told);

		player.setDeltaMovement(Vec3.ZERO);
		for (int i = 0; i < 5; i++) {
			blast(helper, player, player.position().add(-1.0, 0.0, 0.0));
		}
		double along = player.getDeltaMovement().horizontalDistance();
		helper.assertTrue(Math.abs(along - ALONG) < 0.01, "sideways as fast as a piston at most, not " + along);
		double sent = small.told().horizontalDistance();
		helper.assertTrue(Math.abs(sent - along) < 0.01, "their game hears the same, not " + sent);
		leave(helper, player);
		helper.succeed();
	}

	@GameTest(template = EMPTY, batch = BATCH)
	public static void tntThrowsTheBigAsEver(GameTestHelper helper) {
		floor(helper);
		Listener normal = listener(helper, false);
		ServerPlayer player = normal.player();
		normal.told();
		Vec3 under = player.position().add(0.0, 0.01, 0.0);
		blast(helper, player, under);
		blast(helper, player, under);
		double up = player.getDeltaMovement().y;
		helper.assertTrue(up > 1.5, "two lots of TNT, " + up);
		double told = normal.told().y;
		helper.assertTrue(Math.abs(told - up) < 0.01, "their game hears the same, not " + told);
		leave(helper, player);
		helper.succeed();
	}

	@GameTest(template = EMPTY, batch = BATCH)
	public static void aBigWindChargeThrowsTheTinyNoHigherThanAPiston(GameTestHelper helper) {
		floor(helper);
		Listener small = listener(helper, true);
		ServerPlayer player = small.player();
		// Just over the floor, and the charge goes into the floor beside them: that blows them up and away.
		player.setPos(helper.absoluteVec(new Vec3(2.5, 2.8, 2.5)));
		player.setOnGround(false);
		ServerPlayer thrower = Testing.survivor(helper, new Vec3(2.9, 2, 2.5), Items.WIND_CHARGE);
		thrower.setXRot(90.0F);
		thrower.gameMode.useItem(thrower, helper.getLevel(), thrower.getMainHandItem(), InteractionHand.MAIN_HAND);
		WindCharge charge = helper.getLevel().getEntitiesOfClass(WindCharge.class, new AABB(helper.absolutePos(MIDDLE)).inflate(3.0)).getFirst();
		small.told();
		for (int tick = 0; tick < 20 && !charge.isRemoved(); tick++) {
			charge.tick();
		}
		double up = player.getDeltaMovement().y;
		helper.assertTrue(up > 0.2 && up < UP + 0.01 && player.getDeltaMovement().horizontalDistance() < ALONG, "thrown at " + player.getDeltaMovement());
		double told = small.told().y;
		helper.assertTrue(told > 0.2 && told < UP + 0.01, "their game hears " + told);
		leave(helper, player);
		helper.succeed();
	}

	@GameTest(template = EMPTY, batch = BATCH)
	public static void anIronGolemTossesTheTinyLessThanAPiston(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = tiny(helper, 2.5, 2.5);
		// Newcomers cannot be hurt for the first three seconds.
		for (int tick = 0; tick < 65; tick++) {
			player.tick();
		}
		IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, new BlockPos(1, 2, 2));
		player.setDeltaMovement(Vec3.ZERO);
		helper.assertTrue(golem.doHurtTarget(player), "the golem hits");
		Vec3 thrown = player.getDeltaMovement();
		helper.assertTrue(thrown.y > 0.3 && thrown.y < UP && thrown.horizontalDistance() < ALONG, "tossed at " + thrown);
		golem.discard();
		helper.succeed();
	}

	// Tiny food

	private static <T extends Animal> T small(GameTestHelper helper, EntityType<T> type, BlockPos at) {
		T animal = helper.spawnWithNoFreeWill(type, at);
		TinyAnimals.shrink(animal);
		return animal;
	}

	private static void expectHeld(GameTestHelper helper, ServerPlayer player, Item item, int count) {
		ItemStack held = player.getMainHandItem();
		helper.assertTrue(TinyItem.isTiny(held) && TinyItem.grow(held).is(item) && held.getCount() == count,
			"should hold " + count + " tiny " + item + ", not " + held.getCount() + " " + TinyItem.grow(held));
	}

	@GameTest(template = EMPTY, batch = BATCH)
	public static void tinyFoodFeedsTinyAnimalsOnly(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = tiny(helper, 2.5, 2.5);
		Testing.hold(player, Items.WHEAT_SEEDS, 5);

		Chicken big = helper.spawnWithNoFreeWill(EntityType.CHICKEN, MIDDLE);
		player.interactOn(big, InteractionHand.MAIN_HAND);
		helper.assertFalse(big.isInLove(), "a big chicken takes no notice");
		expectHeld(helper, player, Items.WHEAT_SEEDS, 5);

		Chicken grown = small(helper, EntityType.CHICKEN, MIDDLE);
		player.interactOn(grown, InteractionHand.MAIN_HAND);
		helper.assertTrue(grown.isInLove(), "a tiny one is ready to breed");
		expectHeld(helper, player, Items.WHEAT_SEEDS, 4);
		player.interactOn(grown, InteractionHand.MAIN_HAND);
		expectHeld(helper, player, Items.WHEAT_SEEDS, 4);

		Chicken chick = small(helper, EntityType.CHICKEN, MIDDLE);
		chick.setBaby(true);
		int age = chick.getAge();
		player.interactOn(chick, InteractionHand.MAIN_HAND);
		helper.assertTrue(chick.getAge() > age, "a chick grows up sooner");
		expectHeld(helper, player, Items.WHEAT_SEEDS, 3);
		List.of(big, grown, chick).forEach(Entity::discard);
		helper.succeed();
	}

	@GameTest(template = EMPTY, batch = BATCH)
	public static void tinyBonesTameAndTinyMeatHeals(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = tiny(helper, 2.5, 2.5);
		Wolf big = helper.spawnWithNoFreeWill(EntityType.WOLF, MIDDLE);
		Testing.hold(player, Items.BONE, 64);
		for (int i = 0; i < 10; i++) {
			player.interactOn(big, InteractionHand.MAIN_HAND);
		}
		helper.assertFalse(big.isTame(), "a big wolf does not care for a tiny bone");
		expectHeld(helper, player, Items.BONE, 64);

		Wolf wolf = small(helper, EntityType.WOLF, MIDDLE);
		for (int i = 0; i < 64 && !wolf.isTame(); i++) {
			player.interactOn(wolf, InteractionHand.MAIN_HAND);
		}
		helper.assertTrue(wolf.isTame() && player.getUUID().equals(wolf.getOwnerUUID()), "tamed");
		helper.assertTrue(TinyItem.isTiny(player.getMainHandItem()) && player.getMainHandItem().getCount() < 64, "bones used, the rest still tiny");

		wolf.setHealth(5.0F);
		Testing.hold(player, Items.COOKED_BEEF, 2);
		player.interactOn(wolf, InteractionHand.MAIN_HAND);
		helper.assertTrue(wolf.getHealth() > 5.0F, "healed");
		expectHeld(helper, player, Items.COOKED_BEEF, 1);
		big.discard();
		wolf.discard();
		helper.succeed();
	}

	@GameTest(template = EMPTY, batch = BATCH)
	public static void onlyTinyAnimalsSmellTinyFood(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		ServerPlayer player = tiny(helper, 2.5, 2.5);
		Testing.hold(player, Items.WHEAT_SEEDS, 1);
		level.addNewPlayer(player);
		Chicken big = helper.spawnWithNoFreeWill(EntityType.CHICKEN, MIDDLE);
		Chicken little = small(helper, EntityType.CHICKEN, MIDDLE);
		helper.assertFalse(new TemptGoal(big, 1.0, stack -> stack.is(Items.WHEAT_SEEDS), false).canUse(), "not the big chicken");
		helper.assertTrue(new TemptGoal(little, 1.0, stack -> stack.is(Items.WHEAT_SEEDS), false).canUse(), "the tiny chicken");

		Testing.hold(player, Items.WHEAT, 1);
		for (boolean shrink : new boolean[] {false, true}) {
			Goat goat = helper.spawnWithNoFreeWill(EntityType.GOAT, MIDDLE);
			if (shrink) {
				TinyAnimals.shrink(goat);
			}
			TemptingSensor sensor = new TemptingSensor(stack -> stack.is(Items.WHEAT));
			// It only looks once a second.
			for (int tick = 0; tick < 40; tick++) {
				sensor.tick(level, goat);
			}
			helper.assertValueEqual(goat.getBrain().hasMemoryValue(MemoryModuleType.TEMPTING_PLAYER), shrink, "a goat with a brain, tiny: " + shrink);
			goat.discard();
		}
		leave(helper, player);
		big.discard();
		little.discard();
		helper.succeed();
	}

	@GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
	public static void tinyChickensFollowTinyFoodAndBreed(GameTestHelper helper) {
		pen(helper);
		ServerLevel level = helper.getLevel();
		ServerPlayer player = tiny(helper, 3.8, 3.8);
		Testing.hold(player, Items.WHEAT_SEEDS, 2);
		level.addNewPlayer(player);
		Chicken first = helper.spawn(EntityType.CHICKEN, new BlockPos(1, 2, 1));
		Chicken second = helper.spawn(EntityType.CHICKEN, new BlockPos(1, 2, 1));
		TinyAnimals.shrink(first);
		TinyAnimals.shrink(second);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(first.distanceTo(player) < 0.5F && second.distanceTo(player) < 0.5F,
				"they come to the seeds, at " + first.distanceTo(player) + " and " + second.distanceTo(player)))
			.thenExecute(() -> {
				player.interactOn(first, InteractionHand.MAIN_HAND);
				player.interactOn(second, InteractionHand.MAIN_HAND);
				leave(helper, player);
			})
			.thenWaitUntil(() -> helper.assertTrue(
				level.getEntitiesOfClass(Chicken.class, new AABB(helper.absolutePos(MIDDLE)).inflate(3.0), chick -> chick.isBaby() && TinyAnimals.is(chick)).size() == 1,
				"a tiny chick"))
			.thenExecute(() -> level.getEntitiesOfClass(Chicken.class, new AABB(helper.absolutePos(MIDDLE)).inflate(3.0)).forEach(Entity::discard))
			.thenSucceed();
	}

	// Picking up

	private static ItemEntity lying(GameTestHelper helper, ServerPlayer player, ItemStack stack) {
		Vec3 at = player.position();
		ItemEntity item = new ItemEntity(helper.getLevel(), at.x, at.y, at.z, stack, 0.0, 0.0, 0.0);
		item.setNoPickUpDelay();
		helper.getLevel().addFreshEntity(item);
		return item;
	}

	@GameTest(template = EMPTY, batch = BATCH)
	public static void theBigPickUpTinyThingsOnlyCrouching(GameTestHelper helper) {
		floor(helper);
		for (double scale : new double[] {1.0, 4.0}) {
			ServerPlayer player = big(helper, 2.5, 2.5);
			if (scale > 1.0) {
				GiantSize.setScale(player, scale);
				player.refreshDimensions();
			}
			ItemEntity tiny = lying(helper, player, TinyItem.shrink(new ItemStack(Items.DIRT)));
			ItemEntity normal = lying(helper, player, new ItemStack(Items.STICK));
			player.doTick();
			helper.assertTrue(tiny.isAlive(), "left lying at size " + scale);
			helper.assertFalse(normal.isAlive(), "normal things as ever at size " + scale);
			player.setShiftKeyDown(true);
			player.doTick();
			helper.assertFalse(tiny.isAlive(), "picked up crouching at size " + scale);
		}
		ServerPlayer little = tiny(helper, 2.5, 2.5);
		ItemEntity tiny = lying(helper, little, TinyItem.shrink(new ItemStack(Items.DIRT)));
		little.doTick();
		helper.assertFalse(tiny.isAlive(), "tiny players as ever");
		helper.succeed();
	}

	@GameTest(template = EMPTY, batch = BATCH)
	public static void aTinyFriendsThingsStayUntilSomeoneBendsForThem(GameTestHelper helper) {
		floor(helper);
		ServerPlayer friend = tiny(helper, 2.5, 2.5);
		Testing.hold(friend, Items.DIAMOND, 3);
		friend.kill();
		List<ItemEntity> drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(MIDDLE)).inflate(2.0));
		helper.assertValueEqual(drops.size(), 1, "dropped stacks");
		ItemEntity drop = drops.getFirst();
		drop.setNoPickUpDelay();
		ServerPlayer player = big(helper, 2.5, 2.5);
		drop.setPos(player.position());
		player.doTick();
		helper.assertTrue(drop.isAlive(), "walked over");
		player.setShiftKeyDown(true);
		player.doTick();
		helper.assertFalse(drop.isAlive(), "bent down for");
		helper.succeed();
	}

	// Under foot

	private static void put(GameTestHelper helper, Entity entity, double x, double y, double z) {
		entity.setPos(helper.absoluteVec(new Vec3(x, y, z)));
		entity.setOnGround(y == 2.0);
	}

	/** Lets a body get from one spot to another in a tick, and says how the tiny player is going then. */
	private static Vec3 comes(GameTestHelper helper, ServerPlayer small, Entity big, Vec3 from, Vec3 to) {
		put(helper, small, 2.5, 2, 2.5);
		small.setDeltaMovement(Vec3.ZERO);
		put(helper, big, from.x, from.y, from.z);
		small.doTick();
		small.setDeltaMovement(Vec3.ZERO);
		put(helper, big, to.x, to.y, to.z);
		small.doTick();
		return small.getDeltaMovement();
	}

	@GameTest(template = EMPTY, batch = BATCH)
	public static void aStepShovesTheTinyAsideUnhurt(GameTestHelper helper) {
		floor(helper);
		ServerPlayer small = tiny(helper, 2.5, 2.5);
		for (int tick = 0; tick < 65; tick++) {
			small.tick();
		}
		Cow cow = helper.spawnWithNoFreeWill(EntityType.COW, new BlockPos(1, 2, 2));

		Vec3 way = comes(helper, small, cow, new Vec3(1.7, 2, 2.5), new Vec3(2.3, 2, 2.5));
		helper.assertTrue(Math.abs(way.z) > 0.05 && Math.abs(way.x) < 0.02, "to the side of a walking cow, not " + way);
		ticks(small, 30);
		double aside = Math.abs(small.getZ() - helper.absoluteVec(new Vec3(2.5, 2, 2.5)).z);
		helper.assertTrue(aside > 0.25 && aside < 1.5, "out of the way but not far, " + aside);
		helper.assertValueEqual(small.getHealth(), small.getMaxHealth(), "health");

		way = comes(helper, small, cow, new Vec3(2.3, 3, 2.5), new Vec3(2.3, 2, 2.5));
		helper.assertTrue(way.x > 0.05, "away from under a landing cow, not " + way);
		helper.assertValueEqual(small.getHealth(), small.getMaxHealth(), "health");

		way = comes(helper, small, cow, new Vec3(2.3, 2, 2.5), new Vec3(2.3, 2, 2.5));
		helper.assertTrue(way.horizontalDistance() < 0.02, "a cow standing there only nudges, not " + way);

		way = comes(helper, small, cow, new Vec3(1.2, 2, 2.5), new Vec3(1.7, 2, 2.5));
		helper.assertTrue(way.horizontalDistance() < 0.02, "a step beside them is none of their business, " + way);

		cow.setTarget(small);
		way = comes(helper, small, cow, new Vec3(1.7, 2, 2.5), new Vec3(2.3, 2, 2.5));
		helper.assertTrue(way.horizontalDistance() < 0.02, "whoever is after them keeps hold, " + way);
		cow.discard();

		ServerPlayer walker = big(helper, 0.5, 0.5);
		helper.getLevel().addNewPlayer(walker);
		way = comes(helper, small, walker, new Vec3(1.8, 2, 2.5), new Vec3(2.3, 2, 2.5));
		helper.assertTrue(way.horizontalDistance() > 0.05, "a friend's foot too, not " + way);
		leave(helper, walker);
		helper.succeed();
	}
}
