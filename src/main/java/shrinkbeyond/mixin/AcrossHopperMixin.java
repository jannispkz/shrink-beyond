package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DropperBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraftforge.items.VanillaInventoryCodeHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.play.BigNeighbours;
import shrinkbeyond.play.TinyItem;

/** Little containers are no reason for a big dropper or hopper to stop doing what it did before. */
@Mixin(value = VanillaInventoryCodeHooks.class, remap = false)
abstract class AcrossHopperMixin {
	/** What is not tiny does not fit in them, so a dropper spits it out as always instead of holding on to it. */
	@Inject(method = "dropperInsertHook", at = @At("HEAD"), cancellable = true)
	private static void shrinkbeyond$spitBigThings(
		Level level, BlockPos pos, DispenserBlockEntity dropper, int slot, ItemStack stack, CallbackInfoReturnable<Boolean> info
	) {
		BlockPos front = pos.relative(level.getBlockState(pos).getValue(DropperBlock.FACING));
		if (!TinyItem.isTiny(stack) && level.getBlockEntity(front) instanceof PixelBlockEntity) {
			info.setReturnValue(true);
		}
	}

	/** A hopper with nothing to take out of the little things above it still picks up what lies in it. */
	@Inject(method = "extractHook", at = @At("HEAD"), cancellable = true)
	private static void shrinkbeyond$pickUpAnyway(Level level, Hopper hopper, CallbackInfoReturnable<Boolean> info) {
		BlockPos above = BlockPos.containing(hopper.getLevelX(), hopper.getLevelY() + 1.0, hopper.getLevelZ());
		if (level.getBlockEntity(above) instanceof PixelBlockEntity pixels && !BigNeighbours.hasSomethingForBelow(pixels)) {
			info.setReturnValue(null);
		}
	}
}
