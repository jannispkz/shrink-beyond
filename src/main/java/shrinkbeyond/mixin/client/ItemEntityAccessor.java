package shrinkbeyond.mixin.client;

import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ItemEntity.class)
public interface ItemEntityAccessor {
	@Accessor("age")
	void shrinkbeyond$setAge(int ticks);

	@Mutable
	@Accessor("bobOffs")
	void shrinkbeyond$setBobOffset(float offset);
}
