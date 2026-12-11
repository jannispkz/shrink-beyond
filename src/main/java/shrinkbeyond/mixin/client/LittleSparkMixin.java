package shrinkbeyond.mixin.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.LavaParticle;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.client.TinyParticles;
import shrinkbeyond.pixel.LittleAmbience;

/** The smoke a little spark leaves behind is as little as the spark. */
@Mixin(LavaParticle.class)
abstract class LittleSparkMixin {
	@Redirect(method = "tick", at = @At(
		value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"
	))
	private void shrinkbeyond$littleSmoke(ClientLevel level, ParticleOptions smoke, double x, double y, double z, double speedX, double speedY, double speedZ) {
		if (((TinyParticles.Resizable) this).shrinkbeyond$isLittle()) {
			LittleAmbience.asTheyAre(() -> level.addParticle(smoke, x, y, z, speedX, speedY, speedZ));
		} else {
			level.addParticle(smoke, x, y, z, speedX, speedY, speedZ);
		}
	}
}
