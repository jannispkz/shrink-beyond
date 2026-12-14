package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinyAnimals;

@Mixin(Entity.class)
abstract class TinyAnimalMixin {
	/** A tiny chicken lays tiny eggs, and what is left of it is tiny too. A lead someone put on it stays as it was. */
	@ModifyVariable(
		method = "spawnAtLocation(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/entity/item/ItemEntity;",
		at = @At("HEAD"),
		argsOnly = true
	)
	private ItemStack shrinkbeyond$dropTinyThings(ItemStack stack) {
		return TinyAnimals.is((Entity) (Object) this) && !stack.is(Items.LEAD) ? TinyItem.shrink(stack) : stack;
	}
}
