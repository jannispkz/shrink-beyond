package shrinkbeyond.client;

import com.mojang.math.Axis;
import com.mojang.math.Transformation;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.blockentity.state.SignRenderState;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/** Puts the writing of standing and wall signs on the front of the pixels they are drawn from, see {@link SignModel}. */
public final class PixelSign {
	/** The size of the letters. */
	private static final float SCALE = 1.0F / 96.0F;
	private static final Map<BlockState, SignRenderState.SignTransformations> WRITING = new ConcurrentHashMap<>();

	private PixelSign() {
	}

	/** Where the writing on both sides goes, or null for a sign that is not drawn from pixels. */
	@Nullable
	public static SignRenderState.SignTransformations writing(SignBlockEntity sign) {
		BlockState state = sign.getBlockState();
		// One that only stands in for a little sign keeps the look of the game.
		boolean drawn = sign.getLevel() != null && sign.getLevel().getBlockState(sign.getBlockPos()) == state
			&& (state.getBlock() instanceof StandingSignBlock || state.getBlock() instanceof WallSignBlock);
		return drawn ? WRITING.computeIfAbsent(state, key -> new SignRenderState.SignTransformations(writing(key, true), writing(key, false))) : null;
	}

	private static Transformation writing(BlockState state, boolean front) {
		boolean standing = state.getBlock() instanceof StandingSignBlock;
		float angle = standing ? state.getValue(StandingSignBlock.ROTATION) * 22.5F : state.getValue(WallSignBlock.FACING).toYRot();
		Matrix4f pose = new Matrix4f().translate(0.5F, 0.5F, 0.5F).rotate(Axis.YP.rotationDegrees(-angle));
		if (!standing) {
			pose.translate(0.0F, -0.3125F, -0.4375F);
		}
		if (!front) {
			pose.rotate(Axis.YP.rotationDegrees(180.0F));
		}
		// Turned between straight directions, the pixels step out further.
		boolean straight = !standing || state.getValue(StandingSignBlock.ROTATION) % 4 == 0;
		pose.translate(0.0F, (standing ? 4.0F : 5.0F) / 16.0F, (straight ? 1.02F : 1.48F) / 16.0F);
		return new Transformation(pose.scale(SCALE, -SCALE, SCALE));
	}
}
