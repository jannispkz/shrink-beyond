package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.MushroomBlock;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.circuit.Hidden;

/** A little mushroom feels the light where it really is. The hidden world is lit all over, too bright for it. */
@Mixin(MushroomBlock.class)
abstract class CircuitMushroomMixin {
	@Redirect(method = "canSpreadTo(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/LevelReader;getRawBrightness(Lnet/minecraft/core/BlockPos;I)I"))
	private static int shrinkbeyond$realLight(LevelReader level, BlockPos pos, int darkening) {
		Hidden.Place place = Circuits.isHidden(level) ? Hidden.real(Vec3.atCenterOf(pos)) : null;
		return place != null
			? place.level().getRawBrightness(BlockPos.containing(place.at()), darkening)
			: level.getRawBrightness(pos, darkening);
	}
}
