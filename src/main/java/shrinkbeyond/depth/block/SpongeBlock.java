package shrinkbeyond.depth.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Soft enough to bounce on a little. */
public class SpongeBlock extends Block {
	public SpongeBlock(Properties properties) {
		super(properties);
	}

	@Override
	public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, double distance) {
		entity.causeFallDamage(distance, 0.0F, level.damageSources().fall());
	}
}
