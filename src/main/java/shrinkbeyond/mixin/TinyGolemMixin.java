package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.golem.IronGolem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.size.TinySize;

@Mixin(IronGolem.class)
abstract class TinyGolemMixin {
	/** A golem tosses whoever it hits into the air by itself, past everything that makes other hits fit their size. */
	@Redirect(method = "doHurtTarget", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;addDeltaMovement(DDD)V"))
	private void shrinkbeyond$tossByTheirSize(Entity struck, double x, double y, double z) {
		double scale = TinySize.scaleOf(struck);
		struck.addDeltaMovement(x * scale, y * scale, z * scale);
	}
}
