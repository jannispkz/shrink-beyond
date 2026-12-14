package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import shrinkbeyond.little.TinyLeads;

@Mixin(Entity.class)
abstract class LeashDropMixin {
	/** A lead comes off in several ways, and all of them end here. */
	@ModifyVariable(method = "spawnAtLocation(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/entity/item/ItemEntity;", at = @At("HEAD"), argsOnly = true)
	private ItemStack shrinkbeyond$dropTheTinyLead(ItemStack stack) {
		return TinyLeads.dropped((Entity) (Object) this, stack);
	}
}
