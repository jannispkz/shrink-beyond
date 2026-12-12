package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.play.LittleStands;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/** A little armour stand takes and gives tiny things, see {@link LittleStands}. */
@Mixin(ArmorStand.class)
abstract class LittleStandMixin {
	private ArmorStand shrinkbeyond$self() {
		return (ArmorStand) (Object) this;
	}

	/** Where a tiny thing goes is where the normal one would. */
	@ModifyArg(
		method = "interactAt",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/decoration/ArmorStand;getEquipmentSlotForItem(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/entity/EquipmentSlot;")
	)
	private ItemStack shrinkbeyond$asBigAsItIsWorn(ItemStack held) {
		return LittleStands.isLittle(this.shrinkbeyond$self()) ? TinyItem.grow(held) : held;
	}

	@Inject(method = "swapItem", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$swapTinyThings(Player player, EquipmentSlot slot, ItemStack held, InteractionHand hand, CallbackInfoReturnable<Boolean> info) {
		ArmorStand stand = this.shrinkbeyond$self();
		if (!LittleStands.isLittle(stand)) {
			return;
		}
		ItemStack worn = stand.getItemBySlot(slot);
		boolean fits = held.isEmpty() || TinyItem.isTiny(held);
		if (!fits) {
			info.setReturnValue(false);
		} else if (player.hasInfiniteMaterials() && worn.isEmpty() && !held.isEmpty()) {
			stand.setItemSlot(slot, TinyItem.grow(held.copyWithCount(1)));
			info.setReturnValue(true);
		} else if (held.getCount() <= 1) {
			stand.setItemSlot(slot, TinyItem.grow(held.copy()));
			player.setItemInHand(hand, TinyItem.shrink(worn.copy()));
			info.setReturnValue(true);
		} else if (worn.isEmpty()) {
			stand.setItemSlot(slot, TinyItem.grow(held.split(1)));
			info.setReturnValue(true);
		} else {
			info.setReturnValue(false);
		}
	}

	/** Seen from as far as other tiny things. */
	@Inject(method = "shouldRenderAtSqrDistance", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$seeFromFurtherOff(double distance, CallbackInfoReturnable<Boolean> info) {
		if (!info.getReturnValueZ() && LittleStands.isLittle(this.shrinkbeyond$self())) {
			info.setReturnValue(TinySize.isInSight(this.shrinkbeyond$self(), distance));
		}
	}

	/** Not from a big dispenser either: it would come back tiny. */
	@Inject(method = "canTakeItem", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$onlyByHand(ItemStack stack, CallbackInfoReturnable<Boolean> info) {
		if (LittleStands.isLittle(this.shrinkbeyond$self())) {
			info.setReturnValue(false);
		}
	}

	@Redirect(
		method = {"brokenByPlayer", "brokenByAnything"},
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;popResource(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;)V")
	)
	private void shrinkbeyond$dropTiny(Level level, BlockPos pos, ItemStack stack) {
		ArmorStand stand = this.shrinkbeyond$self();
		if (!LittleStands.isLittle(stand) || !(level instanceof ServerLevel server)) {
			Block.popResource(level, pos, stack);
		} else if (server.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS)) {
			PixelActions.dropTiny(server, stand.position(), stack);
		}
	}
}
