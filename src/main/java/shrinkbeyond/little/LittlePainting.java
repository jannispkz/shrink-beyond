package shrinkbeyond.little;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.Painting;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.play.TinyItem;

/** A painting whose blocks are pixels. */
public final class LittlePainting extends Painting {
	/** Which pixel of its block it hangs in. Not where in the world that is, which a block position cannot hold in pixels. */
	private static final EntityDataAccessor<Integer> PIXEL = SynchedEntityData.defineId(LittlePainting.class, EntityDataSerializers.INT);
	private static final String SAVED = "Pixel";

	public LittlePainting(EntityType<? extends Painting> type, Level level) {
		super(type, level);
	}

	void hangAt(BlockPos pixel, Direction face) {
		this.pos = PixelLevel.blockOf(pixel);
		this.entityData.set(PIXEL, PixelGrid.index(pixel.getX() & 15, pixel.getY() & 15, pixel.getZ() & 15));
		this.setDirection(face);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(PIXEL, PixelGrid.index(8, 8, 8));
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> data) {
		super.onSyncedDataUpdated(data);
		if (PIXEL.equals(data) && this.pos != null) {
			this.recalculateBoundingBox();
		}
	}

	@Override
	protected AABB calculateBoundingBox(BlockPos block, Direction face) {
		int pixel = this.entityData.get(PIXEL);
		AABB big = super.calculateBoundingBox(BlockPos.ZERO, face);
		Vec3 inBlock = new Vec3(pixel & 15, pixel >> 8, pixel >> 4 & 15).add(big.getCenter()).scale(1.0 / PixelGrid.SIZE);
		Vec3 middle = Vec3.atLowerCornerOf(block).add(inBlock);
		return AABB.ofSize(middle, big.getXsize() / PixelGrid.SIZE, big.getYsize() / PixelGrid.SIZE, big.getZsize() / PixelGrid.SIZE);
	}

	@Override
	public boolean survives() {
		return Hangings.holds(this);
	}

	@Override
	public void playPlacementSound() {
		Hangings.sound(this, SoundEvents.PAINTING_PLACE);
	}

	@Override
	public ItemEntity spawnAtLocation(ItemStack stack, float up) {
		return Hangings.inFront(this, super.spawnAtLocation(TinyItem.shrink(stack.copy()), up));
	}

	@Override
	public ItemStack getPickResult() {
		return TinyItem.shrink(new ItemStack(Items.PAINTING));
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putInt(SAVED, this.entityData.get(PIXEL));
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		this.entityData.set(PIXEL, tag.getInt(SAVED) & PixelGrid.VOLUME - 1);
	}
}
