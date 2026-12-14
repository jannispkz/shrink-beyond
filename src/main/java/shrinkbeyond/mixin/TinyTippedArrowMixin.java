package shrinkbeyond.mixin;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import shrinkbeyond.play.TinyItem;

/** Further down a tiny arrow flies as a normal one. It is still a tiny one to pick up, also once its potion is gone. */
@Mixin(Arrow.class)
abstract class TinyTippedArrowMixin extends AbstractArrow {
	private TinyTippedArrowMixin(EntityType<? extends AbstractArrow> type, Level level) {
		super(type, level);
	}

	@ModifyArg(
		method = "tick",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/projectile/arrow/Arrow;setPickupItemStack(Lnet/minecraft/world/item/ItemStack;)V")
	)
	private ItemStack shrinkbeyond$stayTiny(ItemStack plain) {
		return TinyItem.isTiny(this.getPickupItemStackOrigin()) ? TinyItem.shrink(plain) : plain;
	}
}
