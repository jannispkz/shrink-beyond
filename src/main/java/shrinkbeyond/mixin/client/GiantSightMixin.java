package shrinkbeyond.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.giant.GiantSize;

/**
 * The game only draws land that is close enough to the camera, also up and down. The eyes of the biggest giants are so
 * far above the ground, and the camera behind them so far back, that this would leave out most of the land around their
 * feet. For them, all the land around the giant counts.
 */
@Mixin(SectionOcclusionGraph.class)
abstract class GiantSightMixin {
	@Shadow
	private ViewArea viewArea;

	/** From so far up, the game's guess at what is hidden behind other land leaves holes in what is not. */
	@ModifyVariable(method = "runUpdates", at = @At("HEAD"), argsOnly = true)
	private boolean shrinkbeyond$hideNothing(boolean guessing) {
		Entity giant = Minecraft.getInstance().getCameraEntity();
		return guessing && (giant == null || !GiantSize.isColossal(giant));
	}

	@Inject(method = "getRelativeFrom", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$seeAllTheLand(
		BlockPos camera, SectionRenderDispatcher.RenderSection section, Direction direction, CallbackInfoReturnable<SectionRenderDispatcher.RenderSection> next
	) {
		Entity giant = Minecraft.getInstance().getCameraEntity();
		if (giant == null || this.viewArea == null || !GiantSize.isColossal(giant)) {
			return;
		}
		BlockPos pos = section.getRelativeOrigin(direction);
		double reach = this.viewArea.getViewDistance() * 16.0 + 8.0;
		// The game looks for land starting at the camera, which behind a giant can be further out than the land goes.
		boolean near = Math.abs(pos.getX() + 8.0 - giant.getX()) <= Math.max(reach, Math.abs(camera.getX() - giant.getX()) + 16.0)
			&& Math.abs(pos.getZ() + 8.0 - giant.getZ()) <= Math.max(reach, Math.abs(camera.getZ() - giant.getZ()) + 16.0);
		next.setReturnValue(near ? ((ViewAreaAccessor) this.viewArea).shrinkbeyond$sectionAt(pos) : null);
	}
}
