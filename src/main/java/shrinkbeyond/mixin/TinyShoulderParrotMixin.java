package shrinkbeyond.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.size.TinySize;

/** A parrot is far bigger than someone tiny, so it cannot sit on their shoulder. */
@Mixin(Player.class)
abstract class TinyShoulderParrotMixin {
	@Shadow
	public abstract CompoundTag getShoulderEntityLeft();

	@Shadow
	public abstract CompoundTag getShoulderEntityRight();

	@Shadow
	protected abstract void removeEntitiesOnShoulder();

	@Inject(method = "setEntityOnShoulder", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$noRoomForAParrot(CompoundTag parrot, CallbackInfoReturnable<Boolean> info) {
		if (TinySize.isTiny((Player) (Object) this)) {
			info.setReturnValue(false);
		}
	}

	/** And the ones that sat there before they got small hop off. */
	@Inject(method = "aiStep", at = @At("TAIL"))
	private void shrinkbeyond$parrotsHopOff(CallbackInfo info) {
		Player self = (Player) (Object) this;
		if (!self.level().isClientSide && TinySize.isTiny(self) && (!this.getShoulderEntityLeft().isEmpty() || !this.getShoulderEntityRight().isEmpty())) {
			this.removeEntitiesOnShoulder();
		}
	}
}
