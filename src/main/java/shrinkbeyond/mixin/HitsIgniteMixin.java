package shrinkbeyond.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.enchantment.EnchantedItemInUse;
import net.minecraft.world.item.enchantment.effects.Ignite;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.play.Hits;
import shrinkbeyond.size.TinySize;

@Mixin(Ignite.class)
abstract class HitsIgniteMixin {
	/** So small a flame does not catch on someone this much bigger, as with a tiny arrow. */
	@Inject(method = "apply", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$tooSmallToCatch(ServerLevel level, int enchantmentLevel, EnchantedItemInUse item, Entity struck, Vec3 at, CallbackInfo info) {
		if (struck instanceof LivingEntity && !TinySize.fitsInTinyPlaces(struck) && Hits.weaponScale(item.owner(), item.itemStack()) < 1.0) {
			info.cancel();
		}
	}
}
