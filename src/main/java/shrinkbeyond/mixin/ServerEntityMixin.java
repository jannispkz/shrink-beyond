package shrinkbeyond.mixin;

import net.minecraft.server.level.ServerEntity;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import shrinkbeyond.size.TinySize;

@Mixin(ServerEntity.class)
abstract class ServerEntityMixin {
	@Shadow
	@Final
	private Entity entity;

	/** Friends only hear about steps longer than this, which is several steps of a tiny player. */
	@ModifyConstant(method = "sendChanges", constant = @Constant(doubleValue = 7.6293945E-6F))
	private double shrinkbeyond$shareSmallSteps(double shortest) {
		return shortest * Math.pow(TinySize.scaleOf(this.entity), 2);
	}
}
