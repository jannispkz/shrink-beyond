package shrinkbeyond.car;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;

public class ToyCarItem extends Item {
	public ToyCarItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		if (!(context.getLevel() instanceof ServerLevel level)) {
			return InteractionResult.SUCCESS;
		}
		ToyCar car = ToyCars.TYPE.get().create(level);
		if (car == null) {
			return InteractionResult.FAIL;
		}
		Vec3 spot = context.getClickedFace() == Direction.UP ? context.getClickLocation() : BlockPos.containing(context.getClickLocation().relative(context.getClickedFace(), 0.2)).getBottomCenter();
		car.moveTo(spot.x, spot.y, spot.z, context.getRotation(), 0.0F);
		car.setYHeadRot(context.getRotation());
		car.yBodyRot = context.getRotation();
		if (!level.noCollision(car)) {
			return InteractionResult.FAIL;
		}
		car.setContents(context.getItemInHand());
		level.addFreshEntity(car);
		car.playSound(SoundEvents.COPPER_PLACE, 0.6F, 1.5F);
		context.getItemInHand().shrink(1);
		return InteractionResult.CONSUME;
	}
}
