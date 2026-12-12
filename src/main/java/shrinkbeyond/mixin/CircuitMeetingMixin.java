package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraftforge.fluids.FluidInteractionRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.circuit.SurfaceBlock;

@Mixin(value = FluidInteractionRegistry.class, remap = false)
abstract class CircuitMeetingMixin {
	/** The room above the surface counts as wet, but little lava beside it touches nothing there. */
	@Redirect(
		method = "canInteract",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraftforge/fluids/FluidInteractionRegistry$HasFluidInteraction;test(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/material/FluidState;)Z"
		)
	)
	private static boolean shrinkbeyond$notAboveTheSurface(
		FluidInteractionRegistry.HasFluidInteraction meets, Level level, BlockPos pos, BlockPos beside, FluidState fluid
	) {
		return !(level.getBlockState(beside).getBlock() instanceof SurfaceBlock) && meets.test(level, pos, beside, fluid);
	}
}
