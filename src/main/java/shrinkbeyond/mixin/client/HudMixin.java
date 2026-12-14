package shrinkbeyond.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.depth.Depth;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

@Mixin(Hud.class)
abstract class HudMixin {
	/** A tiny pumpkin is just as much in the way of the view as a normal one. */
	@Redirect(
		method = "extractCameraOverlays",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;get(Lnet/minecraft/core/component/DataComponentType;)Ljava/lang/Object;")
	)
	private Object shrinkbeyond$tinyPumpkinView(ItemStack worn, DataComponentType<?> kind) {
		return TinyItem.isTiny(worn) && TinySize.usesTinyThings(Minecraft.getInstance().player) ? TinyItem.grow(worn).get(kind) : worn.get(kind);
	}

	/** Nobody runs out of air among the microbes, so there are no bubbles to show. */
	@Redirect(
		method = "extractAirBubbles",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isEyeInFluid(Lnet/minecraft/tags/TagKey;)Z")
	)
	private boolean shrinkbeyond$hideBubbles(Player player, TagKey<Fluid> fluid) {
		return Depth.of(player.level()) != Depth.MICROBES && player.isEyeInFluid(fluid);
	}
}
