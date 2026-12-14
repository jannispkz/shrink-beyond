package shrinkbeyond.mixin.client;

import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import shrinkbeyond.client.Look;

/** Lets a face have shadows and light of its own. */
@Mixin(BakedQuad.class)
abstract class BakedQuadMixin implements Look.Holder {
	@Unique
	@Nullable
	private Look shrinkbeyond$look;

	@Override
	@Nullable
	public Look shrinkbeyond$look() {
		return this.shrinkbeyond$look;
	}

	@Override
	public void shrinkbeyond$setLook(Look look) {
		this.shrinkbeyond$look = look;
	}
}
