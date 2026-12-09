package shrinkbeyond.mixin.client;

import com.google.common.collect.Iterables;
import java.util.Map;
import java.util.Queue;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleRenderType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.Giants;
import shrinkbeyond.client.TinyParticles;
import shrinkbeyond.client.TravelView;

@Mixin(ParticleEngine.class)
abstract class ParticleEngineMixin implements TinyParticles.AllParticles {
	@Shadow
	@Final
	private Map<ParticleRenderType, Queue<Particle>> particles;

	@Inject(method = "add", at = @At("HEAD"))
	private void shrinkbeyond$fitToPlayer(Particle particle, CallbackInfo info) {
		TinyParticles.onAdd(particle);
	}

	/** Dust of the new world would float in front of the old one, and dust in a photo would never move. */
	@Inject(
		method = "render(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;)V",
		at = @At("HEAD"), cancellable = true
	)
	private void shrinkbeyond$hideDust(CallbackInfo info) {
		if (TravelView.isSkyHidden() || Giants.isPhotographing()) {
			info.cancel();
		}
	}

	@Override
	public Iterable<Particle> shrinkbeyond$all() {
		return Iterables.concat(this.particles.values());
	}
}
