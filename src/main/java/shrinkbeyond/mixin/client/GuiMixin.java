package shrinkbeyond.mixin.client;

import net.minecraft.client.gui.Gui;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.Fluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.depth.Depth;

@Mixin(Gui.class)
abstract class GuiMixin {
	/** Nobody runs out of air among the microbes, so there are no bubbles to show. */
	@Redirect(method = "renderPlayerHealth", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isEyeInFluid(Lnet/minecraft/tags/TagKey;)Z"))
	private boolean shrinkbeyond$hideBubbles(Player player, TagKey<Fluid> fluid) {
		return Depth.of(player.level()) != Depth.MICROBES && player.isEyeInFluid(fluid);
	}
}
