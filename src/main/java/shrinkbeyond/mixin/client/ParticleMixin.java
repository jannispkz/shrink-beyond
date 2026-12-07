package shrinkbeyond.mixin.client;

import net.minecraft.client.particle.Particle;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import shrinkbeyond.client.TinyParticles;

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
	public abstract Particle scale(float factor);

	@Override
	public void shrinkbeyond$resize(float factor) {
		this.scale(factor);
		this.xd *= factor;
		this.yd *= factor;
		this.zd *= factor;
		this.gravity *= factor;
	}

	@Override
	public Vec3 shrinkbeyond$position() {
		return new Vec3(this.x, this.y, this.z);
	}
}
