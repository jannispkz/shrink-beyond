package shrinkbeyond.mixin;

import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.giant.GiantSize;

/** Villagers do not trade with someone who is sneaking, but crouching is how a giant gets to talk to them at all. */
@Mixin(Villager.class)
abstract class GiantTradeMixin {
	@Redirect(method = "mobInteract", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isSecondaryUseActive()Z"))
	private boolean shrinkbeyond$crouchToTrade(Player player) {
		return player.isSecondaryUseActive() && !GiantSize.isHuge(player);
	}
}
