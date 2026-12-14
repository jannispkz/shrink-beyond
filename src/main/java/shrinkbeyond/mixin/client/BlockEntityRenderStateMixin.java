package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.ShellCut;

/** Remembers the holes in a chest, pot or sign until it is drawn. */
@Mixin(BlockEntityRenderState.class)
abstract class BlockEntityRenderStateMixin implements ShellCut.Holder {
	@Unique
	@Nullable
	private ShellCut.Left shrinkbeyond$left;

	@Override
	public ShellCut.Left shrinkbeyond$left() {
		return this.shrinkbeyond$left;
	}

	@Override
	public void shrinkbeyond$setLeft(@Nullable ShellCut.Left left) {
		this.shrinkbeyond$left = left;
	}

	@Inject(method = "extractBase", at = @At("TAIL"))
	private static void shrinkbeyond$findHoles(
		BlockEntity entity, BlockEntityRenderState state, @Nullable ModelFeatureRenderer.CrumblingOverlay breaking, CallbackInfo info
	) {
		ShellCut.remember(entity, state);
	}
}
