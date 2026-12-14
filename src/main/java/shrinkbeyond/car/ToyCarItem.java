package shrinkbeyond.car;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;
import shrinkbeyond.Sounds;
import shrinkbeyond.size.TinyVoices;

public class ToyCarItem extends Item {
	public ToyCarItem(Properties properties) {
		super(properties);
	}

	/** It holds things itself, so like a shulker box it does not go into one, nor into another car. */
	@Override
	public boolean canFitInsideContainerItems() {
		return false;
	}

	/** Nor is what is in it lost when it burns or blows up. */
	@Override
	public void onDestroyed(ItemEntity entity) {
		ItemContainerContents inside = entity.getItem().set(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
		if (inside != null) {
			ItemUtils.onContainerDestroyed(entity, inside.nonEmptyItemCopyStream());
		}
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		if (!(context.getLevel() instanceof ServerLevel level)) {
			return InteractionResult.SUCCESS;
		}
		ToyCar car = ToyCars.TYPE.get().create(level, EntitySpawnReason.SPAWN_ITEM_USE);
		if (car == null) {
			return InteractionResult.FAIL;
		}
		Vec3 spot = context.getClickedFace() == Direction.UP ? context.getClickLocation()
			: Vec3.atBottomCenterOf(BlockPos.containing(context.getClickLocation().relative(context.getClickedFace(), 0.2)));
		car.snapTo(spot.x, spot.y, spot.z, context.getRotation(), 0.0F);
		car.setYHeadRot(context.getRotation());
		car.yBodyRot = context.getRotation();
		if (!level.noCollision(car)) {
			return InteractionResult.FAIL;
		}
		car.setContents(context.getItemInHand());
		level.addFreshEntity(car);
		TinyVoices.little(level, null, car.position(), Sounds.of(SoundEvents.COPPER.placeSound()), SoundSource.NEUTRAL, 1.0F, 0.8F);
		context.getItemInHand().shrink(1);
		return InteractionResult.CONSUME;
	}
}
