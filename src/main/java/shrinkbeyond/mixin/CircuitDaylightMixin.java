package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.DaylightDetectorBlock;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.circuit.Hidden;

/** A little daylight detector sees the sky of where it really is. */
@Mixin(DaylightDetectorBlock.class)
abstract class CircuitDaylightMixin {
	@Redirect(method = "updateSignalStrength", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBrightness(Lnet/minecraft/world/level/LightLayer;Lnet/minecraft/core/BlockPos;)I"))
	private static int shrinkbeyond$realSky(Level level, LightLayer layer, BlockPos pos) {
		Hidden.Place place = Circuits.isHidden(level) ? Hidden.real(Vec3.atCenterOf(pos)) : null;
		if (place != null) {
			BlockPos block = BlockPos.containing(place.at());
			return Math.max(place.level().getBrightness(layer, block), place.level().getBrightness(layer, block.above()));
		}
		return level.getBrightness(layer, pos);
	}
}
