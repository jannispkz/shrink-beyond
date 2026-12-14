package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.MinecartBehavior;
import net.minecraft.world.entity.vehicle.minecart.OldMinecartBehavior;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.little.DrawnCart;

/** A little cart is drawn leaning with the little rails under it, not with the big block they are in. */
@Mixin(OldMinecartBehavior.class)
abstract class TinyCartLeanMixin extends MinecartBehavior {
	private TinyCartLeanMixin(AbstractMinecart minecart) {
		super(minecart);
	}

	@Redirect(
		method = {"getPos", "getPosOffs"},
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;")
	)
	private BlockState shrinkbeyond$leanWithLittleRails(Level level, BlockPos pos) {
		return this.minecart instanceof DrawnCart cart ? cart.track(pos) : level.getBlockState(pos);
	}
}
