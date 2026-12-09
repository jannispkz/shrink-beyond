package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(FaceBakery.class)
abstract class FaceBakeryMixin {
	/**
	 * The game pulls every texture in a bit at the edges of a face. From close up that is enough to see that the pixels
	 * of a texture do not line up with the real pixels of the block. Small faces stay as they are.
	 */
	@Redirect(method = "bakeQuad", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;uvShrinkRatio()F"))
	private float shrinkbeyond$lineUpPixels(TextureAtlasSprite sprite, Vector3f from, Vector3f to, BlockElementFace face) {
		float[] uvs = face.uv().uvs;
		boolean wide = Math.abs(uvs[2] - uvs[0]) >= 8.0F && Math.abs(uvs[3] - uvs[1]) >= 8.0F;
		return wide ? sprite.uvShrinkRatio() / 8.0F : sprite.uvShrinkRatio();
	}
}
