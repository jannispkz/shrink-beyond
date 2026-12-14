package shrinkbeyond.mixin;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.util.filefix.FileFix;
import net.minecraft.util.filefix.access.FileRelation;
import net.minecraft.util.filefix.fixes.DimensionStorageFileFix;
import net.minecraft.util.filefix.operations.FileFixOperations;
import net.minecraft.util.filefix.operations.Move;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DimensionStorageFileFix.class)
abstract class OldWorldsFilesMixin {
	/** The game moves all its files to other folders, and throws away the folders of the Nether and the End with what it does not know. */
	@Inject(method = "makeFixer", at = @At("HEAD"))
	private void shrinkbeyond$moveOurs(CallbackInfo info) {
		List<Move> moves = Stream.of("sky", "frost", "footprints", "materials", "portals", "fuses", "holes")
			.map(name -> FileFixOperations.move("shrinkbeyond_" + name + ".dat", "shrinkbeyond/" + name + ".dat"))
			.toList();
		FileFix fix = (FileFix) (Object) this;
		fix.addFileFixOperation(FileFixOperations.applyInFolders(FileRelation.DIMENSIONS_DATA, List.copyOf(moves)));
		fix.addFileFixOperation(FileFixOperations.groupMove(Map.of(
			"data", "dimensions/minecraft/overworld/data",
			"DIM-1/data", "dimensions/minecraft/the_nether/data",
			"DIM1/data", "dimensions/minecraft/the_end/data"
		), moves));
	}
}
