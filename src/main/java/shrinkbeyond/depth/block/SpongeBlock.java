package shrinkbeyond.depth.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Soft enough to bounce on a little. */
public class SpongeBlock extends Block {
	private static final double BOUNCE = 0.5;
	private static final double SLOWEST_BOUNCE = 0.25;

	public SpongeBlock(Properties properties) {
		super(properties);
	}

	@Override
	public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, float distance) {
		entity.causeFallDamage(distance, 0.0F, level.damageSources().fall());
	}

	@Override
	public void updateEntityAfterFallOn(BlockGetter level, Entity entity) {
		Vec3 movement = entity.getDeltaMovement();
		if (entity.isSuppressingBounce() || movement.y > -SLOWEST_BOUNCE || !(entity instanceof LivingEntity)) {
			super.updateEntityAfterFallOn(level, entity);
		} else {
			entity.setDeltaMovement(movement.x, -movement.y * BOUNCE, movement.z);
		}
	}
}
