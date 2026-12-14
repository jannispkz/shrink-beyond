package shrinkbeyond.client;

import java.util.List;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/** The model of a block that we change something about. On its own it is the same as before. */
abstract class ChangedModel implements BlockStateModel {
	protected final BlockStateModel original;

	protected ChangedModel(BlockStateModel original) {
		this.original = original;
	}

	@Override
	public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> parts) {
		this.original.collectParts(level, pos, state, random, parts);
	}

	@Override
	public void collectParts(RandomSource random, List<BlockStateModelPart> parts) {
		this.original.collectParts(random, parts);
	}

	@Override
	public Material.Baked particleMaterial() {
		return this.original.particleMaterial();
	}

	@Override
	public Material.Baked particleMaterial(BlockAndTintGetter level, BlockPos pos, BlockState state) {
		return this.original.particleMaterial(level, pos, state);
	}

	@Override
	public int materialFlags() {
		return this.original.materialFlags();
	}
}
