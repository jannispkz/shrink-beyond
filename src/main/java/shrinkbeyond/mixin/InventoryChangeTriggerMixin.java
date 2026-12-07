package shrinkbeyond.mixin;

import net.minecraft.advancements.critereon.InventoryChangeTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.play.TinyCrafting;

/** The game unlocks recipes here, but only for normal items. */
@Mixin(InventoryChangeTrigger.class)
abstract class InventoryChangeTriggerMixin {
	@Inject(method = "trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/item/ItemStack;)V", at = @At("HEAD"))
	private void shrinkbeyond$learnTinyRecipes(ServerPlayer player, Inventory inventory, ItemStack stack, CallbackInfo info) {
		TinyCrafting.learnRecipes(player, stack);
	}
}
