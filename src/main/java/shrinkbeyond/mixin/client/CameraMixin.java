package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.client.NearPlane;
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
	private Level level;

	@Shadow
	private Vec3 position;

	@Shadow
	private boolean detached;

	@Shadow
	private float fov;

	@Shadow
	private float depthFar;

	@Shadow
	@Final
	private Projection projection;

	@Shadow
	protected abstract void setPosition(Vec3 position);

	@Shadow
	private void setupPerspective(float near, float far, float fov, float width, float height) {
		throw new AssertionError();
	}

	@Inject(method = "alignWithEntity", at = @At("HEAD"))
	private void shrinkbeyond$skipGrowing(float partialTick, CallbackInfo info) {
		if (TravelView.isActive()) {
			this.eyeHeight = this.eyeHeightOld = this.entity.getEyeHeight();
		}
	}

	@Inject(method = "alignWithEntity", at = @At("RETURN"))
	private void shrinkbeyond$sink(float partialTick, CallbackInfo info) {
		double height = TravelView.cameraHeight();
		if (height != 0.0) {
			this.setPosition(this.position.add(0.0, height, 0.0));
		}
	}

	/** On the shoulder of a giant the arm next to it would fill the whole picture, so the view is from a little above. */
	@Inject(method = "alignWithEntity", at = @At("RETURN"))
	private void shrinkbeyond$lookOverTheShoulder(float partialTick, CallbackInfo info) {
		if (!this.detached && !TravelView.isActive() && this.entity instanceof Player rider && Carrying.carrierOf(rider) instanceof Player carrier && GiantSize.isHuge(carrier)) {
			Vec3 from = this.position;
			Vec3 to = from.add(Carrying.overTheShoulder(carrier, rider, partialTick));
			HitResult hit = this.level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, rider));
			this.setPosition(hit.getType() == HitResult.Type.MISS ? to : from.lerp(hit.getLocation(), 0.8));
		}
	}

	/** Normally anything closer than 5 cm is not drawn. How much closer it has to be depends on where the camera is. */
	@Inject(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;alignWithEntity(F)V", shift = At.Shift.AFTER))
	private void shrinkbeyond$seeUpClose(DeltaTracker time, CallbackInfo info) {
		Window window = Minecraft.getInstance().getWindow();
		this.setupPerspective(NearPlane.find(this.position, 0.05F, this.fov), this.depthFar, this.fov, window.getWidth(), window.getHeight());
	}

	@ModifyConstant(method = "createCullFrustum", constant = @Constant(floatValue = 0.05F))
	private float shrinkbeyond$keepWhatIsClose(float nearest) {
		return this.projection.zNear();
	}

	/**
	 * The game keeps the camera four body sizes behind, which puts a giant's far off in the distance. It also makes room
	 * for the animal someone rides, and nobody would find a tiny rider from there.
	 */
	@ModifyArg(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"))
	private float shrinkbeyond$stayCloser(float distance) {
		double scale = GiantSize.scaleOf(this.entity);
		if (scale > 1.0) {
			return (float) (4.0 + 2.2 * (scale - 1.0));
		}
		return TinySize.isTiny(this.entity) && this.entity instanceof LivingEntity tiny
			? tiny.getScale() * (float) tiny.getAttributeValue(Attributes.CAMERA_DISTANCE) : distance;
	}

	/** Looking out from inside a drop of water looks like being under water, and the same goes for lava and powder snow. */
	@Inject(method = "calculateFogType", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$seeUnderDrops(CallbackInfoReturnable<FogType> info) {
		if (TinyWater.covers(this.level, this.position)) {
			info.setReturnValue(FogType.WATER);
		} else if (TinyWater.covers(this.level, this.position, Blocks.LAVA)) {
			info.setReturnValue(FogType.LAVA);
		} else if (TinyWater.covers(this.level, this.position, Blocks.POWDER_SNOW)) {
			info.setReturnValue(FogType.POWDER_SNOW);
		}
	}

	/** Big lava and powder snow count as around the camera from 5 cm away, which is a whole step for someone tiny. */
	@ModifyArg(
		method = "calculateFogType",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;add(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;")
	)
	private Vec3 shrinkbeyond$lookLessFarAhead(Vec3 ahead) {
		return ahead.scale(Math.min(1.0, TinySize.scaleOf(this.entity) * 0.05 / this.projection.zNear()));
	}

	/** How much room the camera behind a player needs. */
	@Redirect(method = "getMaxZoom", at = @At(value = "INVOKE", target = "Ljava/lang/Math;max(FF)F", ordinal = 1))
	private float shrinkbeyond$shrinkCamera(float size, float picture) {
		return (float) (Math.max(size, picture) * TinySize.scaleOf(this.entity));
	}

	/** From as far up as the biggest giants are, the game's guess at what is hidden behind other land leaves holes in what is not. */
	@Inject(method = "extractRenderState", at = @At("RETURN"))
	private void shrinkbeyond$hideNothing(CameraRenderState state, DeltaTracker time, CallbackInfo info) {
		if (this.entity != null && GiantSize.isColossal(this.entity)) {
			state.smartCull = false;
		}
	}
}
