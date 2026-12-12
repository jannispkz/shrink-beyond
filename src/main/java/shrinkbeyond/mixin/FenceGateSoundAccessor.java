package shrinkbeyond.mixin;

import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.sounds.SoundEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(FenceGateBlock.class)
public interface FenceGateSoundAccessor {
	@Accessor(value = "openSound", remap = false)
	SoundEvent shrinkbeyond$opens();

	@Accessor(value = "closeSound", remap = false)
	SoundEvent shrinkbeyond$closes();
}
