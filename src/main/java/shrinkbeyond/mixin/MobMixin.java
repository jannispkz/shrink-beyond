package shrinkbeyond.mixin;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyItem;

@Mixin(Mob.class)
abstract class MobMixin {
	/** Mobs are far too big to pick up anything tiny. */
	@Redirect(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/item/ItemEntity;hasPickUpDelay()Z"))
	private boolean shrinkbeyond$leaveTinyThings(ItemEntity item) {
		return item.hasPickUpDelay() || TinyItem.isTiny(item.getItem());
	}
}
