package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import shrinkbeyond.giant.SkyBodies;

/** Draws the sun and the moon with no size at all while someone has them. A moon without a sun to light it is dark too. */
@Mixin(LevelRenderer.class)
abstract class SunAndMoonMixin {
	@ModifyConstant(method = "renderSky", constant = @Constant(floatValue = 30.0F))
	private float shrinkbeyond$noSun(float size) {
		return SkyBodies.isGone(true) ? 0.0F : size;
	}

	@ModifyConstant(method = "renderSky", constant = @Constant(floatValue = 20.0F))
	private float shrinkbeyond$noMoon(float size) {
		return SkyBodies.isGone(false) || SkyBodies.isGone(true) ? 0.0F : size;
	}
}
