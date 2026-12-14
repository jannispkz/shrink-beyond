package shrinkbeyond.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.SectionPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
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

	@Inject(method = "getRelativeFrom", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$seeAllTheLand(
		long camera, SectionRenderDispatcher.RenderSection section, Direction direction, CallbackInfoReturnable<SectionRenderDispatcher.RenderSection> info
	) {
		Entity giant = Minecraft.getInstance().getCameraEntity();
		if (giant == null || this.viewArea == null || !GiantSize.isColossal(giant)) {
			return;
		}
		long next = section.getNeighborSectionNode(direction);
		double x = SectionPos.sectionToBlockCoord(SectionPos.x(next)) + 8.0;
		double z = SectionPos.sectionToBlockCoord(SectionPos.z(next)) + 8.0;
		double cameraX = SectionPos.sectionToBlockCoord(SectionPos.x(camera)) + 8.0;
		double cameraZ = SectionPos.sectionToBlockCoord(SectionPos.z(camera)) + 8.0;
		double reach = this.viewArea.getViewDistance() * 16.0 + 8.0;
		// The game looks for land starting at the camera, which behind a giant can be further out than the land goes.
		boolean near = Math.abs(x - giant.getX()) <= Math.max(reach, Math.abs(cameraX - giant.getX()) + 16.0)
			&& Math.abs(z - giant.getZ()) <= Math.max(reach, Math.abs(cameraZ - giant.getZ()) + 16.0);
		info.setReturnValue(near ? ((ViewAreaAccessor) this.viewArea).shrinkbeyond$section(next) : null);
	}
}
