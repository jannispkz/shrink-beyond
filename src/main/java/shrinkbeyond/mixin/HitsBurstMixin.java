package shrinkbeyond.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.enchantment.EnchantedItemInUse;
import net.minecraft.world.item.enchantment.effects.ExplodeEffect;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.play.Hits;

@Mixin(ExplodeEffect.class)
abstract class HitsBurstMixin {
	@Inject(method = "apply", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$smallBurst(ServerLevel level, int enchantmentLevel, EnchantedItemInUse item, Entity user, Vec3 origin, CallbackInfo info) {
		double scale = Hits.weaponScale(item.owner(), item.itemStack());
		if (scale < 1.0) {
			Hits.burst(level, (ExplodeEffect) (Object) this, enchantmentLevel, origin, scale);
			info.cancel();
		}
	}
}
