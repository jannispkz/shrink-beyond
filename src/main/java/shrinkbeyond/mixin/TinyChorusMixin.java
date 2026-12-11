package shrinkbeyond.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ChorusFruitItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.size.TinyHop;

@Mixin(ChorusFruitItem.class)
abstract class TinyChorusMixin {
	@Redirect(method = "finishUsingItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;randomTeleport(DDDZ)Z"))
	private boolean shrinkbeyond$hopByHeight(LivingEntity eater, double x, double y, double z, boolean particles) {
		return TinyHop.teleport(eater, x, y, z, particles);
	}
}
