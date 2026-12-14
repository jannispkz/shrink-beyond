package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.enchantment.effects.ApplyEntityImpulse;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.Spears;

/** The leap an enchanted spear takes someone along for is as long for their size as anyone's. */
@Mixin(ApplyEntityImpulse.class)
abstract class SpearLungeMixin {
	@Redirect(method = "apply", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;addDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
	private void shrinkbeyond$leapAtTheirPace(Entity leaping, Vec3 push) {
		leaping.addDeltaMovement(push.scale(Spears.pace(leaping)));
	}
}
