package shrinkbeyond.mixin;

import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.TripWireBlock;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.circuit.Circuits;

@Mixin(TripWireBlock.class)
abstract class CircuitTripWireMixin {
	@Redirect(
		method = "checkPressed(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;")
	)
	private List<Entity> shrinkbeyond$whoIsReallyThere(Level level, Entity except, AABB box) {
		return Circuits.isHidden(level) ? Circuits.standingOn(box, Entity.class) : level.getEntities(except, box);
	}
}
