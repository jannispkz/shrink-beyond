package shrinkbeyond.mixin;

import net.minecraft.world.entity.animal.Ocelot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Ocelot.class)
public interface OcelotTrustAccessor {
	@Invoker("isTrusting")
	boolean shrinkbeyond$isTrusting();
}
