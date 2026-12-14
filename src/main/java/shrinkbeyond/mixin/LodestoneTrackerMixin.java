package shrinkbeyond.mixin;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiTypeIds;
import net.minecraft.world.item.component.LodestoneTracker;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.play.LittleUses;

/** The game does not know about lodestones that are only one pixel, and would have a compass forget them. */
@Mixin(LodestoneTracker.class)
abstract class LodestoneTrackerMixin {
	@Shadow
	@Final
	private Optional<GlobalPos> target;

	@Shadow
	@Final
	private boolean tracked;

	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$keepLittleLodestones(ServerLevel level, CallbackInfoReturnable<LodestoneTracker> info) {
		if (!this.tracked || this.target.isEmpty() || this.target.get().dimension() != level.dimension()) {
			return;
		}
		BlockPos pos = this.target.get().pos();
		// Whether a little one is still there can only be seen while that part of the world is loaded.
		if (level.isInWorldBounds(pos) && !level.getPoiManager().existsAtPosition(PoiTypeIds.LODESTONE, pos)
			&& (!level.isLoaded(pos) || LittleUses.hasLodestone(level, pos))) {
			info.setReturnValue((LodestoneTracker) (Object) this);
		}
	}
}
