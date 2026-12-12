package shrinkbeyond.mixin;

import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.play.TinyGear;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

@Mixin(Player.class)
abstract class TinyGearPlayerMixin {
	/** Whether what they hold is a normal thing, far too big to swing. */
	@Unique
	private boolean shrinkbeyond$holdsSomethingTooBig() {
		Player self = (Player) (Object) this;
		return TinySize.usesTinyThings(self) && !self.getMainHandItem().isEmpty() && !TinyItem.isTiny(self.getMainHandItem());
	}

	/** It hits like an empty hand: no sweep, no smash, none of its enchantments. Digging is something else. */
	@Inject(method = "getWeaponItem", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$tooBigToSwing(CallbackInfoReturnable<ItemStack> info) {
		if (this.shrinkbeyond$holdsSomethingTooBig() && !TinyItem.isTiny(info.getReturnValue())) {
			info.setReturnValue(ItemStack.EMPTY);
		}
	}

	@Redirect(method = "attack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;getAttributeValue(Lnet/minecraft/core/Holder;)D"))
	private double shrinkbeyond$hitBareHanded(Player self, Holder<Attribute> attribute) {
		return attribute.equals(Attributes.ATTACK_DAMAGE) && this.shrinkbeyond$holdsSomethingTooBig()
			? TinyGear.bareHanded(self)
			: self.getAttributeValue(attribute);
	}

	/** Every tiny thing is the same item, so the game would not notice a change of weapon. */
	@Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;isSameItem(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z"))
	private boolean shrinkbeyond$noticeAnotherWeapon(ItemStack before, ItemStack now) {
		return ItemStack.isSameItem(before, now) && !TinyItem.areDifferent(before, now);
	}

	/** Keeps dispensers from dressing someone tiny in normal armour. */
	@Inject(method = "canTakeItem", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$tooBigToWear(ItemStack stack, CallbackInfoReturnable<Boolean> info) {
		if (TinySize.usesTinyThings((Player) (Object) this) && TinyGear.isTooBigToWear(stack)) {
			info.setReturnValue(false);
		}
	}

	/** Every tiny thing is the same item, so the wait goes on shields instead of on all of them. */
	@Redirect(method = "disableShield()V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getItem()Lnet/minecraft/world/item/Item;"))
	private Item shrinkbeyond$onlyTheShield(ItemStack shield) {
		return TinyItem.grow(shield).getItem();
	}

	/** A tiny turtle shell gives a tiny player their breath like a normal one. */
	@Redirect(method = "turtleHelmetTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/world/item/Item;)Z"))
	private boolean shrinkbeyond$tinyTurtleShell(ItemStack helmet, Item turtle) {
		return TinyGear.counts(helmet, turtle, (Player) (Object) this);
	}
}
