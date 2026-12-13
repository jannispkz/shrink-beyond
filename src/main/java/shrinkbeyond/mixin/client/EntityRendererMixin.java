package shrinkbeyond.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.client.InnerLight;
import shrinkbeyond.client.RoomLight;
import shrinkbeyond.client.ShellLight;
import shrinkbeyond.giant.GiantLooks;
import shrinkbeyond.interact.Hideouts;
import shrinkbeyond.interact.Shells;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinyOrbs;
import shrinkbeyond.size.TinySize;

@Mixin(EntityRenderer.class)
abstract class EntityRendererMixin<T extends Entity> {
	@Redirect(method = "shouldRender", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;shouldRender(DDD)Z"))
	private boolean shrinkbeyond$seeSmallThingsFromUpThere(Entity entity, double x, double y, double z) {
		Vec3 eye = GiantLooks.nearerEye(new Vec3(x, y, z), entity.position(), Minecraft.getInstance().getCameraEntity());
		return entity.shouldRender(eye.x, eye.y, eye.z);
	}

	@Inject(method = "getShadowRadius", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$tinyShadow(T entity, CallbackInfoReturnable<Float> info) {
		if (entity instanceof ItemEntity item && TinyItem.isTiny(item.getItem()) || TinyOrbs.is(entity)) {
			info.setReturnValue((float) (info.getReturnValue() * TinySize.TINY_SCALE));
		}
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
