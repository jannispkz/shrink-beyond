package shrinkbeyond.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.fox.Fox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Fox.class)
public interface FoxTrustAccessor {
	@Invoker("trusts")
	boolean shrinkbeyond$trusts(LivingEntity player);
}
