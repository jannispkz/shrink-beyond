package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import shrinkbeyond.client.Drawn;

@Mixin(EntityRenderState.class)
abstract class EntityRenderStateMixin implements Drawn.Holder {
	@Unique
	@Nullable
	private Entity shrinkbeyond$entity;

	@Override
	@Nullable
	public Entity shrinkbeyond$entity() {
		return this.shrinkbeyond$entity;
	}

	@Override
	public void shrinkbeyond$setEntity(Entity entity) {
		this.shrinkbeyond$entity = entity;
	}
}
