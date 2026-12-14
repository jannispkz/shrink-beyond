package shrinkbeyond.client;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

/** The game notes down what a creature looks like, and then draws from its notes. This tells whose notes they are. */
public final class Drawn {
	/** Implemented by the notes about every entity. */
	public interface Holder {
		@Nullable
		Entity shrinkbeyond$entity();

		void shrinkbeyond$setEntity(Entity entity);
	}

	private Drawn() {
	}

	/** Who this is about, or null when it was made up for something that is not in the world. */
	@Nullable
	public static Entity of(EntityRenderState state) {
		return ((Holder) state).shrinkbeyond$entity();
	}

	public static void remember(EntityRenderState state, Entity entity) {
		((Holder) state).shrinkbeyond$setEntity(entity);
	}
}
