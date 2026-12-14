package shrinkbeyond.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import org.jetbrains.annotations.Nullable;

/**
 * Some of the faces of a block: those on each side, which are left out when something covers them, and then the rest.
 *
 * @param inside whether these are walls inside the block, which have their own light and shadows
 */
public record QuadPart(List<List<BakedQuad>> quads, Material.Baked particleMaterial, boolean useAmbientOcclusion, boolean inside) implements BlockStateModelPart {
	private static final int SIDES = Direction.values().length;

	/** Faces that are never left out. */
	static QuadPart inside(List<BakedQuad> walls, Material.Baked particle) {
		return new QuadPart(List.of(List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), walls), particle, false, true);
	}

	/** The same part with something done to all of its faces. */
	static QuadPart of(BlockStateModelPart part, UnaryOperator<List<BakedQuad>> change) {
		List<List<BakedQuad>> quads = new ArrayList<>(SIDES + 1);
		for (int i = 0; i <= SIDES; i++) {
			quads.add(change.apply(part.getQuads(i == SIDES ? null : Direction.from3DDataValue(i))));
		}
		return new QuadPart(quads, part.particleMaterial(), part.useAmbientOcclusion(), part instanceof QuadPart own && own.inside);
	}

	@Override
	public List<BakedQuad> getQuads(@Nullable Direction side) {
		return this.quads.get(side == null ? SIDES : side.get3DDataValue());
	}

	@Override
	public int materialFlags() {
		return Models.flags(this);
	}
}
