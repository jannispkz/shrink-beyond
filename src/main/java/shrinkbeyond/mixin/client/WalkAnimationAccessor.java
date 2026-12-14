package shrinkbeyond.mixin.client;

import net.minecraft.world.entity.WalkAnimationState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(WalkAnimationState.class)
public interface WalkAnimationAccessor {
	@Accessor("speedOld")
	void shrinkbeyond$setOldSpeed(float speed);

	@Accessor("position")
	float shrinkbeyond$position();

	@Accessor("positionScale")
	float shrinkbeyond$positionScale();

	@Accessor("positionScale")
	void shrinkbeyond$setPositionScale(float scale);

	@Accessor("position")
	void shrinkbeyond$setPosition(float position);
}
