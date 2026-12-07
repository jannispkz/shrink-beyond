package shrinkbeyond.mixin;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.size.Mushrooms;
import shrinkbeyond.size.TinySize;

@Mixin(BlockItem.class)
abstract class BlockItemMixin {
	/** Mushrooms are eaten unless you sneak, and tiny players cannot place full size blocks. */
	@Redirect(
		method = "useOn",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/BlockItem;place(Lnet/minecraft/world/item/context/BlockPlaceContext;)Lnet/minecraft/world/InteractionResult;")
	)
	private InteractionResult shrinkbeyond$decidePlacing(BlockItem item, BlockPlaceContext context) {
		Player player = context.getPlayer();
		if (player != null && TinySize.isTiny(player)) {
			if (player instanceof ServerPlayer && !context.getItemInHand().has(DataComponents.FOOD)) {
				player.displayClientMessage(Component.translatable("message.shrinkbeyond.too_big_to_place"), true);
			}
			return InteractionResult.FAIL;
		}
		if (player != null && Mushrooms.isMushroom(context.getItemInHand()) && !player.isSecondaryUseActive()) {
			return InteractionResult.PASS;
		}
		return item.place(context);
	}
}
