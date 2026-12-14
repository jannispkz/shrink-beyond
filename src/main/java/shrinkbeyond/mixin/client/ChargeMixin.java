package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.item.properties.select.Charge;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.ChargedProjectiles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyItem;

/** A crossbow shows the tiny rocket in it like a normal one. */
@Mixin(Charge.class)
abstract class ChargeMixin {
	@Redirect(
		method = "get(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/client/multiplayer/ClientLevel;Lnet/minecraft/world/entity/LivingEntity;ILnet/minecraft/world/item/ItemDisplayContext;)Lnet/minecraft/world/item/CrossbowItem$ChargeType;",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/component/ChargedProjectiles;contains(Lnet/minecraft/world/item/Item;)Z")
	)
	private boolean shrinkbeyond$showTinyRocket(ChargedProjectiles loaded, Item rocket) {
		return loaded.itemCopies().anyMatch(shot -> TinyItem.grow(shot).is(rocket));
	}
}
