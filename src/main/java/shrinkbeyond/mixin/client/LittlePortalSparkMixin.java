package shrinkbeyond.mixin.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.PortalParticle;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.TinyParticles;
import shrinkbeyond.size.TinySize;

/** The sparks of a portal come back to where they were made, from up to a block away. Those of a little one from a pixel. */
@Mixin(PortalParticle.class)
abstract class LittlePortalSparkMixin extends SingleQuadParticle {
	@Unique
	private Vec3 shrinkbeyond$start;

	private LittlePortalSparkMixin(ClientLevel level, double x, double y, double z) {
		super(level, x, y, z, null);
	}

	@Inject(method = "tick", at = @At("HEAD"))
	private void shrinkbeyond$rememberStart(CallbackInfo info) {
		if (this.shrinkbeyond$start == null && ((TinyParticles.Resizable) this).shrinkbeyond$isLittle()) {
			this.shrinkbeyond$start = new Vec3(this.x, this.y, this.z);
		}
	}

	@Inject(method = "tick", at = @At("TAIL"))
	private void shrinkbeyond$flyLittle(CallbackInfo info) {
		if (this.shrinkbeyond$start != null) {
			double past = (double) this.age / this.lifetime;
			double away = 1.0 + past - past * past * 2.0;
			this.setPos(
				this.shrinkbeyond$start.x + this.xd * away,
				this.shrinkbeyond$start.y + this.yd * away + (1.0 - past) * TinySize.TINY_SCALE,
				this.shrinkbeyond$start.z + this.zd * away
			);
		}
	}
}
