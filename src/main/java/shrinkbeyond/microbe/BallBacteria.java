package shrinkbeyond.microbe;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A bunch of yellow balls that drifts around, and becomes two bunches from time to time. */
public class BallBacteria extends Microbe {
	private static final double NEWBORN_SIZE = 0.5;
	private static final int MOST_NEARBY = 6;

	private int splitIn = this.timeToSplit();

	public BallBacteria(EntityType<? extends BallBacteria> type, Level level) {
		super(type, level);
	}

	private int timeToSplit() {
		return 600 + this.random.nextInt(1800);
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		double size = this.getAttributeBaseValue(Attributes.SCALE);
		if (size < 1.0 && this.tickCount % 10 == 0) {
			this.getAttribute(Attributes.SCALE).setBaseValue(Math.min(1.0, size + 0.02));
		}
		if (--this.splitIn < 0) {
			this.splitIn = this.timeToSplit();
			if (this.level().getEntitiesOfClass(BallBacteria.class, this.getBoundingBox().inflate(24.0)).size() < MOST_NEARBY) {
				this.split();
			}
		}
	}

	private void split() {
		BallBacteria other = Microbes.BALLS.get().create(this.level(), EntitySpawnReason.BREEDING);
		if (other == null) {
			return;
		}
		float angle = this.random.nextFloat() * Mth.TWO_PI;
		Vec3 push = new Vec3(Mth.cos(angle), 0.2, Mth.sin(angle)).scale(0.12);
		other.snapTo(this.getX(), this.getY(), this.getZ(), this.random.nextFloat() * 360.0F, 0.0F);
		for (BallBacteria half : new BallBacteria[] {this, other}) {
			half.getAttribute(Attributes.SCALE).setBaseValue(NEWBORN_SIZE);
		}
		this.setDeltaMovement(push);
		other.setDeltaMovement(push.scale(-1.0));
		this.level().addFreshEntity(other);
		this.playSound(SoundEvents.SLIME_SQUISH, 0.6F, 1.4F);
	}
}
