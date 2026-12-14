package shrinkbeyond.mixin;

import net.minecraft.advancements.predicates.entity.EntityTypePredicate;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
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

	@Inject(method = "matches(Lnet/minecraft/core/Holder;)Z", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$tinyTridents(Holder<EntityType<?>> type, CallbackInfoReturnable<Boolean> info) {
		if (type.value() == Littles.TRIDENT.get() && this.types.contains(EntityTypes.TRIDENT.builtInRegistryHolder())) {
			info.setReturnValue(true);
		}
	}
}
