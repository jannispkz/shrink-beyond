package shrinkbeyond.mixin;

import java.util.UUID;
import net.minecraft.world.entity.animal.Fox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Fox.class)
public interface FoxTrustAccessor {
	@Invoker("trusts")
	boolean shrinkbeyond$trusts(UUID player);
}
