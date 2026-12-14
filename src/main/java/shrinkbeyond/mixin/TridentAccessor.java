package shrinkbeyond.mixin;

import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Whether a trident already hit someone. */
@Mixin(ThrownTrident.class)
public interface TridentAccessor {
	@Accessor("dealtDamage")
	boolean shrinkbeyond$dealtDamage();
}
