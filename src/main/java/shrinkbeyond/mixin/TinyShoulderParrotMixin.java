package shrinkbeyond.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.size.TinySize;

/** A parrot is far bigger than someone tiny, so it cannot sit on their shoulder. */
@Mixin(ServerPlayer.class)
abstract class TinyShoulderParrotMixin {
	@Shadow
	public abstract CompoundTag getShoulderEntityLeft();

	@Shadow
	public abstract CompoundTag getShoulderEntityRight();

	@Shadow
	protected abstract void removeEntitiesOnShoulder();

	@Inject(method = "setEntityOnShoulder", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$noRoomForAParrot(CompoundTag parrot, CallbackInfoReturnable<Boolean> info) {
		if (TinySize.isTiny((ServerPlayer) (Object) this)) {
			info.setReturnValue(false);
		}
	}

	/** And the ones that sat there before they got small hop off. */
	@Inject(method = "handleShoulderEntities", at = @At("TAIL"))
	private void shrinkbeyond$parrotsHopOff(CallbackInfo info) {
		if (TinySize.isTiny((ServerPlayer) (Object) this) && (!this.getShoulderEntityLeft().isEmpty() || !this.getShoulderEntityRight().isEmpty())) {
			this.removeEntitiesOnShoulder();
		}
	}
}
