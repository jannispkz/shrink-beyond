package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.item.properties.conditional.FishingRodCast;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.client.TinyItemLook;

/** A tiny rod has its line out like a normal one. */
@Mixin(FishingRodCast.class)
abstract class FishingRodCastMixin {
	@Redirect(
		method = "get",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getItemHeldByArm(Lnet/minecraft/world/entity/HumanoidArm;)Lnet/minecraft/world/item/ItemStack;")
	)
	private ItemStack shrinkbeyond$castTiny(LivingEntity holder, HumanoidArm arm) {
		return TinyItemLook.held(holder.getItemHeldByArm(arm));
	}
}
