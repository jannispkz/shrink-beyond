package shrinkbeyond.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.size.TinyAnimals;
import shrinkbeyond.size.TinySize;

@Mixin(Monster.class)
abstract class TinyMonsterMixin {
	/** A tiny spider keeps nobody big awake, and someone tiny only when it is near for their size. */
	@Inject(method = "isPreventingPlayerRest", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$onlyWorryTinyOnes(ServerLevel level, Player sleeper, CallbackInfoReturnable<Boolean> info) {
		Monster self = (Monster) (Object) this;
		if (TinyAnimals.is(self)) {
			info.setReturnValue(TinySize.isTiny(sleeper) && self.closerThan(sleeper, 8.0 * TinySize.TINY_SCALE, 5.0 * TinySize.TINY_SCALE));
		}
	}
}
