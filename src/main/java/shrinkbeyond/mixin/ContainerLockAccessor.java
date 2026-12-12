package shrinkbeyond.mixin;

import net.minecraft.world.LockCode;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What opens a locked container. Asking the container itself also tells the player that it is locked. */
@Mixin(BaseContainerBlockEntity.class)
public interface ContainerLockAccessor {
	@Accessor("lockKey")
	LockCode shrinkbeyond$lockKey();
}
