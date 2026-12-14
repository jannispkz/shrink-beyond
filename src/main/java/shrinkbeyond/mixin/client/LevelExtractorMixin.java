package shrinkbeyond.mixin.client;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.client.TravelView;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.pixel.LittleChoking;
import shrinkbeyond.size.TinySize;

@Mixin(LevelExtractor.class)
abstract class LevelExtractorMixin {
	@Inject(method = "isEntityVisible", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$notThereYet(
		Entity entity, Frustum frustum, double x, double y, double z, float partialTick, long fading, CallbackInfoReturnable<Boolean> info
	) {
		if (TravelView.hides(entity)) {
			info.setReturnValue(false);
		}
	}

	/** The game skips whoever stands where the land is not drawn yet, but giants are seen from much further than their feet. */
	@Redirect(
		method = "isEntityVisible",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;isSectionCompiledAndVisible(Lnet/minecraft/core/BlockPos;J)Z")
	)
	private boolean shrinkbeyond$giantsAlwaysShow(
		LevelRenderer renderer, BlockPos feet, long fading, Entity entity, Frustum frustum, double x, double y, double z, float partialTick, long sameFading
	) {
		return GiantSize.isGiant(entity) || renderer.isSectionCompiledAndVisible(feet, fading);
	}

	/** A tiny head buried in little sand sees nothing but sand. */
	@Inject(method = "extractPlayerState", at = @At("TAIL"))
	private void shrinkbeyond$buried(Camera camera, DeltaTracker time, float partialTick, PlayerRenderState state, CallbackInfo info) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (state.blockOverlay != null || player == null || player.noPhysics || player.isSleeping() || !TinySize.fitsInTinyPlaces(player)) {
			return;
		}
		BlockState around = LittleChoking.blocksView(player.level(), player.getEyePosition());
		if (around != null) {
			TextureAtlasSprite looks = Minecraft.getInstance().getModelManager().getBlockStateModelSet().getParticleMaterial(around).sprite();
			state.blockOverlay = new PlayerRenderState.BlockOverlay(looks.atlasLocation(), looks.getU0(), looks.getV0(), looks.getU1(), looks.getV1());
		}
	}
}
