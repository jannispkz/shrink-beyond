package shrinkbeyond.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Whether someone holds the jump button. */
@Mixin(LivingEntity.class)
public interface JumpingAccessor {
	@Accessor("jumping")
	boolean shrinkbeyond$isJumping();
}
