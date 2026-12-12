package shrinkbeyond.mixin;

import java.util.UUID;
import net.minecraft.world.entity.item.ItemEntity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Whose item this is also counts while they are not around, which the game itself does not say. */
@Mixin(ItemEntity.class)
public interface ItemThrowerAccessor {
	@Nullable
	@Accessor("thrower")
	UUID shrinkbeyond$thrower();
}
