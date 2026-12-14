package shrinkbeyond.mixin;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.play.LittleStands;
import shrinkbeyond.play.TinyGear;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/** Tiny clothes are for tiny players and normal ones for everyone else, also when a dispenser or a hand puts them on. */
@Mixin(LivingEntity.class)
abstract class TinyWearMixin {
	/** To a player who is big something tiny is only a thing to hold, and so is what is made for animals to anything else. */
	private boolean shrinkbeyond$cannotWear(ItemStack stack) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (!TinyItem.isTiny(stack)) {
			return false;
		}
		Equippable worn = stack.get(DataComponents.EQUIPPABLE);
		return self instanceof Player ? !TinySize.usesTinyThings(self) : worn != null && worn.slot().isArmor() && worn.slot().getType() != EquipmentSlot.Type.HUMANOID_ARMOR;
	}

	@Inject(method = "getEquipmentSlotForItem", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$onlyToHold(ItemStack stack, CallbackInfoReturnable<EquipmentSlot> info) {
		if (this.shrinkbeyond$cannotWear(stack)) {
			info.setReturnValue(EquipmentSlot.MAINHAND);
		}
	}

	@Inject(method = "isEquippableInSlot", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$onlyInTheHand(ItemStack stack, EquipmentSlot slot, CallbackInfoReturnable<Boolean> info) {
		if (this.shrinkbeyond$cannotWear(stack)) {
			info.setReturnValue(slot == EquipmentSlot.MAINHAND && ((LivingEntity) (Object) this).canUseSlot(slot));
		}
	}

	/** Tiny wings carry nobody big. */
	@Redirect(method = "canGlide", at = @At(
		value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;canGlideUsing(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/EquipmentSlot;)Z"
	))
	private boolean shrinkbeyond$wingsTheirSize(ItemStack wings, EquipmentSlot slot) {
		return LivingEntity.canGlideUsing(wings, slot) && (!TinyItem.isTiny(wings) || TinySize.usesTinyThings((LivingEntity) (Object) this));
	}

	/** A little stand gets dressed by hand only: what a big dispenser put on it would come back tiny. */
	@Inject(method = "canEquipWithDispenser", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$notFromTheWrongDispenser(ItemStack stack, CallbackInfoReturnable<Boolean> info) {
		LivingEntity self = (LivingEntity) (Object) this;
		boolean tiny = TinySize.usesTinyThings(self);
		if (tiny ? TinyGear.isTooBigToWear(stack) : TinyItem.isTiny(stack) || self instanceof ArmorStand stand && LittleStands.isLittle(stand)) {
			info.setReturnValue(false);
		}
	}
}
