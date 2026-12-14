package shrinkbeyond.microbe;

import java.util.Comparator;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** A virus on thin legs. It does nothing to players, but it lands on bacteria until they burst into more of it. */
public class Phage extends Microbe {
	private static final double SIGHT = 28.0;
	private static final int MOST_NEARBY = 6;
	private static final int STARVES_AFTER = 20 * 180;

	@Nullable
	private Microbe prey;
	private int hungryFor;

	public Phage(EntityType<? extends Phage> type, Level level) {
		super(type, level);
	}

	@Override
	protected Vec3 chooseDirection() {
		if (this.tickCount % 40 == 0 || this.prey != null && !this.prey.isAlive()) {
			this.prey = this.level().getEntitiesOfClass(Microbe.class, this.getBoundingBox().inflate(SIGHT), other -> !(other instanceof Phage) && !other.isVehicle())
				.stream().min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
		}
		if (++this.hungryFor > STARVES_AFTER) {
			this.kill((ServerLevel) this.level());
		}
		if (this.prey == null) {
			return this.wander();
		}
		Vec3 landingSpot = this.prey.position().add(0.0, this.prey.getBbHeight() * 0.9, 0.0);
		if (this.position().distanceToSqr(landingSpot) < 0.5) {
			this.setDeltaMovement(this.prey.getDeltaMovement());
			if (this.tickCount % 20 == 0) {
				this.inject(this.prey);
			}
		}
		return landingSpot.subtract(this.position()).normalize();
	}

	private void inject(Microbe victim) {
		this.hungryFor = 0;
		this.playSound(SoundEvents.SPIDER_HURT, 0.3F, 1.9F);
		victim.hurt(this.damageSources().mobAttack(this), 1.0F);
		if (!victim.isAlive() && this.level().getEntitiesOfClass(Phage.class, this.getBoundingBox().inflate(32.0)).size() < MOST_NEARBY) {
			for (int i = 0; i < 2; i++) {
				Phage young = Microbes.PHAGE.get().create(this.level(), EntitySpawnReason.BREEDING);
				if (young != null) {
					young.snapTo(victim.getX(), victim.getY(), victim.getZ(), this.random.nextFloat() * 360.0F, 0.0F);
					young.setDeltaMovement(this.random.nextGaussian() * 0.2, 0.2, this.random.nextGaussian() * 0.2);
					this.level().addFreshEntity(young);
				}
			}
		}
	}
}
