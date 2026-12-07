package shrinkbeyond.mixin.client;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LivingEntity.class)
public interface LivingEntityAccessor {
	@Accessor("attackStrengthTicker")
	int shrinkbeyond$attackStrength();

	@Accessor("attackStrengthTicker")
	void shrinkbeyond$setAttackStrength(int ticks);
}
