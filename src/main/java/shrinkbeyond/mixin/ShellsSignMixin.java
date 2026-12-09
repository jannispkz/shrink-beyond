package shrinkbeyond.mixin;

import java.util.BitSet;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.interact.Shells;

@Mixin(SignBlockEntity.class)
abstract class ShellsSignMixin {
	/** Signs send their text to everyone's game, and their holes go along. */
	@Inject(method = "getUpdateTag", at = @At("RETURN"))
	private void shrinkbeyond$sendHoles(HolderLookup.Provider registries, CallbackInfoReturnable<CompoundTag> info) {
		BitSet dug = Shells.dug((BlockEntity) (Object) this);
		if (!dug.isEmpty()) {
			info.getReturnValue().putIntArray(Shells.SAVED, dug.stream().toArray());
		}
	}
}
