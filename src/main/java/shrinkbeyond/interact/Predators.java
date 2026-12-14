package shrinkbeyond.interact;

import java.util.EnumSet;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.behavior.BehaviorUtils;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.feline.CatSoundVariants;
import net.minecraft.world.entity.animal.fox.Fox;
import net.minecraft.world.entity.animal.feline.Ocelot;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.Sounds;
import shrinkbeyond.mixin.FoxTrustAccessor;
import shrinkbeyond.mixin.OcelotTrustAccessor;
import shrinkbeyond.size.TinySize;

/**
 * Frogs, wild cats, ocelots and foxes take a tiny player for something to catch. A frog gets them with its tongue and
 * spits them out again, the others pounce once. Either way it never takes the last of their health, and everyone leaves them
 * alone for a while afterwards.
 */
public final class Predators {
	/** The game time until which someone who was just caught is left alone. */
	private static final String LEFT_ALONE_UNTIL = "shrinkbeyond.left_alone_until";
	private static final int LEFT_ALONE_TICKS = 600;
	/** How long a hunter loses interest, after catching someone and after giving up on them. */
	private static final int REST_TICKS = 1200;
	private static final int GIVE_UP_TICKS = 200;
	private static final int LOOK_TICKS = 10;
	private static final SoundEvent HISS =
		Sounds.of(SoundEvents.CAT_SOUNDS.get(CatSoundVariants.SoundSet.CLASSIC).adultSounds().hissSound());

	private Predators() {
	}

	static void register() {
		EntityJoinLevelEvent.BUS.addListener(event -> {
			if (event.getLevel().isClientSide()) {
				return;
			}
			if (event.getEntity() instanceof Frog frog) {
				frog.goalSelector.addGoal(0, new Tongue(frog));
			} else if (event.getEntity() instanceof Cat || event.getEntity() instanceof Ocelot || event.getEntity() instanceof Fox) {
				// Ahead of running away from players, which wild ones do the rest of the time.
				Animal hunter = (Animal) event.getEntity();
				hunter.goalSelector.addGoal(3, new Pounce(hunter));
			}
		});
	}

	/** Whether this one is there to be caught: tiny, out in the open and playing a game where things can hurt. */
	private static boolean isPrey(Mob hunter, Player player) {
		return player.level() == hunter.level() && hunter.level().getDifficulty() != Difficulty.PEACEFUL
			&& player.isAlive() && TinySize.isTiny(player) && !TinySize.isSpeck(player)
			&& !player.isSpectator() && !player.isCreative() && !player.getAbilities().invulnerable
			&& !player.isPassenger() && !player.isInvisible() && !Hideouts.isHidden(player)
			&& player.getPersistentData().getLongOr(LEFT_ALONE_UNTIL, 0L) <= hunter.level().getGameTime()
			&& hunter.getSensing().hasLineOfSight(player);
	}

	/** Takes a little health, but never the last of it, also where the difficulty makes blows harder. */
	private static void nip(Mob hunter, Player player, float damage) {
		float most = (player.getHealth() - 1.0F) / 1.5F;
		if (most > 0.0F) {
			player.hurt(hunter.damageSources().mobAttack(hunter), Math.min(damage, most));
		}
		player.getPersistentData().putLong(LEFT_ALONE_UNTIL, hunter.level().getGameTime() + LEFT_ALONE_TICKS);
	}

	/** Watches for someone tiny, comes after them for a while, and does its thing once. */
	private abstract static class Hunt extends Goal {
		protected final Mob hunter;
		private final double sight;
		@Nullable
		protected Player prey;
		protected int ticks;
		protected boolean caught;
		private long restUntil;
		private long nextLook;

		Hunt(Mob hunter, double sight) {
			this.hunter = hunter;
			this.sight = sight;
		}

		/** Whether this one is in the mood and in a state to hunt at all. */
		abstract boolean isUpToIt();

		@Override
		public boolean canUse() {
			long now = this.hunter.level().getGameTime();
			if (now < this.restUntil || now < this.nextLook) {
				return false;
			}
			this.nextLook = now + LOOK_TICKS;
			if (!this.isUpToIt()) {
				return false;
			}
			this.prey = this.hunter.level().players().stream()
				.filter(player -> this.notices(player) && isPrey(this.hunter, player))
				.min((first, second) -> Double.compare(this.hunter.distanceToSqr(first), this.hunter.distanceToSqr(second)))
				.orElse(null);
			return this.prey != null;
		}

		/** Someone who sneaks is only seen from half as far. */
		protected boolean notices(Player player) {
			double reach = player.isShiftKeyDown() ? this.sight / 2.0 : this.sight;
			return this.hunter.distanceToSqr(player) < reach * reach;
		}

		@Override
		public boolean canContinueToUse() {
			return !this.caught && this.ticks < GIVE_UP_TICKS && this.prey != null && isPrey(this.hunter, this.prey)
				&& this.hunter.distanceToSqr(this.prey) < 2.25 * this.sight * this.sight;
		}

		@Override
		public void start() {
			this.ticks = 0;
			this.caught = false;
		}

		@Override
		public void stop() {
			this.restUntil = this.hunter.level().getGameTime() + (this.caught ? REST_TICKS : GIVE_UP_TICKS);
			this.prey = null;
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}
	}

	/** A frog comes closer, shoots out its tongue, holds on for a moment and spits them out. */
	private static final class Tongue extends Hunt {
		private static final double REACH = 1.75;
		private static final int AIM_TICKS = 20;
		private static final int PULL_TICKS = 8;
		private static final int SPIT_TICKS = 18;

		private final Frog frog;
		/** How long the tongue has been out, or -1 while it is not. */
		private int out = -1;

		Tongue(Frog frog) {
			super(frog, 6.0);
			this.frog = frog;
		}

		@Override
		boolean isUpToIt() {
			Pose pose = this.frog.getPose();
			return !this.frog.isBaby() && (pose == Pose.STANDING || pose == Pose.SWIMMING)
				&& !this.frog.getBrain().hasMemoryValue(MemoryModuleType.ATTACK_TARGET);
		}

		@Override
		public boolean canContinueToUse() {
			if (this.out < 0) {
				return super.canContinueToUse();
			}
			// What is on the tongue does not get away, unless something else takes them.
			return this.out < SPIT_TICKS && this.prey != null && this.prey.isAlive() && this.prey.level() == this.frog.level()
				&& !this.prey.isSpectator() && !this.prey.isCreative() && !this.prey.isPassenger() && this.frog.distanceToSqr(this.prey) < 16.0;
		}

		@Override
		public void start() {
			super.start();
			this.out = -1;
		}

		@Override
		public void tick() {
			Player prey = this.prey;
			if (prey == null) {
				return;
			}
			this.ticks++;
			if (this.out < 0) {
				BehaviorUtils.lookAtEntity(this.frog, prey);
				if (this.ticks >= AIM_TICKS && this.frog.distanceToSqr(prey) < REACH * REACH) {
					this.out = 0;
					this.frog.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
					this.frog.setTongueTarget(prey);
					this.frog.setPose(Pose.USING_TONGUE);
					this.play(SoundEvents.FROG_TONGUE);
				} else if (this.ticks % LOOK_TICKS == 1) {
					this.frog.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(prey.position(), 1.0F, 1));
				}
				return;
			}

			this.out++;
			Vec3 forward = Vec3.directionFromRotation(0.0F, this.frog.yBodyRot);
			if (this.out < SPIT_TICKS) {
				Vec3 mouth = this.frog.position().add(forward.scale(0.25)).add(0.0, 0.2, 0.0);
				Vec3 pull = mouth.subtract(prey.position()).scale(0.35);
				fling(prey, pull.length() > 0.35 ? pull.normalize().scale(0.35) : pull);
				if (this.out == PULL_TICKS) {
					this.play(SoundEvents.FROG_EAT);
					nip(this.frog, prey, 1.0F);
				}
			} else {
				fling(prey, forward.scale(0.15).add(0.0, 0.04, 0.0));
				this.play(SoundEvents.LLAMA_SPIT);
				this.caught = true;
			}
		}

		@Override
		public void stop() {
			if (this.out >= 0) {
				// Once the tongue is out it is a catch, however it ends.
				this.caught = true;
				this.frog.eraseTongueTarget();
				if (this.frog.getPose() == Pose.USING_TONGUE) {
					this.frog.setPose(Pose.STANDING);
				}
				this.out = -1;
			}
			this.frog.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
			super.stop();
		}

		/** A player's own game does their moving, so it has to be told. */
		private static void fling(Player player, Vec3 speed) {
			player.setDeltaMovement(speed);
			player.syncVelocity = true;
		}

		private void play(SoundEvent sound) {
			this.frog.level().playSound(null, this.frog, sound, this.frog.getSoundSource(), 1.0F, 1.0F);
		}
	}

	/** A cat, ocelot or fox creeps up, jumps the last bit and gets one swipe in. */
	private static final class Pounce extends Hunt {
		private static final int CREEP_TICKS = 20;

		private final Animal animal;
		private boolean leapt;

		Pounce(Animal hunter) {
			super(hunter, 8.0);
			this.animal = hunter;
			this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK, Goal.Flag.JUMP));
		}

		/** Tame cats and trusting ocelots leave their friends be, and sleepers are left asleep. */
		@Override
		boolean isUpToIt() {
			if (this.hunter instanceof Cat cat) {
				return !cat.isBaby() && !cat.isTame();
			}
			// An ocelot that has come to trust people trusts all of them.
			if (this.hunter instanceof Ocelot ocelot) {
				return !ocelot.isBaby() && !((OcelotTrustAccessor) ocelot).shrinkbeyond$isTrusting();
			}
			Fox fox = (Fox) this.hunter;
			return !fox.isBaby() && !fox.isSleeping() && !fox.isFaceplanted() && fox.getTarget() == null;
		}

		/** Someone who comes with a treat, or whom a fox trusts, is a friend. */
		@Override
		protected boolean notices(Player player) {
			return super.notices(player) && !this.animal.isFood(player.getMainHandItem()) && !this.animal.isFood(player.getOffhandItem())
				&& !(this.hunter instanceof FoxTrustAccessor fox && fox.shrinkbeyond$trusts(player));
		}

		@Override
		public void start() {
			super.start();
			this.leapt = false;
		}

		@Override
		public void tick() {
			Player prey = this.prey;
			if (prey == null) {
				return;
			}
			this.ticks++;
			this.hunter.getLookControl().setLookAt(prey, 30.0F, 30.0F);
			if (this.ticks >= CREEP_TICKS && this.hunter.isWithinMeleeAttackRange(prey)) {
				this.hunter.playSound(this.hunter instanceof Fox ? SoundEvents.FOX_BITE : HISS, 1.0F, 1.0F);
				nip(this.hunter, prey, 2.0F);
				this.caught = true;
			} else if (this.ticks >= CREEP_TICKS && !this.leapt && this.hunter.onGround() && this.hunter.distanceToSqr(prey) < 6.25) {
				Vec3 way = prey.position().subtract(this.hunter.position()).multiply(1.0, 0.0, 1.0).normalize().scale(0.4);
				this.hunter.setDeltaMovement(way.add(0.0, 0.35, 0.0));
				this.leapt = true;
			} else if (this.ticks % LOOK_TICKS == 1) {
				this.hunter.getNavigation().moveTo(prey, 0.8);
				this.leapt = false;
			}
		}

		@Override
		public void stop() {
			this.hunter.getNavigation().stop();
			super.stop();
		}
	}
}
