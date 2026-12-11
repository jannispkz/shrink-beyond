package shrinkbeyond.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.ForgeEventFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.play.LittleGolems;
import shrinkbeyond.size.TinyAnimals;

@Mixin(SnowGolem.class)
abstract class LittleSnowGolemMixin {
	/** A little snow golem leaves little snow behind, and no big snow. */
	@Redirect(
		method = "aiStep",
		at = @At(value = "INVOKE", target = "Lnet/minecraftforge/event/ForgeEventFactory;getMobGriefingEvent(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;)Z", remap = false)
	)
	private boolean shrinkbeyond$littleSnow(Level level, Entity golem) {
		boolean may = ForgeEventFactory.getMobGriefingEvent(level, golem);
		if (!may || !TinyAnimals.is(golem)) {
			return may;
		}
		LittleGolems.snow((ServerLevel) level, golem);
		return false;
	}

	/** And throws little snowballs. */
	@Inject(method = "performRangedAttack", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$littleSnowball(LivingEntity target, float power, CallbackInfo info) {
		SnowGolem golem = (SnowGolem) (Object) this;
		if (TinyAnimals.is(golem)) {
			LittleGolems.throwSnowball(golem, target);
			info.cancel();
		}
	}
}
