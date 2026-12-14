package shrinkbeyond.mixin;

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
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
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
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.size.TinyOrbs;
import shrinkbeyond.size.TinySize;

/**
 * Experience flies to a tiny player the way it flies to a normal one, with everything about it made tiny. The game
 * measures how close someone is to the middle of their body, which on a giant is far up in the air, so for them it is
 * measured to the closest part of them.
 */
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
		if (shrinkbeyond$TINY.equals(changed) && this.level().isClientSide() && this.shrinkbeyond$isTiny()) {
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
	private void shrinkbeyond$saveSize(ValueOutput saved, CallbackInfo info) {
		if (this.shrinkbeyond$isTiny()) {
			saved.putBoolean(shrinkbeyond$SAVED, true);
		}
	}

	@Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
	private void shrinkbeyond$loadSize(ValueInput saved, CallbackInfo info) {
		if (saved.getBooleanOr(shrinkbeyond$SAVED, false)) {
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
		method = "followNearbyPlayer",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getNearestPlayer(Lnet/minecraft/world/entity/Entity;D)Lnet/minecraft/world/entity/player/Player;")
	)
	private Player shrinkbeyond$noticeWhoIsNear(Level level, Entity orb, double reach) {
		Player near = level.getNearestPlayer(
			orb.getX(), orb.getY(), orb.getZ(), reach,
			found -> !found.isSpectator() && found.distanceToSqr(orb) < Mth.square(reach * TinySize.scaleOf(found))
		);
		if (near != null) {
			return near;
		}
		for (Player player : level.players()) {
			if (GiantSize.isGiant(player) && !player.isSpectator() && player.getBoundingBox().distanceToSqr(orb.position()) < reach * reach) {
				return player;
			}
		}
		return null;
	}

	@ModifyConstant(method = "followNearbyPlayer", constant = @Constant(doubleValue = 64.0))
	private double shrinkbeyond$reachSquared(double reach) {
		return reach * Mth.square(this.shrinkbeyond$scale());
	}

	/** How far it is pulled from, and how hard. The first 8 is how far it looks, see above. */
	@ModifyConstant(method = "followNearbyPlayer", constant = {@Constant(doubleValue = 8.0, ordinal = 1), @Constant(doubleValue = 0.1)})
	private double shrinkbeyond$pull(double value) {
		return value * this.shrinkbeyond$scale();
	}

	@Redirect(method = "followNearbyPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ExperienceOrb;addDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
	private void shrinkbeyond$flyToGiants(ExperienceOrb orb, Vec3 pull) {
		if (!GiantSize.isGiant(this.followingPlayer)) {
			orb.addDeltaMovement(pull);
			return;
		}
		AABB body = this.followingPlayer.getBoundingBox();
		Vec3 at = orb.position();
		Vec3 way = new Vec3(Math.clamp(at.x, body.minX, body.maxX), Math.clamp(at.y, body.minY, body.maxY), Math.clamp(at.z, body.minZ, body.maxZ)).subtract(at);
		double distance = way.length();
		if (distance > 0.0 && distance < 8.0) {
			double close = 1.0 - distance / 8.0;
			orb.addDeltaMovement(way.normalize().scale(close * close * 0.1 * GiantSize.pace(this.followingPlayer)));
		}
	}

	@Inject(method = "getDefaultGravity", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$fallSlower(CallbackInfoReturnable<Double> info) {
		info.setReturnValue(info.getReturnValue() * Math.min(this.shrinkbeyond$scale(), this.shrinkbeyond$isTiny() ? TinySize.TINY_SCALE : 1.0));
	}
}
