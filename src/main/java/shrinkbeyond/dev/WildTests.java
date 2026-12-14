package shrinkbeyond.dev;

import net.minecraft.world.entity.animal.rabbit.Rabbit;
import static shrinkbeyond.dev.Testing.EMPTY;

import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.Rules;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinyOrbs;
import shrinkbeyond.wild.Hiding;
import shrinkbeyond.wild.Rides;
import shrinkbeyond.wild.TinyMonsters;

/** Small spiders, hiding from monsters, and the animals that carry tiny players. Each has a batch of its own. */
@GameTestNamespace(ShrinkBeyond.ID)
public class WildTests {
	/** A dark box with three by three blocks of room in it, three high. */
	private static void cellar(GameTestHelper helper) {
		for (BlockPos pos : BlockPos.betweenClosed(0, 1, 0, 4, 5, 4)) {
			boolean wall = pos.getX() % 4 == 0 || pos.getZ() % 4 == 0 || pos.getY() == 1 || pos.getY() == 5;
			helper.setBlock(pos, wall ? Blocks.STONE : Blocks.AIR);
		}
	}

	private static void floor(GameTestHelper helper) {
		for (BlockPos pos : BlockPos.betweenClosed(0, 1, 0, 4, 1, 4)) {
			helper.setBlock(pos, Blocks.STONE);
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

	private static void leave(GameTestHelper helper, ServerPlayer player) {
		helper.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
		helper.getLevel().getEntitiesOfClass(Entity.class, new AABB(helper.absolutePos(new BlockPos(2, 3, 2))).inflate(4.0), entity -> !(entity instanceof ServerPlayer))
			.forEach(Entity::discard);
	}

	private static Spider spider(GameTestHelper helper, Vec3 at) {
		Spider spider = TinyMonsters.create(helper.getLevel());
		spider.setPos(helper.absoluteVec(at));
		helper.getLevel().addFreshEntity(spider);
		return spider;
	}

	@GameTest(structure = EMPTY, environment = "spiderbite", maxTicks = 400)
	public static void aTinySpiderComesAfterTheTinyInTheDark(GameTestHelper helper) {
		cellar(helper);
		ServerPlayer player = join(helper, Testing.tiny(helper, new Vec3(1.5, 2, 1.5), Items.AIR));
		Spider[] spider = {null};
		helper.startSequence()
			.thenIdle(20)
			.thenExecute(() -> spider[0] = spider(helper, new Vec3(2.5, 2, 1.8)))
			.thenWaitUntil(() -> helper.assertTrue(player.getHealth() < 20.0F,
				"a bite, it is " + spider[0].position().distanceTo(player.position()) + " away, after " + spider[0].getTarget() + " in " + spider[0].getLightLevelDependentMagicValue()))
			.thenExecute(() -> {
				helper.assertTrue(player.getHealth() >= 17.0F, "as hard as a normal spider, " + player.getHealth());
				leave(helper, player);
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, environment = "spiderclimb", maxTicks = 600)
	public static void aTinySpiderClimbsUpToThem(GameTestHelper helper) {
		cellar(helper);
		helper.setBlock(new BlockPos(1, 2, 1), Blocks.STONE);
		ServerPlayer player = join(helper, Testing.tiny(helper, new Vec3(1.85, 3, 1.85), Items.AIR));
		Spider[] spider = {null};
		helper.startSequence()
			.thenIdle(20)
			.thenExecute(() -> {
				spider[0] = spider(helper, new Vec3(2.4, 2, 2.4));
				spider[0].setTarget(player);
			})
			.thenWaitUntil(() -> helper.assertTrue(player.getHealth() < 20.0F, "a bite, it is at " + helper.relativeVec(spider[0].position())))
			.thenExecute(() -> leave(helper, player))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY)
	public static void aTinySpiderIsWorthATinyOrb(GameTestHelper helper) {
		floor(helper);
		Spider spider = spider(helper, new Vec3(2.5, 2, 2.5));
		ServerPlayer player = Testing.tiny(helper, new Vec3(1.5, 2, 1.5), Items.AIR);
		spider.hurtServer(helper.getLevel(), player.damageSources().playerAttack(player), 1000.0F);
		helper.succeedWhen(() -> {
			List<ExperienceOrb> orbs = helper.getLevel().getEntitiesOfClass(ExperienceOrb.class, new AABB(helper.absolutePos(new BlockPos(2, 2, 2))).inflate(2.0));
			helper.assertTrue(orbs.size() == 1 && TinyOrbs.is(orbs.getFirst()), "one tiny orb, not " + orbs);
			helper.assertTrue(orbs.getFirst().getValue() == 1, "worth the least there is, not " + orbs.getFirst().getValue());
			helper.assertTrue(orbs.getFirst().getBbWidth() < 0.05F, "as small as it looks, " + orbs.getFirst().getBbWidth());
			orbs.getFirst().discard();
		});
	}

	@GameTest(structure = EMPTY, environment = "spidercalm", maxTicks = 400)
	public static void aTinySpiderMindsItsOwnBusinessInTheLight(GameTestHelper helper) {
		cellar(helper);
		helper.setBlock(new BlockPos(1, 1, 2), Blocks.GLOWSTONE);
		ServerPlayer player = join(helper, Testing.tiny(helper, new Vec3(1.5, 2, 1.5), Items.AIR));
		helper.startSequence()
			.thenIdle(20)
			.thenExecute(() -> spider(helper, new Vec3(2.0, 2, 1.8)))
			.thenExecuteFor(150, () -> helper.assertTrue(player.getHealth() == 20.0F, "left alone"))
			.thenExecute(() -> leave(helper, player))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, environment = "spidersout", maxTicks = 200)
	public static void tinySpidersComeOutInTheDark(GameTestHelper helper) {
		cellar(helper);
		ServerLevel level = helper.getLevel();
		ServerPlayer player = join(helper, Testing.tiny(helper, new Vec3(1.2, 2, 1.2), Items.AIR));
		helper.startSequence()
			.thenIdle(20)
			.thenExecute(() -> {
				level.getGameRules().set(GameRules.SPAWN_MOBS, true, level.getServer());
				Spider spider = null;
				for (int i = 0; i < 200 && spider == null; i++) {
					spider = TinyMonsters.comeOut(player);
				}
				helper.assertTrue(spider != null, "one should come out");
				helper.assertTrue(TinyMonsters.isSpider(spider) && spider.getBbWidth() < 0.1F, "a tiny one, " + spider.getBbWidth());
				helper.assertTrue(spider.distanceTo(player) >= 1.5, "not right next to them, " + spider.distanceTo(player));
				helper.assertTrue(level.noCollision(spider) && !level.noCollision(spider, spider.getBoundingBox().move(0.0, -0.01, 0.0)), "on the floor");
				for (int i = 0; i < 500; i++) {
					TinyMonsters.comeOut(player);
				}
				int all = level.getEntitiesOfClass(Spider.class, player.getBoundingBox().inflate(6.0)).size();
				helper.assertTrue(all == level.getDifficulty().getId(), "no more than a few, " + all);
				level.getEntitiesOfClass(Spider.class, player.getBoundingBox().inflate(6.0)).forEach(Entity::discard);
				level.getGameRules().set(Rules.TINY_MONSTERS.get(), false, level.getServer());
				for (int i = 0; i < 200; i++) {
					helper.assertTrue(TinyMonsters.comeOut(player) == null, "none with the rule off");
				}
				level.getGameRules().set(Rules.TINY_MONSTERS.get(), true, level.getServer());
				// One little torch keeps them all away.
				PixelLevel pixels = new PixelLevel(level);
				pixels.set(BlockPos.containing(helper.absoluteVec(new Vec3(1.1, 2, 1.1)).scale(16.0)), Pixel.built(Blocks.TORCH.defaultBlockState()));
				helper.assertTrue(pixels.write(), "a little torch");
			})
			.thenIdle(20)
			.thenExecute(() -> {
				for (int i = 0; i < 500; i++) {
					helper.assertTrue(TinyMonsters.comeOut(player) == null, "none by torchlight");
				}
				level.getGameRules().set(GameRules.SPAWN_MOBS, false, level.getServer());
				leave(helper, player);
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, environment = "spiderdrops")
	public static void aTinySpiderLeavesTinyThings(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = Testing.tiny(helper, new Vec3(2.5, 2, 2.5), Items.AIR);
		for (int i = 0; i < 20; i++) {
			spider(helper, new Vec3(2.5, 2, 2.6)).hurt(player.damageSources().playerAttack(player), 100.0F);
		}
		var items = helper.getLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(2.0));
		helper.assertTrue(!items.isEmpty(), "string and eyes");
		for (ItemEntity item : items) {
			helper.assertTrue(TinyItem.isTiny(item.getItem()) && (TinyItem.grow(item.getItem()).is(Items.STRING) || TinyItem.grow(item.getItem()).is(Items.SPIDER_EYE)), "tiny, " + item.getItem());
			item.discard();
		}
		helper.succeed();
	}

	@GameTest(structure = EMPTY, environment = "spidersteps")
	public static void bigFeetAreTheEndOfATinySpider(GameTestHelper helper) {
		floor(helper);
		ServerPlayer big = join(helper, Testing.survivor(helper, new Vec3(1.5, 2, 2.5), Items.AIR));
		ServerPlayer small = join(helper, Testing.tiny(helper, new Vec3(3.4, 2, 2.5), Items.AIR));
		Spider spider = spider(helper, new Vec3(2.5, 2, 2.5));

		heard(big);
		heard(small);
		spider.playAmbientSound();
		helper.assertValueEqual(heard(small), 1L, "calls heard by someone tiny");
		helper.assertValueEqual(heard(big), 0L, "calls heard by someone big");

		step(big, Vec3.ZERO);
		helper.assertTrue(spider.isAlive(), "they stand beside it");
		Testing.move(helper, big, new Vec3(2.45, 2, 2.5));
		big.setShiftKeyDown(true);
		step(big, new Vec3(0.1, 0, 0));
		helper.assertTrue(spider.isAlive(), "they look where they step");
		big.setShiftKeyDown(false);
		Testing.move(helper, small, new Vec3(2.5, 2, 2.5));
		step(small, new Vec3(0.1, 0, 0));
		helper.assertTrue(spider.isAlive(), "someone tiny weighs too little");
		step(big, new Vec3(0.1, 0, 0));
		helper.assertFalse(spider.isAlive(), "stepped on");
		leave(helper, small);
		leave(helper, big);
		helper.succeed();
	}

	private static void step(ServerPlayer player, Vec3 way) {
		player.setOnGround(true);
		player.setKnownMovement(way);
		player.tick();
		player.doTick();
	}

	/** How many spider sounds reached this player since the last time. */
	private static long heard(ServerPlayer player) {
		var messages = ((EmbeddedChannel) player.connection.getConnection().channel()).outboundMessages();
		long spiders = messages.stream()
			.filter(message -> message instanceof ClientboundSoundPacket packet && packet.getSound().value().location().getPath().contains("spider.ambient"))
			.count();
		messages.clear();
		return spiders;
	}

	@GameTest(structure = EMPTY, environment = "hiding", maxTicks = 400)
	public static void monstersLoseTheTinyInTheGrass(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(new BlockPos(3, 1, 2), Blocks.GRASS_BLOCK);
		helper.setBlock(new BlockPos(3, 2, 2), Blocks.SHORT_GRASS);
		Husk husk = helper.spawn(EntityTypes.HUSK, new BlockPos(0, 2, 2));
		husk.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.0);
		ServerPlayer player = join(helper, Testing.tiny(helper, new Vec3(2.2, 2, 2.5), Items.AIR));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(husk.getTarget() == player, "it should notice them in the open"))
			.thenExecuteFor(60, () -> helper.assertTrue(husk.getTarget() == player, "and keep after them"))
			.thenExecute(() -> {
				Testing.move(helper, player, new Vec3(3.5, 2, 2.5));
				helper.assertTrue(Hiding.isLost(husk, player), "lost in the grass");
				player.setSprinting(true);
				helper.assertTrue(!Hiding.isLost(husk, player), "but not while they run");
				player.setSprinting(false);
				ServerPlayer big = Testing.survivor(helper, new Vec3(3.5, 2, 2.5), Items.AIR);
				helper.assertTrue(!Hiding.isLost(husk, big), "grass hides nobody big");
			})
			.thenIdle(45)
			.thenExecute(() -> helper.assertTrue(husk.getTarget() == null, "soon given up"))
			.thenExecuteFor(60, () -> helper.assertTrue(husk.getTarget() == null, "and not found again"))
			.thenExecute(() -> leave(helper, player))
			.thenSucceed();
	}

	private static void click(ServerPlayer player, Entity target) {
		player.interactOn(target, InteractionHand.MAIN_HAND, Vec3.ZERO);
	}

	/** Feeds one until it is won over, rides it, and gets down again. */
	private static void ride(GameTestHelper helper, EntityType<? extends Animal> type, Item food) {
		floor(helper);
		Animal animal = helper.spawn(type, new BlockPos(2, 2, 2));
		ServerPlayer player = join(helper, Testing.tiny(helper, new Vec3(2.5, 2, 2.1), Items.AIR));
		click(player, animal);
		helper.assertTrue(player.getVehicle() == null, "a stranger gets no ride");
		Testing.hold(player, food, 64);
		for (int i = 0; i < 20; i++) {
			click(player, animal);
		}
		helper.assertTrue(!Rides.isFriend(animal, player) && player.getMainHandItem().getCount() == 64, "tiny food is nothing to it");
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(food, 64));
		for (int i = 0; i < 64 && !Rides.isFriend(animal, player); i++) {
			click(player, animal);
		}
		helper.assertTrue(Rides.isFriend(animal, player), "won over");
		helper.assertTrue(player.getMainHandItem().getCount() < 64, "with food");
		helper.assertTrue(player.getVehicle() == null, "feeding is not getting on");
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		ServerPlayer big = Testing.survivor(helper, new Vec3(2.5, 2, 1.5), Items.AIR);
		Rides.befriend(animal, big);
		click(big, animal);
		helper.assertTrue(big.getVehicle() == null, "too big");
		click(player, animal);
		helper.assertTrue(player.getVehicle() == animal && animal.getControllingPassenger() == player, "up and steering");
		Vec3 start = animal.position();
		// A rabbit's head sticks out of the box that says how big it is.
		double top = animal instanceof Rabbit ? 0.15 : 0.03;
		helper.startSequence()
			.thenExecuteFor(100, () -> {
				helper.assertTrue(player.getVehicle() == animal && animal.isAlive(), "still on it");
				helper.assertTrue(animal.position().subtract(start).horizontalDistance() < 0.1, "it goes nowhere by itself, " + animal.position().subtract(start));
				animal.positionRider(player);
				helper.assertTrue(player.getY() > animal.getY() + 0.3 && player.getY() < animal.getBoundingBox().maxY + top, "on its back, " + (player.getY() - animal.getY()));
			})
			.thenExecute(() -> {
				player.stopRiding();
				helper.assertTrue(animal.getControllingPassenger() == null, "free again");
				leave(helper, player);
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, environment = "riderabbit", maxTicks = 200)
	public static void aRabbitCarriesItsTinyFriend(GameTestHelper helper) {
		ride(helper, EntityTypes.RABBIT, Items.CARROT);
	}

	@GameTest(structure = EMPTY, environment = "ridechicken", maxTicks = 200)
	public static void aChickenCarriesItsTinyFriend(GameTestHelper helper) {
		ride(helper, EntityTypes.CHICKEN, Items.WHEAT_SEEDS);
	}

	@GameTest(structure = EMPTY, environment = "ridebee", maxTicks = 200)
	public static void aBeeCarriesItsTinyFriend(GameTestHelper helper) {
		ride(helper, EntityTypes.BEE, Items.POPPY);
	}

	@GameTest(structure = EMPTY, environment = "ridebreed")
	public static void friendsCanStillBeFedToBreed(GameTestHelper helper) {
		floor(helper);
		Animal rabbit = helper.spawn(EntityTypes.RABBIT, new BlockPos(2, 2, 2));
		ServerPlayer player = Testing.tiny(helper, new Vec3(2.5, 2, 2.1), Items.AIR);
		Rides.befriend(rabbit, player);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.CARROT, 4));
		click(player, rabbit);
		helper.assertTrue(rabbit.isInLove() && player.getVehicle() == null, "a normal carrot is for love");
		click(player, rabbit);
		helper.assertTrue(player.getVehicle() == rabbit, "and then it is time for a ride");
		player.stopRiding();
		rabbit.discard();
		helper.succeed();
	}
}
