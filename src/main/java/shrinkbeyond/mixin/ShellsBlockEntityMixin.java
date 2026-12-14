package shrinkbeyond.mixin;

import java.util.BitSet;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.interact.Shells;

@Mixin(BlockEntity.class)
abstract class ShellsBlockEntityMixin implements Shells.Holder {
	@Unique
	private volatile BitSet shrinkbeyond$dug;
	@Unique
	private volatile Shells.Shell shrinkbeyond$shell;

	@Inject(method = "saveWithoutMetadata(Lnet/minecraft/world/level/storage/ValueOutput;)V", at = @At("RETURN"))
	private void shrinkbeyond$saveHoles(ValueOutput output, CallbackInfo info) {
		BitSet dug = this.shrinkbeyond$dug;
		if (dug != null && !dug.isEmpty()) {
			output.putIntArray(Shells.SAVED, dug.stream().toArray());
		}
	}

	@Inject(method = "loadWithComponents", at = @At("HEAD"))
	private void shrinkbeyond$loadHoles(ValueInput input, CallbackInfo info) {
		input.getIntArray(Shells.SAVED).ifPresent(saved -> this.shrinkbeyond$dug = Shells.unpack(saved));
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
