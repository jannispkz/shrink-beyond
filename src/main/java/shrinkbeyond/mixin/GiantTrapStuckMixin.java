package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.giant.GiantSize;

/** Cobwebs and powder snow do not catch someone that big. */
@Mixin(Entity.class)
abstract class GiantTrapStuckMixin {
	@Inject(method = "makeStuckInBlock", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$tearFree(BlockState state, Vec3 slowing, CallbackInfo info) {
		if (GiantSize.isGiant((Entity) (Object) this)) {
			info.cancel();
		}
	}
}
