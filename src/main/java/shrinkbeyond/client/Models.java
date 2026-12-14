package shrinkbeyond.client;

import com.mojang.blaze3d.platform.Transparency;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Looks up what blocks look like. */
final class Models {
	private Models() {
	}

	static BlockStateModel of(BlockState state) {
		return Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state);
	}

	/** What the model of a block is made of, when the block is not at any place. */
	static List<BlockStateModelPart> parts(BlockStateModel model, RandomSource random) {
		List<BlockStateModelPart> parts = new ArrayList<>();
		model.collectParts(random, parts);
		return parts;
	}

	static List<BlockStateModelPart> parts(BlockStateModel model, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
		List<BlockStateModelPart> parts = new ArrayList<>();
		model.collectParts(level, pos, state, random, parts);
		return parts;
	}

	/** All faces on one side of a block, or with no side those that are on none. */
	static List<BakedQuad> quads(List<BlockStateModelPart> parts, @Nullable Direction side) {
		if (parts.size() == 1) {
			return parts.getFirst().getQuads(side);
		}
		List<BakedQuad> quads = new ArrayList<>();
		parts.forEach(part -> quads.addAll(part.getQuads(side)));
		return quads;
	}

	static List<BakedQuad> all(List<BlockStateModelPart> parts) {
		List<BakedQuad> all = new ArrayList<>(quads(parts, null));
		for (Direction side : Direction.values()) {
			all.addAll(quads(parts, side));
		}
		return all;
	}

	static int flags(BlockStateModelPart part) {
		int flags = 0;
		for (BakedQuad quad : all(List.of(part))) {
			flags |= quad.materialInfo().flags();
		}
		return flags;
	}

	/** For a face made from nothing but a texture. */
	static BakedQuad.MaterialInfo material(Material.Baked texture) {
		Transparency transparency = texture.forceTranslucent() ? Transparency.TRANSLUCENT : texture.sprite().transparency();
		return BakedQuad.MaterialInfo.of(texture, transparency, -1, null, 0);
	}
}
