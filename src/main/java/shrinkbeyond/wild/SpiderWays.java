package shrinkbeyond.wild;

import java.util.Comparator;
import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import shrinkbeyond.mixin.MobAccessor;
import shrinkbeyond.size.TinySize;

/**
 * What a tiny spider does. The game finds paths from block to block, which is miles for it, so it goes straight for what
 * it wants and climbs over whatever is in the way, as spiders can. Distances and speeds are the normal ones made tiny.
 */
final class SpiderWays {
	private static final double TINY = TinySize.TINY_SCALE;
	/** How far it sees: a little more than normal spiders for their size, as someone tiny has to come close to see one too. */
	private static final double SIGHT = 1.5;
	/** How far away somebody has to be for it to give up. */
	private static final double CHASE = 2.5;
	/** How far off it knows that somebody is somewhere around. */
	private static final double SCENT = 4.0;
	private static final double REACH = 0.8284 * TINY;
	private static final int BITE_TICKS = 20;

	private SpiderWays() {
	}

	static void teach(Spider spider) {
		((MobAccessor) spider).shrinkbeyond$setMoveControl(new Crawl(spider));
		spider.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(CHASE);
		spider.removeAllGoals(goal -> true);
		spider.targetSelector.removeAllGoals(goal -> true);
		spider.goalSelector.addGoal(1, new FloatGoal(spider));
		spider.goalSelector.addGoal(3, new Leap(spider));
		spider.goalSelector.addGoal(4, new Bite(spider));
		spider.goalSelector.addGoal(5, new Prowl(spider));
		spider.goalSelector.addGoal(6, new LookAtPlayerGoal(spider, Player.class, (float) SIGHT));
		spider.goalSelector.addGoal(6, new RandomLookAroundGoal(spider));
		spider.targetSelector.addGoal(1, new HurtByTargetGoal(spider));
		spider.targetSelector.addGoal(2, new Notice(spider));
	}

	/** Spiders mind their own business in the light. */
	private static boolean isCalm(Spider spider) {
		return spider.getLightLevelDependentMagicValue() >= 0.5F;
	}

	/** Walks straight on without looking at whole blocks, and leaves it to bumping into things to climb them. */
	private static final class Crawl extends MoveControl {
		Crawl(Spider spider) {
			super(spider);
		}

		@Override
		public void tick() {
			if (this.operation != Operation.MOVE_TO) {
				this.mob.setZza(0.0F);
				return;
			}
			this.operation = Operation.WAIT;
			double x = this.wantedX - this.mob.getX();
			double z = this.wantedZ - this.mob.getZ();
			double gap = Math.sqrt(x * x + z * z);
			// Right under what it wants, it keeps facing the wall it climbs.
			if (gap > 0.2 * TINY) {
				float yaw = (float) (Mth.atan2(z, x) * Mth.RAD_TO_DEG) - 90.0F;
				this.mob.setYRot(this.rotlerp(this.mob.getYRot(), yaw, 45.0F));
			} else if (this.wantedY < this.mob.getY() + TINY) {
				this.mob.setZza(0.0F);
				return;
			}
			Vec3 ahead = this.mob.position().add(Vec3.directionFromRotation(0.0F, this.mob.getYRot()).scale(2.0 * TINY));
			if (this.mob.level().getFluidState(BlockPos.containing(ahead)).is(FluidTags.LAVA)) {
				this.mob.setZza(0.0F);
				return;
			}
			this.mob.setSpeed((float) (this.speedModifier * this.mob.getAttributeValue(Attributes.MOVEMENT_SPEED)));
		}
	}

	/** Sees somebody tiny in the dark. */
	private static final class Notice extends TargetGoal {
		private final Spider spider;

		Notice(Spider spider) {
			super(spider, true);
			this.spider = spider;
			this.setFlags(EnumSet.of(Goal.Flag.TARGET));
		}

		@Override
		public boolean canUse() {
			if (this.spider.getRandom().nextInt(5) != 0 || isCalm(this.spider)) {
				return false;
			}
			this.targetMob = this.spider.level().players().stream().filter(this::notices)
				.min(Comparator.comparingDouble(this.spider::distanceToSqr)).orElse(null);
			return this.targetMob != null;
		}

		private boolean notices(Player player) {
			// Sneaking, being invisible and wearing the right head help as they do for anyone.
			double sight = SIGHT * player.getVisibilityPercent((ServerLevel) this.spider.level(), this.spider) / TinySize.NOTICED;
			return TinyMonsters.isPrey(player) && this.spider.distanceToSqr(player) < sight * sight
				&& this.spider.canAttack(player) && this.spider.getSensing().hasLineOfSight(player);
		}

		@Override
		public void start() {
			this.spider.setTarget(this.targetMob);
			super.start();
		}
	}

	/** Comes after them and bites. Out of sight, it goes to where it saw them last. */
	private static final class Bite extends Goal {
		private final Spider spider;
		@Nullable
		private Vec3 seen;
		private int rest;

		Bite(Spider spider) {
			this.spider = spider;
			this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			LivingEntity target = this.spider.getTarget();
			return target != null && target.isAlive() && !this.spider.isVehicle();
		}

		@Override
		public boolean canContinueToUse() {
			if (isCalm(this.spider) && this.spider.getRandom().nextInt(100) == 0) {
				this.spider.setTarget(null);
			}
			return this.canUse();
		}

		@Override
		public void start() {
			this.seen = null;
			this.rest = 0;
			this.spider.setAggressive(true);
		}

		@Override
		public void stop() {
			this.spider.setAggressive(false);
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void tick() {
			LivingEntity target = this.spider.getTarget();
			if (target == null) {
				return;
			}
			this.rest = Math.max(0, this.rest - 1);
			boolean sees = this.spider.getSensing().hasLineOfSight(target);
			if (sees || this.seen == null) {
				this.seen = target.position();
			}
			this.spider.getLookControl().setLookAt(this.seen.x, this.seen.y + target.getEyeHeight(), this.seen.z, 30.0F, 30.0F);
			this.spider.getMoveControl().setWantedPosition(this.seen.x, this.seen.y, this.seen.z, 1.0);
			AABB reach = this.spider.getBoundingBox().inflate(REACH, 0.2 * TINY, REACH);
			if (this.rest == 0 && sees && reach.intersects(target.getBoundingBox())) {
				this.rest = BITE_TICKS;
				this.spider.swingForAttack(InteractionHand.MAIN_HAND);
				this.spider.doHurtTarget((ServerLevel) this.spider.level(), target);
			}
		}
	}

	/** Jumps the last bit, from two to four of its own blocks away. */
	private static final class Leap extends Goal {
		private final Spider spider;

		Leap(Spider spider) {
			this.spider = spider;
			this.setFlags(EnumSet.of(Goal.Flag.JUMP, Goal.Flag.MOVE));
		}

		@Override
		public boolean canUse() {
			LivingEntity target = this.spider.getTarget();
			if (target == null || !this.spider.onGround()) {
				return false;
			}
			double gap = this.spider.distanceTo(target) / TINY;
			return gap >= 2.0 && gap <= 4.0 && this.spider.getRandom().nextInt(reducedTickDelay(5)) == 0;
		}

		@Override
		public boolean canContinueToUse() {
			return !this.spider.onGround();
		}

		@Override
		public void start() {
			Vec3 way = this.spider.getTarget().position().subtract(this.spider.position()).multiply(1.0, 0.0, 1.0);
			way = way.lengthSqr() > 1.0E-7 ? way.normalize().scale(0.4 * TINY).add(this.spider.getDeltaMovement().scale(0.2)) : way;
			this.spider.setDeltaMovement(way.x, 0.4 * TINY, way.z);
		}
	}

	/** Wanders about, every other time a little closer to someone it only knows to be around. */
	private static final class Prowl extends Goal {
		private final Spider spider;
		private Vec3 to = Vec3.ZERO;
		private int ticks;

		Prowl(Spider spider) {
			this.spider = spider;
			this.setFlags(EnumSet.of(Goal.Flag.MOVE));
		}

		@Override
		public boolean canUse() {
			RandomSource random = this.spider.getRandom();
			if (random.nextInt(reducedTickDelay(50)) != 0) {
				return false;
			}
			Vec3 here = this.spider.position();
			double way = random.nextDouble() * Mth.TWO_PI;
			Player near = random.nextBoolean() && !isCalm(this.spider) ? this.spider.level().getNearestPlayer(
				here.x, here.y, here.z, SCENT, player -> player instanceof Player someone && TinyMonsters.isPrey(someone)
			) : null;
			if (near != null) {
				Vec3 gap = near.position().subtract(here);
				way = Mth.atan2(gap.z, gap.x) + (random.nextDouble() - 0.5);
			}
			double far = Mth.nextDouble(random, 4.0, 12.0) * TINY;
			this.to = here.add(Math.cos(way) * far, 0.0, Math.sin(way) * far);
			return this.spider.level().getFluidState(BlockPos.containing(this.to)).isEmpty();
		}

		@Override
		public void start() {
			this.ticks = 0;
		}

		@Override
		public boolean canContinueToUse() {
			return this.ticks < 100 && this.to.subtract(this.spider.position()).horizontalDistance() > TINY;
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void tick() {
			this.ticks++;
			this.spider.getMoveControl().setWantedPosition(this.to.x, this.to.y, this.to.z, 0.8);
		}
	}
}
