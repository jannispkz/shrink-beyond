package shrinkbeyond.mixin;

import java.util.BitSet;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.interact.Shells;

@Mixin(BlockEntity.class)
abstract class ShellsBlockEntityMixin implements Shells.Holder {
	@Unique
	private volatile BitSet shrinkbeyond$dug;
	@Unique
	private volatile Shells.Shell shrinkbeyond$shell;

	@Inject(method = "saveWithoutMetadata", at = @At("RETURN"))
	private void shrinkbeyond$saveHoles(HolderLookup.Provider registries, CallbackInfoReturnable<CompoundTag> info) {
		BitSet dug = this.shrinkbeyond$dug;
		if (dug != null && !dug.isEmpty()) {
			info.getReturnValue().putIntArray(Shells.SAVED, dug.stream().toArray());
		}
	}

	@Inject(method = "loadWithComponents", at = @At("HEAD"))
	private void shrinkbeyond$loadHoles(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo info) {
		if (tag.contains(Shells.SAVED)) {
			this.shrinkbeyond$dug = Shells.unpack(tag.getIntArray(Shells.SAVED));
		}
	}

	@Override
	public BitSet shrinkbeyond$dug() {
		return this.shrinkbeyond$dug;
	}

	@Override
	public void shrinkbeyond$setDug(BitSet dug) {
		this.shrinkbeyond$dug = dug;
	}

	@Override
	public Shells.Shell shrinkbeyond$shell() {
		return this.shrinkbeyond$shell;
	}

	@Override
	public void shrinkbeyond$setShell(Shells.Shell shell) {
		this.shrinkbeyond$shell = shell;
	}
}
