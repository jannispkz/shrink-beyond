package shrinkbeyond.mixin;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.circuit.Circuits;

/** A little button is in the hidden world, and the arrows that hit it are not. */
@Mixin(ButtonBlock.class)
abstract class AcrossButtonMixin {
	@Redirect(
		method = "checkPressed",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;")
	)
	private <T extends Entity> List<T> shrinkbeyond$whatIsReallyThere(Level level, Class<T> kind, AABB box) {
		// The whole pixel, as an arrow stops a little short of what it flew into.
		return Circuits.isHidden(level)
			? Circuits.standingOn(new AABB(BlockPos.containing(box.getCenter())), kind)
			: level.getEntitiesOfClass(kind, box);
	}
}
