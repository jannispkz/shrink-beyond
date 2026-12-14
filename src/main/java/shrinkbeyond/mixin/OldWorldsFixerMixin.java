package shrinkbeyond.mixin;

import com.mojang.datafixers.DataFixer;
import net.minecraft.util.datafix.DataFixers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.OldWorlds;

@Mixin(DataFixers.class)
abstract class OldWorldsFixerMixin {
	@Unique
	private static DataFixer shrinkbeyond$fixer;

	/** Worlds from older versions keep what was built and made while tiny. */
	@Inject(method = "getDataFixer", at = @At("RETURN"), cancellable = true)
	private static void shrinkbeyond$knowOurThings(CallbackInfoReturnable<DataFixer> info) {
		if (shrinkbeyond$fixer == null) {
			shrinkbeyond$fixer = new OldWorlds.Fixer(info.getReturnValue());
		}
		info.setReturnValue(shrinkbeyond$fixer);
	}
}
