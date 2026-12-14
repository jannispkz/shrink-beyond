package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.WebBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.interact.Webs;
import shrinkbeyond.size.TinySize;

@Mixin(WebBlock.class)
abstract class TinyBodyWebMixin {
	@Inject(method = "entityInside", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$trap(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects, boolean precise, CallbackInfo info) {
		if (entity instanceof Player player && TinySize.isTiny(player) && !player.hasEffect(MobEffects.WEAVING)) {
			if (!Webs.isFree(player)) {
				player.makeStuckInBlock(state, Webs.HOLD);
			}
			info.cancel();
		}
	}
}
