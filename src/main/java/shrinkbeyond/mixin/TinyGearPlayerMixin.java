package shrinkbeyond.mixin;

import net.minecraft.core.Holder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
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
	/** It hits like an empty hand: no sweep, no smash, none of its enchantments. Digging is something else. */
	@Inject(method = "getWeaponItem", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$tooBigToSwing(CallbackInfoReturnable<ItemStack> info) {
		if (TinyGear.holdsSomethingTooBig((Player) (Object) this) && !TinyItem.isTiny(info.getReturnValue())) {
			info.setReturnValue(ItemStack.EMPTY);
		}
	}

	@Redirect(method = "attack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;getAttributeValue(Lnet/minecraft/core/Holder;)D"))
	private double shrinkbeyond$hitBareHanded(Player self, Holder<Attribute> attribute) {
		return attribute.equals(Attributes.ATTACK_DAMAGE) && TinyGear.holdsSomethingTooBig((Player) (Object) this)
			? TinyGear.bareHanded(self)
			: self.getAttributeValue(attribute);
	}

	/** The same for the jab of a spear. */
	@Redirect(method = "stabAttack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;getItemBySlot(Lnet/minecraft/world/entity/EquipmentSlot;)Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack shrinkbeyond$tooBigToJab(Player self, EquipmentSlot slot) {
		return TinyGear.holdsSomethingTooBig(self) ? ItemStack.EMPTY : self.getItemBySlot(slot);
	}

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
