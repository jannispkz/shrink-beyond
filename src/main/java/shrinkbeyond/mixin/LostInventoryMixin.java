package shrinkbeyond.mixin;

import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyDrops;

/** What someone lost by dying waits for them when it is tiny. */
@Mixin(Inventory.class)
abstract class LostInventoryMixin {
	@Redirect(
		method = "dropAll",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;createItemStackToDrop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;")
	)
	private ItemEntity shrinkbeyond$waitForThem(Player player, ItemStack stack, boolean around, boolean thrown) {
		return TinyDrops.lost(player, stack, around, thrown);
	}
}
