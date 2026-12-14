package shrinkbeyond.mixin;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.CampfireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import shrinkbeyond.play.TinyItem;

@Mixin(CampfireBlock.class)
abstract class TinyCampfireFoodMixin {
	/** What cooks at the normal size cooks when it is tiny as well. */
	@ModifyArg(
		method = "useItemOn",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/crafting/RecipePropertySet;test(Lnet/minecraft/world/item/ItemStack;)Z")
	)
	private ItemStack shrinkbeyond$layTinyFood(ItemStack food) {
		return TinyItem.grow(food);
	}
}
