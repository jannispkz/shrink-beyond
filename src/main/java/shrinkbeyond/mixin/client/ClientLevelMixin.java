package shrinkbeyond.mixin.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ColorResolver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.client.GiantClient;
import shrinkbeyond.client.OldPlace;
import shrinkbeyond.depth.Depth;

@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
	/** The grass between the pixels is as green as the grass the player came from. */
	@Inject(method = "getBlockTint", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$sameGrass(BlockPos pos, ColorResolver resolver, CallbackInfoReturnable<Integer> result) {
		if (OldPlace.biome() != null && Depth.of((ClientLevel) (Object) this) == Depth.GAP) {
			result.setReturnValue(resolver.getColor(OldPlace.biome(), pos.getX(), pos.getZ()));
		}
	}

	/** The biggest giants have their heads so far up that the sky above them is nearly black. */
	@Inject(method = "getSkyColor", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$thinAir(Vec3 position, float partialTick, CallbackInfoReturnable<Vec3> colour) {
		float space = GiantClient.space();
		if (space > 0.0F) {
			colour.setReturnValue(colour.getReturnValue().scale(1.0 - 0.97 * space));
		}
	}
}
