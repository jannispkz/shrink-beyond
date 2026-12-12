package shrinkbeyond.mixin;

import net.minecraft.advancements.critereon.EntityTypePredicate;
import net.minecraft.core.HolderSet;
import net.minecraft.world.entity.EntityType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.little.Littles;

/** A tiny trident counts as a trident, which is what Channeling looks for. */
@Mixin(EntityTypePredicate.class)
abstract class EntityTypePredicateMixin {
	@Shadow
	@Final
	private HolderSet<EntityType<?>> types;

	@Inject(method = "matches", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$tinyTridents(EntityType<?> type, CallbackInfoReturnable<Boolean> info) {
		if (type == Littles.TRIDENT.get() && EntityType.TRIDENT.is(this.types)) {
			info.setReturnValue(true);
		}
	}
}
