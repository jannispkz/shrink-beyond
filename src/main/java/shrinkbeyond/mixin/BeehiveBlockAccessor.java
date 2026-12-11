package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BeehiveBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(BeehiveBlock.class)
public interface BeehiveBlockAccessor {
	@Invoker("angerNearbyBees")
	void shrinkbeyond$angerNearbyBees(Level level, BlockPos pos);
}
