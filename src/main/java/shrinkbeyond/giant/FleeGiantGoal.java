package shrinkbeyond.giant;

import java.util.EnumSet;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Animals and villagers run from someone as tall as a house, unless they come crouching. Pets stay with their owner,
 * and whoever is on a lead, sitting, trading or angry stays too.
 */
public final class FleeGiantGoal extends Goal {
	/** How long one dash lasts at most. */
	private static final int DASH = 100;

	private final PathfinderMob mob;
	/** Villagers and some animals walk where their memory says. The others are told directly. */
	private final boolean remembers;
	private final float speed;
	private Player giant;
	private WalkTarget to;
	private long until;

	FleeGiantGoal(PathfinderMob mob) {
		this.mob = mob;
		this.remembers = mob.getBrain().checkMemory(MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED);
		this.speed = mob instanceof AbstractVillager ? 0.75F : 1.35F;
		this.setFlags(EnumSet.of(Goal.Flag.MOVE));
	}

	@Override
	public boolean canUse() {
		if (!this.isFree()) {
			return false;
		}
		this.giant = null;
		for (Player player : this.mob.level().players()) {
			if (this.isScaredOf(player) && (this.giant == null || player.distanceToSqr(this.mob) < this.giant.distanceToSqr(this.mob))) {
				this.giant = player;
			}
		}
		if (this.giant == null) {
			return false;
		}
		Vec3 away = DefaultRandomPos.getPosAway(this.mob, 16, 7, this.giant.position());
		if (away == null || this.giant.distanceToSqr(away) < this.giant.distanceToSqr(this.mob)) {
			return false;
		}
		this.to = new WalkTarget(away, this.speed, 0);
		return true;
	}

	@Override
	public boolean canContinueToUse() {
		return this.isFree() && this.isScaredOf(this.giant) && this.mob.level().getGameTime() < this.until
			&& (this.remembers ? !this.to.getTarget().currentBlockPosition().equals(this.mob.blockPosition()) : !this.mob.getNavigation().isDone());
	}

	@Override
	public void start() {
		this.until = this.mob.level().getGameTime() + DASH;
		if (this.remembers) {
			this.mob.getBrain().setMemory(MemoryModuleType.WALK_TARGET, this.to);
		} else {
			Vec3 spot = this.to.getTarget().currentPosition();
			this.mob.getNavigation().moveTo(spot.x, spot.y, spot.z, this.speed);
		}
	}

	@Override
	public void tick() {
		// Whatever else they had in mind has to wait.
		if (this.remembers) {
			this.mob.getBrain().setMemory(MemoryModuleType.WALK_TARGET, this.to);
		}
	}

	@Override
	public void stop() {
		if (this.remembers) {
			this.mob.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
		}
		this.mob.getNavigation().stop();
	}

	private boolean isFree() {
		return !this.mob.isSleeping() && !this.mob.isLeashed() && !this.mob.hasControllingPassenger() && this.mob.getTarget() == null
			&& !(this.mob instanceof TamableAnimal pet && pet.isOrderedToSit())
			&& !(this.mob instanceof AbstractVillager villager && villager.isTrading());
	}

	private boolean isScaredOf(@Nullable Player player) {
		if (player == null || !player.isAlive() || player.isSpectator() || player.level() != this.mob.level()
			|| !GiantSize.isHuge(player) || Company.isCareful(player)
			|| this.mob instanceof OwnableEntity pet && player.getUUID().equals(pet.getOwnerUUID())) {
			return false;
		}
		double reach = 8.0 + GiantSize.scaleOf(player) * 0.5;
		return player.distanceToSqr(this.mob) < reach * reach;
	}
}
