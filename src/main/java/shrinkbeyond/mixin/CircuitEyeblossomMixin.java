package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.level.block.EyeblossomBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.circuit.Hidden;

/** Little eyeblossoms open when it is night where they really are. */
@Mixin({EyeblossomBlock.class, FlowerPotBlock.class})
abstract class CircuitEyeblossomMixin {
	@Redirect(
		method = {"tryChangingState", "randomTick"}, require = 1,
		at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;environmentAttributes()Lnet/minecraft/world/attribute/EnvironmentAttributeSystem;")
	)
	private EnvironmentAttributeSystem shrinkbeyond$realNight(ServerLevel level, BlockState state, ServerLevel same, BlockPos pos, RandomSource random) {
		Hidden.Place place = Circuits.isHidden(level) ? Hidden.real(Vec3.atCenterOf(pos)) : null;
		return (place != null ? place.level() : level).environmentAttributes();
	}
}
