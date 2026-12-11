package shrinkbeyond.mixin;

import net.minecraft.world.level.block.CarvedPumpkinBlock;
import net.minecraft.world.level.block.state.pattern.BlockPattern;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The shapes the game wakes golems from. */
@Mixin(CarvedPumpkinBlock.class)
public interface LittleGolemPumpkinAccessor {
	@Invoker("getOrCreateSnowGolemFull")
	BlockPattern shrinkbeyond$snowGolem();

	@Invoker("getOrCreateIronGolemFull")
	BlockPattern shrinkbeyond$ironGolem();
}
