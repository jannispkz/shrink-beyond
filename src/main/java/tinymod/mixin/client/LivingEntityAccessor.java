package tinymod.mixin.client;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LivingEntity.class)
public interface LivingEntityAccessor {
	@Accessor("attackStrengthTicker")
	int tinymod$attackStrength();

	@Accessor("attackStrengthTicker")
	void tinymod$setAttackStrength(int ticks);
}
