package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SpawnerBlock;
import net.minecraft.world.level.block.TrialSpawnerBlock;
import net.minecraft.world.level.block.VaultBlock;
import net.minecraft.world.level.block.WaterloggedTransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.CloseUp;
import shrinkbeyond.client.InnerLight;
import shrinkbeyond.client.PixelModel;
import shrinkbeyond.client.RoomLight;
import shrinkbeyond.client.RoomModel;
import shrinkbeyond.client.ShellLight;
import shrinkbeyond.client.SmoothLight;
import shrinkbeyond.interact.Hideouts;
import shrinkbeyond.interact.Shells;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.Pixels;

/**
 * Smooth lighting expects faces on the outside of a block. Faces deeper inside would turn almost black, so those are
 * drawn without it. Their shadows come from the pixel model instead.
 */
@Mixin(ModelBlockRenderer.class)
abstract class ModelBlockRendererMixin {
	@Shadow
	@Final
	private BlockColors blockColors;

	@Shadow
	public abstract void tesselateBlock(
		BlockAndTintGetter level, BakedModel model, BlockState state, BlockPos pos, PoseStack pose, VertexConsumer vertices,
		boolean checkSides, RandomSource random, long seed, int overlay, ModelData data, RenderType type
	);

	@Inject(
		method = "tesselateBlock(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/client/resources/model/BakedModel;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;ZLnet/minecraft/util/RandomSource;JILnet/minecraftforge/client/model/data/ModelData;Lnet/minecraft/client/renderer/RenderType;)V",
		at = @At("HEAD"),
		cancellable = true
	)
	private void shrinkbeyond$splitPixels(
		BlockAndTintGetter level, BakedModel model, BlockState state, BlockPos pos, PoseStack pose, VertexConsumer vertices,
		boolean checkSides, RandomSource random, long seed, int overlay, ModelData data, RenderType type, CallbackInfo info
	) {
		if (model instanceof PixelModel pixels) {
			// The cracks of a block being broken come without data.
			data = pixels.getModelData(level, pos, state, data);
			// Lamps in a block shine on what is inside. Its own sides are lit by what is around it, like those of any block.
			BlockState dark = state.getBlock() instanceof PixelBlock ? state.setValue(PixelBlock.LIGHT, 0) : state;
			SmoothLight light = this.shrinkbeyond$lightAround(level, dark, pos, pose, vertices, random, seed, overlay, data, type, PixelModel.isFoliage(data));
			if (light == null) {
				// The game only knows whether a whole side is hidden. The model already left out every pixel that is.
				this.tesselateBlock(level, pixels.outside(), dark, pos, pose, vertices, false, random, seed, overlay, data, type);
			} else {
				light.draw(PixelModel.lit(data, type), tint -> this.blockColors.getColor(state, level, pos, tint));
				vertices = PixelModel.isRoom(data) ? vertices : light.inHoles(level, PixelModel.openSides(data));
			}
			vertices = InnerLight.inside(PixelModel.lightOf(data), vertices);
			this.tesselateBlock(level, pixels.inside(), state, pos, pose, vertices, checkSides, random, seed, overlay, data, type);
			info.cancel();
		} else if (model instanceof CloseUp.Model close && close.isDetailed(data)) {
			SmoothLight light = this.shrinkbeyond$lightAround(
				level, state, pos, pose, vertices, random, seed, overlay, data, type, state.isCollisionShapeFullBlock(level, pos)
			);
			if (light != null) {
				random.setSeed(seed);
				light.draw(close.getQuads(state, null, random, data, type), tint -> this.blockColors.getColor(state, level, pos, tint));
				info.cancel();
			}
		} else if (model instanceof RoomModel room) {
			data = room.getModelData(level, pos, state, data);
			this.tesselateBlock(level, room.outer(), state, pos, pose, vertices, checkSides, random, seed, overlay, data, type);
			this.tesselateBlock(level, room.inner(), state, pos, pose, vertices, false, random, seed, overlay, data, type);
			info.cancel();
		}
	}

	@Unique
	@Nullable
	private SmoothLight shrinkbeyond$lightAround(
		BlockAndTintGetter level, BlockState state, BlockPos pos, PoseStack pose, VertexConsumer vertices, RandomSource random, long seed,
		int overlay, ModelData data, RenderType type, boolean full
	) {
		return SmoothLight.around(
			(model, into) -> this.tesselateBlock(level, model, state, pos, pose, into, false, random, seed, overlay, data, type),
			pose.last(), vertices, overlay, full
		);
	}

	/**
	 * The walls inside a barrel only have their own light. And the game has none for a face against a solid block, but
	 * through the holes in a barrel it can be seen. OptiFine draws in its own way, without any of this.
	 */
	@Redirect(
		method = "putQuadData",
		at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/VertexConsumer;putBulkData(Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lnet/minecraft/client/renderer/block/model/BakedQuad;[FFFFF[IIZ)V"),
		require = 0
	)
	private void shrinkbeyond$lightAroundHoles(
		VertexConsumer vertices, PoseStack.Pose pose, BakedQuad quad, float[] shade, float red, float green, float blue, float alpha,
		int[] lights, int overlay, boolean ownColor, BlockAndTintGetter level, BlockState state, BlockPos pos
	) {
		Direction side = quad.getDirection();
		BlockPos next = pos.relative(side);
		BlockState other = level.getBlockState(next);
		if (quad instanceof PixelModel.LitInside) {
			lights = new int[4];
		} else if (Hideouts.isHidingPlace(other) && Shells.isChanged(level, next, other) && shrinkbeyond$isOnSide(quad, side)) {
			int through = ShellLight.of(level, next, Shells.pixels(level, next, other)).through(side.getOpposite());
			if (through >= 0) {
				lights = new int[] {through, through, through, through};
			}
		} else if ((TinyShapes.opensOn(Pixels.before(level, next, other), side.getOpposite()) || Shells.isHive(other) && Shells.isChanged(level, next, other))
			&& shrinkbeyond$isOnSide(quad, side)) {
			// What is seen through a hollow block is as dim as the room in it, and not black.
			int room = RoomLight.at(level, next);
			lights = new int[] {room, room, room, room};
			float dim = level.getShade(side, quad.isShade()) * PixelModel.HOLLOW_SHADE;
			shade = new float[] {dim, dim, dim, dim};
		}
		vertices.putBulkData(pose, quad, shade, red, green, blue, alpha, lights, overlay, ownColor);
	}

	/**
	 * The game lights every face of a full block from the block next to it. Cages are drawn out of little cubes, whose
	 * faces deeper inside are lit from the cage itself, or they would be black wherever the block next to them is solid.
	 */
	@Redirect(
		method = "calculateShape",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;isCollisionShapeFullBlock(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z")
	)
	private boolean shrinkbeyond$lightCagesFromInside(BlockState state, BlockGetter level, BlockPos pos) {
		Block block = state.getBlock();
		boolean cage = block instanceof SpawnerBlock || block instanceof TrialSpawnerBlock || block instanceof VaultBlock
			|| block instanceof WaterloggedTransparentBlock;
		return !cage && state.isCollisionShapeFullBlock(level, pos);
	}

	@Unique
	private static boolean shrinkbeyond$isOnSide(BakedQuad quad, Direction side) {
		float at = Float.intBitsToFloat(quad.getVertices()[side.getAxis().ordinal()]);
		return Math.abs(at - (side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1.0F : 0.0F)) < 0.001F;
	}
}
