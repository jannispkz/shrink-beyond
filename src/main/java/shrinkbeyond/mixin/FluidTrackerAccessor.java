package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What the game notes about one fluid that something is in. */
@Mixin(targets = "net.minecraft.world.entity.EntityFluidInteraction$Tracker")
public interface FluidTrackerAccessor {
	@Accessor("fluidType")
	Holder<Fluid> shrinkbeyond$fluid();

	@Accessor("height")
	double shrinkbeyond$height();

	@Accessor("height")
	void shrinkbeyond$setHeight(double height);

	@Nullable
	@Accessor("pos")
	BlockPos shrinkbeyond$pos();

	@Accessor("pos")
	void shrinkbeyond$setPos(BlockPos pos);

	@Accessor("eyesInside")
	void shrinkbeyond$setEyesInside(boolean inside);
}
