package shrinkbeyond.mixin;

import net.minecraft.core.Holder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.PiercingWeapon;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.Spears;

@Mixin(PiercingWeapon.class)
abstract class SpearJabMixin {
	@Redirect(method = "attack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getAttributeValue(Lnet/minecraft/core/Holder;)D"))
	private double shrinkbeyond$tooBigToJab(LivingEntity holder, Holder<Attribute> damage) {
		return holder instanceof Player player ? Spears.jab(player) : holder.getAttributeValue(damage);
	}
}
