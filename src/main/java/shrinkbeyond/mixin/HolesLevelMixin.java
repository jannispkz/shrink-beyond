package shrinkbeyond.mixin;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import shrinkbeyond.interact.Holes;

@Mixin(Level.class)
abstract class HolesLevelMixin implements Holes.Holder {
	@Unique
	private final Map<Long, Holes.Dug> shrinkbeyond$holes = new ConcurrentHashMap<>();

	@Override
	public Map<Long, Holes.Dug> shrinkbeyond$holes() {
		return this.shrinkbeyond$holes;
	}
}
