package shrinkbeyond.mixin;

import net.minecraft.world.level.block.RedStoneWireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RedStoneWireBlock.class)
public interface CircuitWireAccessor {
	@Accessor("shouldSignal")
	boolean shrinkbeyond$shouldSignal();

	@Accessor("shouldSignal")
	void shrinkbeyond$setShouldSignal(boolean shouldSignal);
}
