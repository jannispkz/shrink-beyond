package shrinkbeyond.mixin;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.play.TinyGear;
import shrinkbeyond.play.TinyItem;

@Mixin(Player.class)
abstract class TinyGearPlayerMixin {
	/** Every tiny thing is the same item, so the game would not notice a change of weapon. */
	@Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;isSameItem(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z"))
	private boolean shrinkbeyond$noticeAnotherWeapon(ItemStack before, ItemStack now) {
		return ItemStack.isSameItem(before, now) && !TinyItem.areDifferent(before, now);
	}

	/** A tiny turtle shell gives a tiny player their breath like a normal one. */
	@Redirect(method = "isEquipped", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;is(Ljava/lang/Object;)Z"))
	private boolean shrinkbeyond$tinyTurtleShell(ItemStack helmet, Object turtle) {
		return TinyGear.counts(helmet, (Item) turtle, (Player) (Object) this);
	}
}
