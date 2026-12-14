package shrinkbeyond.mixin;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.giant.GiantSize;

/**
 * The game lets go of things just under the eyes, which on a giant is up in the air. They leave from the hand instead,
 * out at the front of the body and so clear of their feet, and what a beaten giant had lands where they stood.
 */
@Mixin(LivingEntity.class)
abstract class GiantDropMixin {
	@Inject(method = "createItemStackToDrop", at = @At("RETURN"))
	private void shrinkbeyond$outOfAGiantsHand(ItemStack stack, boolean around, boolean thrown, CallbackInfoReturnable<ItemEntity> info) {
		LivingEntity self = (LivingEntity) (Object) this;
		ItemEntity item = info.getReturnValue();
		if (item == null || !(self instanceof Player) || !GiantSize.isGiant(self)) {
			return;
		}
		if (self.isDeadOrDying()) {
			// As high as a normal player lets go.
			item.setPos(self.getX(), self.getY() + Player.DEFAULT_EYE_HEIGHT - 0.3, self.getZ());
			return;
		}
		double out = (self.getBbWidth() * 0.5 - 0.15) * Mth.cos(self.getXRot() * Mth.DEG_TO_RAD);
		Vec3 ahead = Vec3.directionFromRotation(0.0F, self.getYRot()).scale(out);
		item.setPos(self.getX() + ahead.x, self.getY() + self.getBbHeight() * 0.4, self.getZ() + ahead.z);
	}
}
