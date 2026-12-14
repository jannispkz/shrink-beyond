package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.QuadInstance;
import java.util.function.IntUnaryOperator;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockModelLighter;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Where the game is drawing a block right now.
 *
 * @param smooth whether smooth lighting is on
 * @param tints the colour for each tint index
 */
public record Canvas(
	BlockQuadOutput output, float x, float y, float z, BlockAndTintGetter level, BlockState state, BlockPos pos, BlockModelLighter lighter,
	boolean smooth, IntUnaryOperator tints
) {
	void draw(BakedQuad quad, QuadInstance corners) {
		this.output.put(this.x, this.y, this.z, quad, corners);
	}
}
