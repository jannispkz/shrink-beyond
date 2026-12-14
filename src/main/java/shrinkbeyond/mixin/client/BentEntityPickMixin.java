package shrinkbeyond.mixin.client;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.client.WorldBend;

/** Creatures and friends are under the crosshair where they are drawn, also when the world is bent. */
@Mixin(LocalPlayer.class)
abstract class BentEntityPickMixin {
	@Inject(method = "pick(Lnet/minecraft/world/entity/Entity;DDF)Lnet/minecraft/world/phys/HitResult;", at = @At("RETURN"), cancellable = true)
	private static void shrinkbeyond$aimAtWhatIsSeen(Entity entity, double blockRange, double entityRange, float partialTick, CallbackInfoReturnable<HitResult> hit) {
		HitResult bent = WorldBend.pickEntity(entity, blockRange, entityRange, partialTick, hit.getReturnValue());
		if (bent != null) {
			hit.setReturnValue(bent);
		}
	}
}
