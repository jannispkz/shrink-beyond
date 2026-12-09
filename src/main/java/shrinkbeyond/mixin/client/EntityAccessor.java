package shrinkbeyond.mixin.client;

import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** For things that are only drawn, and never ride or swim by themselves. */
@Mixin(Entity.class)
public interface EntityAccessor {
	@Accessor("vehicle")
	void shrinkbeyond$setVehicle(@Nullable Entity vehicle);

	@Accessor("wasTouchingWater")
	void shrinkbeyond$setTouchingWater(boolean touching);
}
