package shrinkbeyond.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.enchantment.EnchantedItemInUse;
import net.minecraft.world.item.enchantment.effects.ReplaceDisk;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.size.TinySize;

/** Frost Walker's disc of ice is blocks wide. Someone tiny freezes one their own size instead, see TinyFrost. */
@Mixin(ReplaceDisk.class)
abstract class TinyFrostWalkerMixin {
	@Inject(method = "apply", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$notForTinyFeet(ServerLevel level, int enchantmentLevel, EnchantedItemInUse item, Entity wearer, Vec3 at, CallbackInfo info) {
		if (TinySize.isTiny(wearer)) {
			info.cancel();
		}
	}
}
