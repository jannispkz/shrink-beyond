package shrinkbeyond.microbe;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Something very small that swims around freely, up and down too. */
public abstract class Microbe extends PathfinderMob {
	private static final double DRAG = 0.9;

	private Vec3 direction = Vec3.ZERO;
	private int keepDirection;

	protected Microbe(EntityType<? extends Microbe> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder attributes(double health, double speed) {
		return createMobAttributes().add(Attributes.MAX_HEALTH, health).add(Attributes.MOVEMENT_SPEED, speed);
	}

	/** Where to swim right now. Called every tick. */
	protected Vec3 chooseDirection() {
		return this.wander();
	}

	protected final Vec3 wander() {
		if (--this.keepDirection < 0 || this.horizontalCollision || this.verticalCollision) {
			this.keepDirection = 60 + this.random.nextInt(120);
			Vec3 any = new Vec3(this.random.nextGaussian(), this.random.nextGaussian() * 0.5, this.random.nextGaussian()).normalize();
			this.direction = this.horizontalCollision || this.verticalCollision ? this.direction.scale(-1.0).add(any.scale(0.7)).normalize() : any;
		}
		return this.direction;
	}

	protected final Vec3 towards(Vec3 spot) {
		return spot.subtract(this.getBoundingBox().getCenter()).normalize();
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		if (this.isInWater() && !this.isVehicle()) {
			Vec3 chosen = this.chooseDirection();
			this.setDeltaMovement(this.getDeltaMovement().add(chosen.scale(this.getAttributeValue(Attributes.MOVEMENT_SPEED) * (1.0 - DRAG))));
			this.turnTowards(this.getDeltaMovement());
		}
	}

	private void turnTowards(Vec3 movement) {
		if (movement.lengthSqr() > 1.0E-5) {
			float yaw = (float) (Mth.atan2(-movement.x, movement.z) * Mth.RAD_TO_DEG);
			float pitch = (float) (-Mth.atan2(movement.y, movement.horizontalDistance()) * Mth.RAD_TO_DEG);
			this.setYRot(Mth.approachDegrees(this.getYRot(), yaw, 6.0F));
			this.setXRot(Mth.approachDegrees(this.getXRot(), pitch, 4.0F));
			this.setYHeadRot(this.getYRot());
			this.yBodyRot = this.getYRot();
		}
	}

	@Override
	public void travel(Vec3 input) {
		if (this.isLocalInstanceAuthoritative()) {
			this.move(MoverType.SELF, this.getDeltaMovement());
			Vec3 movement = this.getDeltaMovement().scale(DRAG);
			this.setDeltaMovement(this.isInWater() ? movement : movement.add(0.0, -0.06, 0.0));
		}
		this.calculateEntityAnimation(true);
	}

	@Override
	public boolean isPushedByFluid() {
		return false;
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return !this.hasCustomName();
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.SLIME_HURT_SMALL;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.SLIME_DEATH_SMALL;
	}

	@Override
	protected SoundEvent getSwimSound() {
		return SoundEvents.SLIME_SQUISH_SMALL;
	}
}
