package shrinkbeyond.mixin;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import shrinkbeyond.giant.GiantSize;

/** A giant's fishing line is as much longer as they are bigger, or it would break before it reached the ground. */
@Mixin(FishingHook.class)
abstract class GiantLineMixin {
	/** The length is kept squared. */
	@ModifyConstant(method = "shouldStopFishing", constant = @Constant(doubleValue = 1024.0))
	private double shrinkbeyond$longerLine(double length, Player player) {
		double scale = GiantSize.scaleOf(player);
		return length * scale * scale;
	}

	/** And the bobber is seen as far off as the line goes. */
	@ModifyConstant(method = "shouldRenderAtSqrDistance", constant = @Constant(doubleValue = 4096.0))
	private double shrinkbeyond$seenFromUpThere(double distance) {
		double scale = GiantSize.scaleOf(((FishingHook) (Object) this).getPlayerOwner());
		return distance * scale * scale;
	}
}
