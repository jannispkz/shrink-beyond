package shrinkbeyond.mixin;

import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.sensing.TemptingSensor;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.interact.TinyFood;

/** The same for the newer kind of animals, with brains. */
@Mixin(TemptingSensor.class)
abstract class TinyFoodSensorMixin {
	@Unique
	private PathfinderMob shrinkbeyond$looking;

	@Inject(method = "doTick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/PathfinderMob;)V", at = @At("HEAD"))
	private void shrinkbeyond$whoLooks(ServerLevel level, PathfinderMob mob, CallbackInfo info) {
		this.shrinkbeyond$looking = mob;
	}

	@SuppressWarnings("unchecked")
	@Redirect(method = "isTemptation", at = @At(value = "INVOKE", target = "Ljava/util/function/Predicate;test(Ljava/lang/Object;)Z"))
	private boolean shrinkbeyond$smellTinyFood(Predicate<?> food, Object held) {
		return ((Predicate<ItemStack>) food).test(TinyFood.seenBy(this.shrinkbeyond$looking, (ItemStack) held));
	}
}
