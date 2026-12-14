package shrinkbeyond.mixin;

import com.mojang.datafixers.DataFixer;
import com.mojang.datafixers.DataFixerBuilder;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.filefix.FileFixerUpper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(FileFixerUpper.class)
abstract class OldWorldsLevelMixin {
	/** The game has its own way to the same thing here, for the rules of a world and who plays it alone. */
	@Redirect(method = "*", at = @At(value = "INVOKE", target = "Lcom/mojang/datafixers/DataFixerBuilder$Result;fixer()Lcom/mojang/datafixers/DataFixer;"))
	private DataFixer shrinkbeyond$knowOurThings(DataFixerBuilder.Result result) {
		return DataFixers.getDataFixer();
	}
}
