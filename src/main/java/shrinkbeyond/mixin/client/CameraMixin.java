package shrinkbeyond.mixin.client;

import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.client.TravelView;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.interact.Carrying;
import shrinkbeyond.pixel.TinyWater;
import shrinkbeyond.size.TinySize;

@Mixin(Camera.class)
abstract class CameraMixin {
	@Shadow
	private Entity entity;

	@Shadow
	private float eyeHeight;

	@Shadow
	private float eyeHeightOld;

	@Shadow
	private boolean initialized;

	@Shadow
	private BlockGetter level;

	@Shadow
	private Vec3 position;

	@Shadow
	public abstract Vec3 getPosition();

	@Shadow
	protected abstract void setPosition(Vec3 position);

	@Inject(method = "setup", at = @At("HEAD"))
	private void shrinkbeyond$skipGrowing(BlockGetter level, Entity entity, boolean detached, boolean mirrored, float partialTick, CallbackInfo info) {
		if (TravelView.isActive()) {
			this.eyeHeight = this.eyeHeightOld = entity.getEyeHeight();
		}
	}

	@Inject(method = "setup", at = @At("RETURN"))
	private void shrinkbeyond$sink(BlockGetter level, Entity entity, boolean detached, boolean mirrored, float partialTick, CallbackInfo info) {
		double height = TravelView.cameraHeight();
		if (height != 0.0) {
			this.setPosition(this.getPosition().add(0.0, height, 0.0));
		}
	}

	/** On the shoulder of a giant the arm next to it would fill the whole picture, so the view is from a little above. */
	@Inject(method = "setup", at = @At("RETURN"))
	private void shrinkbeyond$lookOverTheShoulder(BlockGetter level, Entity entity, boolean detached, boolean mirrored, float partialTick, CallbackInfo info) {
		if (!detached && !TravelView.isActive() && entity instanceof Player rider && Carrying.carrierOf(rider) instanceof Player carrier && GiantSize.isHuge(carrier)) {
			Vec3 from = this.getPosition();
			Vec3 to = from.add(Carrying.overTheShoulder(carrier, rider, partialTick));
			HitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, entity));
			this.setPosition(hit.getType() == HitResult.Type.MISS ? to : from.lerp(hit.getLocation(), 0.8));
		}
	}

	/** The game keeps the camera four body sizes behind, which puts a giant's far off in the distance. */
	@ModifyArg(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"))
	private float shrinkbeyond$stayCloser(float distance) {
		double scale = GiantSize.scaleOf(this.entity);
		return scale > 1.0 ? (float) (4.0 + 2.2 * (scale - 1.0)) : distance;
	}

	/** Looking out from inside a drop of water looks like being under water, and the same goes for lava and powder snow. */
	@Inject(method = "getFluidInCamera", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$seeUnderDrops(CallbackInfoReturnable<FogType> info) {
		if (this.initialized && TinyWater.covers(this.level, this.position)) {
			info.setReturnValue(FogType.WATER);
		} else if (this.initialized && TinyWater.covers(this.level, this.position, Blocks.LAVA)) {
			info.setReturnValue(FogType.LAVA);
		} else if (this.initialized && TinyWater.covers(this.level, this.position, Blocks.POWDER_SNOW)) {
			info.setReturnValue(FogType.POWDER_SNOW);
		}
	}

	/** Big lava and powder snow count as around the camera from 5 cm away, which is a whole step for someone tiny. */
	@ModifyArg(
		method = "getFluidInCamera",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;add(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;")
	)
	private Vec3 shrinkbeyond$lookLessFarAhead(Vec3 ahead) {
		return ahead.scale(Math.min(1.0, TinySize.scaleOf(this.entity)));
	}

	/** How much room the camera behind a player needs. */
	@ModifyConstant(method = "getMaxZoom", constant = @Constant(floatValue = 0.1F))
	private float shrinkbeyond$shrinkCamera(float size) {
		return (float) (size * TinySize.scaleOf(this.entity));
	}
}
