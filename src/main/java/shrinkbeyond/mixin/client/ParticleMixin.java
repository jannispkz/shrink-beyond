package shrinkbeyond.mixin.client;

import net.minecraft.client.particle.Particle;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import shrinkbeyond.client.TinyParticles;
import shrinkbeyond.size.TinySize;

@Mixin(Particle.class)
abstract class ParticleMixin implements TinyParticles.Resizable {
	@Shadow
	protected double x;
	@Shadow
	protected double y;
	@Shadow
	protected double z;
	@Shadow
	protected double xd;
	@Shadow
	protected double yd;
	@Shadow
	protected double zd;
	@Shadow
	protected float gravity;

	@Shadow
	protected double xo;
	@Shadow
	protected double yo;
	@Shadow
	protected double zo;

	@Unique
	private boolean shrinkbeyond$little;

	@Shadow
	public abstract Particle scale(float factor);

	@Shadow
	public abstract void setPos(double x, double y, double z);

	@Override
	public void shrinkbeyond$resize(float factor) {
		this.scale(factor);
		this.xd *= factor;
		this.yd *= factor;
		this.zd *= factor;
		this.gravity *= factor;
	}

	@Override
	public void shrinkbeyond$makeLittle(Vec3 spot) {
		this.setPos(spot.x, spot.y, spot.z);
		this.xo = spot.x;
		this.yo = spot.y;
		this.zo = spot.z;
		this.shrinkbeyond$resize((float) TinySize.TINY_SCALE);
		this.shrinkbeyond$little = true;
	}

	@Override
	public boolean shrinkbeyond$isLittle() {
		return this.shrinkbeyond$little;
	}

	@Override
	public Vec3 shrinkbeyond$position() {
		return new Vec3(this.x, this.y, this.z);
	}
}
