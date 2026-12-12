package shrinkbeyond.mixin;

import java.util.Objects;
import java.util.UUID;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/** A tiny item on the floor is as small to a tiny player as a normal one is to a normal player, and falls like it. */
@Mixin(ItemEntity.class)
abstract class ItemEntityMixin extends Entity {
	@Shadow
	@Final
	private static EntityDataAccessor<ItemStack> DATA_ITEM;

	@Shadow
	@Nullable
	private UUID thrower;

	@Shadow
	public abstract ItemStack getItem();

	private ItemEntityMixin(EntityType<?> type, Level level) {
		super(type, level);
	}

	@Unique
	private double shrinkbeyond$scale() {
		return TinyItem.isTiny(this.getItem()) ? TinySize.TINY_SCALE : 1.0;
	}

	@Override
	public EntityDimensions getDimensions(Pose pose) {
		return super.getDimensions(pose).scale((float) this.shrinkbeyond$scale());
	}

	/** An item stuck in something is pushed out, no harder than it falls. */
	@Override
	protected void moveTowardsClosestSpace(double x, double y, double z) {
		super.moveTowardsClosestSpace(x, y, z);
		this.setDeltaMovement(this.getDeltaMovement().scale(this.shrinkbeyond$scale()));
	}

	@Inject(method = "onSyncedDataUpdated", at = @At("TAIL"))
	private void shrinkbeyond$fitTheItem(EntityDataAccessor<?> key, CallbackInfo info) {
		if (DATA_ITEM.equals(key)) {
			this.refreshDimensions();
		}
	}

	@Inject(method = "getDefaultGravity", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$fallSlower(CallbackInfoReturnable<Double> info) {
		info.setReturnValue(info.getReturnValue() * this.shrinkbeyond$scale());
	}

	/** A drop or two of water is deep enough for a tiny thing to float in. The game compares as doubles. */
	@ModifyConstant(method = "tick", constant = @Constant(doubleValue = 0.1F))
	private double shrinkbeyond$floatInLess(double depth) {
		return depth * this.shrinkbeyond$scale();
	}

	/** And it comes up no faster for its size. */
	@ModifyConstant(method = "setUnderwaterMovement", constant = @Constant(doubleValue = 0.06F))
	private double shrinkbeyond$riseNoFaster(double speed) {
		return speed * this.shrinkbeyond$scale();
	}

	@ModifyConstant(method = "setUnderwaterMovement", constant = @Constant(floatValue = 5.0E-4F))
	private float shrinkbeyond$riseGently(float push) {
		return (float) (push * this.shrinkbeyond$scale());
	}

	/** No blast breaks a nether star, of any size. */
	@Redirect(method = "hurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/world/item/Item;)Z"))
	private boolean shrinkbeyond$tinyStar(ItemStack stack, Item star) {
		return TinyItem.grow(stack).is(star);
	}

	/** What a player dug out or threw stays apart from what is somebody else's, or undoing would take that too. */
	@Inject(method = "tryToMerge", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$keepApart(ItemEntity other, CallbackInfo info) {
		if (TinyItem.isTiny(this.getItem()) && !Objects.equals(this.thrower, ((ItemThrowerAccessor) other).shrinkbeyond$thrower())) {
			info.cancel();
		}
	}

	/** Otherwise tiny items would jump together from half a block apart. */
	@ModifyConstant(method = "mergeWithNeighbours", constant = @Constant(doubleValue = 0.5))
	private double shrinkbeyond$mergeNearby(double reach) {
		return reach * this.shrinkbeyond$scale();
	}
}
