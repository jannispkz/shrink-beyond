package shrinkbeyond.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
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
import shrinkbeyond.size.TinyOrbs;
import shrinkbeyond.size.TinySize;

/** Experience flies to a tiny player the way it flies to a normal one, with everything about it made tiny. */
@Mixin(ExperienceOrb.class)
abstract class ExperienceOrbMixin extends Entity implements TinyOrbs.Orb {
	@Unique
	private static final EntityDataAccessor<Boolean> shrinkbeyond$TINY = SynchedEntityData.defineId(ExperienceOrb.class, EntityDataSerializers.BOOLEAN);
	@Unique
	private static final String shrinkbeyond$SAVED = "shrinkbeyond:tiny";

	@Shadow
	private Player followingPlayer;

	private ExperienceOrbMixin(EntityType<?> type, Level level) {
		super(type, level);
	}

	@Override
	public boolean shrinkbeyond$isTiny() {
		return this.entityData.get(shrinkbeyond$TINY);
	}

	/** It hops as far as its size, in as much time as any other. */
	@Override
	public void shrinkbeyond$shrink() {
		this.entityData.set(shrinkbeyond$TINY, true);
		this.setDeltaMovement(this.getDeltaMovement().scale(TinySize.TINY_SCALE));
		this.refreshDimensions();
	}

	@Inject(method = "defineSynchedData", at = @At("TAIL"))
	private void shrinkbeyond$defineSize(SynchedEntityData.Builder data, CallbackInfo info) {
		data.define(shrinkbeyond$TINY, false);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> changed) {
		super.onSyncedDataUpdated(changed);
		if (shrinkbeyond$TINY.equals(changed) && this.level().isClientSide && this.shrinkbeyond$isTiny()) {
			this.setDeltaMovement(this.getDeltaMovement().scale(TinySize.TINY_SCALE));
			this.refreshDimensions();
		}
	}

	@Override
	public EntityDimensions getDimensions(Pose pose) {
		EntityDimensions normal = super.getDimensions(pose);
		return this.shrinkbeyond$isTiny() ? normal.scale((float) TinySize.TINY_SCALE) : normal;
	}

	@Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
	private void shrinkbeyond$saveSize(CompoundTag saved, CallbackInfo info) {
		if (this.shrinkbeyond$isTiny()) {
			saved.putBoolean(shrinkbeyond$SAVED, true);
		}
	}

	@Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
	private void shrinkbeyond$loadSize(CompoundTag saved, CallbackInfo info) {
		if (saved.getBoolean(shrinkbeyond$SAVED)) {
			this.entityData.set(shrinkbeyond$TINY, true);
			this.refreshDimensions();
		}
	}

	/** A tiny one and a normal one stay apart. */
	@Inject(method = "canMerge(Lnet/minecraft/world/entity/ExperienceOrb;)Z", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$staySmall(ExperienceOrb other, CallbackInfoReturnable<Boolean> info) {
		if (TinyOrbs.is(other) != this.shrinkbeyond$isTiny()) {
			info.setReturnValue(false);
		}
	}

	@Unique
	private double shrinkbeyond$scale() {
		return this.followingPlayer == null ? 1.0 : TinySize.scaleOf(this.followingPlayer);
	}

	/** The nearest of those it is close enough to for their size. */
	@Redirect(
		method = "scanForEntities",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getNearestPlayer(Lnet/minecraft/world/entity/Entity;D)Lnet/minecraft/world/entity/player/Player;")
	)
	private Player shrinkbeyond$noticeWhoIsNear(Level level, Entity orb, double reach) {
		return level.getNearestPlayer(
			orb.getX(), orb.getY(), orb.getZ(), reach,
			found -> !found.isSpectator() && found.distanceToSqr(orb) < Mth.square(reach * TinySize.scaleOf(found))
		);
	}

	@ModifyConstant(method = {"tick", "scanForEntities"}, constant = @Constant(doubleValue = 64.0))
	private double shrinkbeyond$reachSquared(double reach) {
		return reach * Mth.square(this.shrinkbeyond$scale());
	}

	/** How far it is pulled from, and how hard. */
	@ModifyConstant(method = "tick", constant = {@Constant(doubleValue = 8.0), @Constant(doubleValue = 0.1)})
	private double shrinkbeyond$pull(double value) {
		return value * this.shrinkbeyond$scale();
	}

	@Inject(method = "getDefaultGravity", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$fallSlower(CallbackInfoReturnable<Double> info) {
		info.setReturnValue(info.getReturnValue() * Math.min(this.shrinkbeyond$scale(), this.shrinkbeyond$isTiny() ? TinySize.TINY_SCALE : 1.0));
	}
}
