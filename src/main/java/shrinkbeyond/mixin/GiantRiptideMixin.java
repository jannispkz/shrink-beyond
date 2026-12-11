package shrinkbeyond.mixin;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.TridentItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.giant.GiantSize;

@Mixin(TridentItem.class)
abstract class GiantRiptideMixin {
	/** A giant's dash with a riptide trident is as much longer as they are faster, like their walk and their glide. */
	@Redirect(method = "releaseUsing", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;push(DDD)V"))
	private void shrinkbeyond$dashAtTheirPace(Player player, double x, double y, double z) {
		double pace = GiantSize.pace(player);
		player.push(x * pace, y * pace, z * pace);
	}
}
