package shrinkbeyond.mixin;

import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyDrops;

/** What someone lost by dying waits for them when it is tiny. So does what they wore. */
@Mixin(EntityEquipment.class)
abstract class LostEquipmentMixin {
	@Redirect(
		method = "dropAll",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;createItemStackToDrop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;")
	)
	private ItemEntity shrinkbeyond$waitForThem(LivingEntity dropper, ItemStack stack, boolean around, boolean thrown) {
		return TinyDrops.lost(dropper, stack, around, thrown);
	}
}
