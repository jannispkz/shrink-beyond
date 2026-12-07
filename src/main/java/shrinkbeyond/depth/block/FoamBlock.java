package shrinkbeyond.depth.block;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

/** Throws back whoever lands on it. */
public class FoamBlock extends Block {
	public FoamBlock(Properties properties) {
		super(properties);
	}

	@Override
	public void updateEntityAfterFallOn(BlockGetter level, Entity entity) {
		Vec3 speed = entity.getDeltaMovement();
		if (entity.isSuppressingBounce() || speed.y > -0.1) {
			super.updateEntityAfterFallOn(level, entity);
		} else {
			entity.setDeltaMovement(speed.x, -speed.y * 0.9, speed.z);
		}
	}
}
