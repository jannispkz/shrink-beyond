package shrinkbeyond.wild;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import shrinkbeyond.Rules;
import shrinkbeyond.interact.Hideouts;
import shrinkbeyond.size.TinyAnimals;
import shrinkbeyond.size.TinySize;

/**
 * Spiders the size of tiny players. They come out where the game would let a normal one, in the dark around someone
 * tiny, with every distance the game uses for that made tiny.
 */
public final class TinyMonsters {

	/** How far from someone tiny they come out: no closer than normal monsters do to anyone, made tiny. */
	private static final double NEAREST = 1.5;
	private static final double FURTHEST = 3.5;
	/** How far up and down there may be something for them to stand on. */
	private static final double HEIGHT = 1.0;
	/** The ones this close count when there are enough of them. */
	private static final double CROWD = 6.0;
	private static final double FORGOTTEN = 8.0;
	private static final int TICKS = 20;
	/** On average one comes out this many seconds after there was room for it. */
	private static final int SECONDS = 20;
	private static final int TRIES = 10;

	private TinyMonsters() {
	}

	public static void register() {
		// The normal ways of a spider are about whole blocks, and lost on a tiny one.
		EntityJoinLevelEvent.BUS.addListener(event -> {
			if (!event.getLevel().isClientSide() && isSpider(event.getEntity())) {
				SpiderWays.teach((Spider) event.getEntity());
			}
		});
		LivingEvent.LivingTickEvent.BUS.addListener(event -> {
			if (event.getEntity() instanceof Spider spider && spider.tickCount % TICKS == 0 && spider.level() instanceof ServerLevel level && isSpider(spider)) {
				leave(level, spider);
			}
		});
		TickEvent.PlayerTickEvent.Post.BUS.addListener(event -> {
			if (event.player() instanceof ServerPlayer player && (player.tickCount + player.getId()) % TICKS == 0 && player.getRandom().nextInt(SECONDS) == 0) {
				comeOut(player);
			}
			if (event.player() instanceof ServerPlayer player && !TinySize.isTiny(player)) {
				stepOnThem(player);
			}
		});
	}

	public static boolean isSpider(Entity entity) {
		return entity instanceof Spider && TinyAnimals.is(entity);
	}

	/** Someone tiny who plays a game where monsters matter. */
	static boolean isPrey(Player player) {
		return TinySize.isTiny(player) && !TinySize.isSpeck(player) && player.isAlive() && !player.isSpectator() && !player.isCreative()
			&& !player.getAbilities().invulnerable;
	}

	/** Lets one out somewhere around this player, when it is dark enough and there are not too many already. */
	@Nullable
	public static Spider comeOut(ServerPlayer player) {
		ServerLevel level = player.level();
		if (!isPrey(player) || level.getDifficulty() == Difficulty.PEACEFUL || !level.getGameRules().get(Rules.TINY_MONSTERS.get())
			|| !level.getGameRules().get(GameRules.SPAWN_MOBS)
			|| level.getEntitiesOfClass(Spider.class, player.getBoundingBox().inflate(CROWD), TinyMonsters::isSpider).size() >= level.getDifficulty().getId()) {
			return null;
		}
		RandomSource random = player.getRandom();
		Spider spider = create(level);
		for (int i = 0; spider != null && i < TRIES; i++) {
			double way = random.nextDouble() * Mth.TWO_PI;
			double far = Mth.nextDouble(random, NEAREST, FURTHEST);
			Vec3 from = player.position().add(Math.cos(way) * far, Mth.nextDouble(random, 0.02, HEIGHT), Math.sin(way) * far);
			Vec3 floor = floor(level, spider, from);
			if (floor != null && isPlaceFor(level, floor, random)) {
				spider.snapTo(floor.x, floor.y, floor.z, random.nextFloat() * 360.0F, 0.0F);
				return level.addFreshEntity(spider) ? spider : null;
			}
		}
		return null;
	}

	/** A tiny spider that is not anywhere yet. */
	@Nullable
	public static Spider create(ServerLevel level) {
		Spider spider = EntityTypes.SPIDER.create(level, EntitySpawnReason.NATURAL);
		if (spider != null) {
			TinyAnimals.shrink(spider);
		}
		return spider;
	}

	/** What is under this spot to stand on, if there is room for it there. */
	@Nullable
	private static Vec3 floor(ServerLevel level, Spider spider, Vec3 from) {
		if (!level.isLoaded(BlockPos.containing(from))) {
			return null;
		}
		spider.setPos(from);
		AABB body = spider.getBoundingBox();
		if (!level.noCollision(spider, body)) {
			return null;
		}
		double drop = Shapes.collide(Direction.Axis.Y, body, level.getBlockCollisions(spider, body.expandTowards(0.0, -2.0 * HEIGHT, 0.0)), -2.0 * HEIGHT);
		return drop <= -2.0 * HEIGHT + 1.0E-6 ? null : from.add(0.0, drop, 0.0);
	}

	/** Where the game has spiders at all, as dark as it wants it for them, and not in front of anyone's feet. */
	private static boolean isPlaceFor(ServerLevel level, Vec3 spot, RandomSource random) {
		BlockPos pos = BlockPos.containing(spot.x, spot.y + 0.01, spot.z);
		return level.environmentAttributes().getValue(EnvironmentAttributes.NATURAL_MOB_SPAWNS, pos).getMobsToSpawn(MobCategory.MONSTER).unwrap().stream()
				.anyMatch(kind -> kind.value().type() == EntityTypes.SPIDER)
			&& level.getFluidState(pos).isEmpty()
			&& !Hideouts.isHidingPlace(level.getBlockState(pos))
			&& Monster.isDarkEnoughToSpawn(level, pos, random)
			&& level.players().stream().noneMatch(player -> !player.isSpectator() && player.position().closerThan(spot, NEAREST));
	}

	/** A foot coming down is the end of them. Whoever sneaks looks where they step. */
	private static void stepOnThem(ServerPlayer player) {
		if (!player.onGround() || player.isSpectator() || player.isSteppingCarefully() || player.isPassenger() || player.getKnownMovement().lengthSqr() < 1.0E-4) {
			return;
		}
		AABB body = player.getBoundingBox();
		double foot = player.getBbWidth() * 0.35;
		AABB feet = new AABB(player.getX() - foot, body.minY - 0.05, player.getZ() - foot, player.getX() + foot, body.minY + 0.1, player.getZ() + foot);
		for (Spider spider : player.level().getEntitiesOfClass(Spider.class, feet, spider -> isSpider(spider) && spider.isAlive())) {
			spider.hurt(player.damageSources().playerAttack(player), 1000.0F);
			player.level().playSound(null, spider.getX(), spider.getY(), spider.getZ(), SoundEvents.SLIME_SQUISH_SMALL, SoundSource.PLAYERS, 0.3F, 1.2F);
		}
	}

	/** They are gone again once nobody tiny is around, like all monsters. */
	private static void leave(ServerLevel level, Spider spider) {
		if (spider.hasCustomName()) {
			return;
		}
		if (!level.getGameRules().get(Rules.TINY_MONSTERS.get())) {
			spider.discard();
		} else if (!spider.isPersistenceRequired() && !spider.isPassenger() && spider.getRandom().nextInt(10) == 0 && near(level, spider, FORGOTTEN).isEmpty()) {
			spider.discard();
		}
	}

	private static List<ServerPlayer> near(ServerLevel level, Entity around, double distance) {
		return level.getPlayers(player -> TinySize.isTiny(player) && player.closerThan(around, distance));
	}
}
