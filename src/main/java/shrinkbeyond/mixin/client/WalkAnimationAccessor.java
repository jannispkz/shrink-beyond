package shrinkbeyond.mixin.client;

import net.minecraft.world.entity.WalkAnimationState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(WalkAnimationState.class)
public interface WalkAnimationAccessor {
	@Accessor("speedOld")
	void shrinkbeyond$setOldSpeed(float speed);

	@Accessor("position")
	void shrinkbeyond$setPosition(float position);
}
