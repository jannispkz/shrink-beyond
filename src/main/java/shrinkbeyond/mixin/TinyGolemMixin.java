package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.size.TinySize;

@Mixin(IronGolem.class)
abstract class TinyGolemMixin {
	/** A golem tosses whoever it hits into the air by itself, past everything that makes other hits fit their size. */
	@Redirect(method = "doHurtTarget", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
	private void shrinkbeyond$tossByTheirSize(Entity struck, Vec3 after) {
		Vec3 before = struck.getDeltaMovement();
		struck.setDeltaMovement(before.add(after.subtract(before).scale(TinySize.scaleOf(struck))));
	}
}
