package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.play.Hits;

@Mixin(MaceItem.class)
abstract class HitsMaceMixin {
	@Inject(method = "knockback", at = @At("HEAD"), cancellable = true)
	private static void shrinkbeyond$smallShockwave(Level level, Entity attacker, Entity target, CallbackInfo info) {
		if (!(attacker instanceof Player player)) {
			return;
		}
		double scale = Hits.weaponScale(player, player.getWeaponItem());
		if (scale < 1.0) {
			Hits.shockwave(level, player, target, scale);
			info.cancel();
		}
	}
}
