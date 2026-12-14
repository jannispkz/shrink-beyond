package shrinkbeyond.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.client.Drawn;
import shrinkbeyond.client.InnerLight;
import shrinkbeyond.client.LittleShadow;
import shrinkbeyond.client.RoomLight;
import shrinkbeyond.client.ShellLight;
import shrinkbeyond.giant.GiantLooks;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.interact.Hideouts;
import shrinkbeyond.interact.Shells;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinyOrbs;
import shrinkbeyond.size.TinySize;

@Mixin(EntityRenderer.class)
abstract class EntityRendererMixin<T extends Entity, S extends EntityRenderState> {
	private static final String NAMES = "extractNameTags(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;FDD)V";

	@Shadow
	protected abstract float getShadowStrength(S state);

	@Inject(method = "extractRenderState", at = @At("HEAD"))
	private void shrinkbeyond$rememberWho(T entity, S state, float partialTick, CallbackInfo info) {
		Drawn.remember(state, entity);
	}

	@Redirect(method = "shouldRender", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;shouldRender(DDD)Z"))
	private boolean shrinkbeyond$seeSmallThingsFromUpThere(Entity entity, double x, double y, double z) {
		Vec3 eye = GiantLooks.nearerEye(new Vec3(x, y, z), entity.position(), Minecraft.getInstance().getCameraEntity());
		return entity.shouldRender(eye.x, eye.y, eye.z);
	}

	@Inject(method = "getShadowRadius", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$tinyShadow(S state, CallbackInfoReturnable<Float> info) {
		if (Drawn.of(state) instanceof ItemEntity item && TinyItem.isTiny(item.getItem()) || TinyOrbs.is(Drawn.of(state))) {
			info.setReturnValue((float) (info.getReturnValue() * TinySize.TINY_SCALE));
		}
	}

	/** Where the game starts to look for whole blocks a shadow could fall on. */
	@Inject(method = "extractShadow", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;floor(D)I", ordinal = 0), cancellable = true)
	private void shrinkbeyond$fallOnLittleBlocks(S state, Minecraft minecraft, Level level, CallbackInfo info) {
		float strength = (float) ((1.0 - state.distanceToCameraSq / 256.0) * this.getShadowStrength(state));
		if (Drawn.of(state) instanceof Entity entity && LittleShadow.cast(state, entity, strength, level)) {
			info.cancel();
		}
	}

	/** The biggest giants look far bigger than the part of them that bumps into the world. */
	@Inject(method = "getBoundingBoxForCulling", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$wholeGiant(T entity, float partialTick, CallbackInfoReturnable<AABB> info) {
		if (GiantSize.isColossal(entity)) {
			double scale = GiantSize.scaleOf(entity);
			info.setReturnValue(new AABB(entity.position(), entity.position()).inflate(scale * 0.6, 0.0, scale * 0.6).expandTowards(0.0, scale * 2.0, 0.0));
		}
	}

	/** A name floating over the chest would give away who hides in it. */
	@Inject(method = NAMES, at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$keepTheSecret(T entity, S state, float partialTick, double names, double scores, CallbackInfo info) {
		if (Hideouts.isHidden(entity)) {
			info.cancel();
		}
	}

	/**
	 * The game stops showing a name, and the shadow under someone, a fixed way off. The name of a giant, the score under it
	 * and their shadow show from further.
	 */
	@Redirect(
		method = NAMES,
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;distanceToSqr(Lnet/minecraft/world/entity/Entity;)D")
	)
	private double shrinkbeyond$seeGiantsFromFar(EntityRenderDispatcher dispatcher, Entity entity) {
		return GiantLooks.asIfCloser(dispatcher.distanceToSqr(entity), entity);
	}

	/** Whatever is inside a hollow block, and a tiny player's hand, would be pitch black or lit like it is outside. */
	@Inject(method = "getPackedLightCoords", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$lightInside(T entity, float partialTick, CallbackInfoReturnable<Integer> info) {
		Vec3 probe = entity.getLightProbePosition(partialTick);
		BlockPos pos = BlockPos.containing(probe);
		BlockState state = entity.level().getBlockState(pos);
		if (Hideouts.isHidingPlace(state)) {
			PixelGrid pixels = Shells.pixels(entity.level(), pos, state);
			int pixel = PixelGrid.index((int) ((probe.x - pos.getX()) * 16), (int) ((probe.y - pos.getY()) * 16), (int) ((probe.z - pos.getZ()) * 16));
			if (!pixels.isFilled(pixel)) {
				info.setReturnValue(ShellLight.of(entity.level(), pos, pixels).at(pixel));
			}
		} else if (TinySize.fitsInTinyPlaces(entity) && TinyShapes.isRoom(state)) {
			info.setReturnValue(RoomLight.at(entity.level(), pos));
		}
	}

	@Inject(method = "getPackedLightCoords", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$lightByPixels(T entity, float partialTick, CallbackInfoReturnable<Integer> info) {
		if (TinySize.fitsInTinyPlaces(entity)) {
			info.setReturnValue(InnerLight.at(entity.level(), entity.getLightProbePosition(partialTick), info.getReturnValue()));
		}
	}
}
