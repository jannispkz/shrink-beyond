package shrinkbeyond.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.depth.Depth;
import shrinkbeyond.play.TinyGear;

@Mixin(Gui.class)
abstract class GuiMixin {
	/** A tiny pumpkin is just as much in the way of the view as a normal one. */
	@Redirect(method = "renderCameraOverlays", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/world/item/Item;)Z"))
	private boolean shrinkbeyond$tinyPumpkinView(ItemStack worn, Item pumpkin) {
		return TinyGear.counts(worn, pumpkin, Minecraft.getInstance().player);
	}

	/** Nobody runs out of air among the microbes, so there are no bubbles to show. */
	@Redirect(method = "renderPlayerHealth", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isEyeInFluid(Lnet/minecraft/tags/TagKey;)Z"))
	private boolean shrinkbeyond$hideBubbles(Player player, TagKey<Fluid> fluid) {
		return Depth.of(player.level()) != Depth.MICROBES && player.isEyeInFluid(fluid);
	}
}
