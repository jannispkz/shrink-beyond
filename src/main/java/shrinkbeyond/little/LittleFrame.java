package shrinkbeyond.little;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.play.TinyItem;

/**
 * An item frame on a single pixel. What is in it is kept at normal size, so that the game draws it, and comes back as
 * the tiny thing it was.
 */
public final class LittleFrame extends ItemFrame {
	/** Which pixel of its block it hangs in. Not where in the world that is, which a block position cannot hold in pixels. */
	private static final EntityDataAccessor<Integer> PIXEL = SynchedEntityData.defineId(LittleFrame.class, EntityDataSerializers.INT);
	private static final String SAVED = "Pixel";
	private static final EntityDataAccessor<Boolean> GLOWING = SynchedEntityData.defineId(LittleFrame.class, EntityDataSerializers.BOOLEAN);
	/** Not "Glowing", which the game reads as an outline that is seen through walls. */
	private static final String GLOWS = "GlowFrame";

	private boolean drawing;

	public LittleFrame(EntityType<? extends ItemFrame> type, Level level) {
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
		builder.define(GLOWING, false);
	}

	/** Whether it is a little glow item frame. */
	public boolean isGlowing() {
		return this.entityData.get(GLOWING);
	}

	void setGlowing(boolean glowing) {
		this.entityData.set(GLOWING, glowing);
	}

	/** The game tells by its type how to draw a frame, so a glowing one is said to be the big kind while it is drawn. */
	public void drawing(boolean drawing) {
		this.drawing = drawing;
	}

	@Override
	public EntityType<?> getType() {
		return this.drawing && this.isGlowing() ? EntityType.GLOW_ITEM_FRAME : super.getType();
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
	public InteractionResult interact(Player player, InteractionHand hand) {
		ItemStack held = player.getItemInHand(hand);
		if (!this.getItem().isEmpty()) {
			return super.interact(player, hand);
		}
		// Only tiny things fit.
		if (!TinyItem.isTiny(held) || this.isRemoved()) {
			return InteractionResult.PASS;
		}
		if (!this.level().isClientSide) {
			this.setItem(TinyItem.grow(held));
			this.gameEvent(GameEvent.BLOCK_CHANGE, player);
			held.consume(1, player);
		}
		return InteractionResult.sidedSuccess(this.level().isClientSide);
	}

	/** Both the frame and what was in it come back tiny. */
	@Override
	public ItemEntity spawnAtLocation(ItemStack stack, float up) {
		return Hangings.inFront(this, super.spawnAtLocation(TinyItem.shrink(stack.copy()), up));
	}

	@Override
	public ItemStack getPickResult() {
		return TinyItem.shrink(this.getItem().isEmpty() ? this.getFrameItemStack() : this.getItem().copy());
	}

	@Override
	protected ItemStack getFrameItemStack() {
		return new ItemStack(this.isGlowing() ? Items.GLOW_ITEM_FRAME : Items.ITEM_FRAME);
	}

	@Override
	public SoundEvent getRemoveItemSound() {
		return this.isGlowing() ? SoundEvents.GLOW_ITEM_FRAME_REMOVE_ITEM : super.getRemoveItemSound();
	}

	@Override
	public SoundEvent getBreakSound() {
		return this.isGlowing() ? SoundEvents.GLOW_ITEM_FRAME_BREAK : super.getBreakSound();
	}

	@Override
	public SoundEvent getPlaceSound() {
		return this.isGlowing() ? SoundEvents.GLOW_ITEM_FRAME_PLACE : super.getPlaceSound();
	}

	@Override
	public SoundEvent getAddItemSound() {
		return this.isGlowing() ? SoundEvents.GLOW_ITEM_FRAME_ADD_ITEM : super.getAddItemSound();
	}

	@Override
	public SoundEvent getRotateItemSound() {
		return this.isGlowing() ? SoundEvents.GLOW_ITEM_FRAME_ROTATE_ITEM : super.getRotateItemSound();
	}

	@Override
	public void playPlacementSound() {
		Hangings.sound(this, this.getPlaceSound());
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putInt(SAVED, this.entityData.get(PIXEL));
		tag.putBoolean(GLOWS, this.isGlowing());
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		this.entityData.set(PIXEL, tag.getInt(SAVED) & PixelGrid.VOLUME - 1);
		this.setGlowing(tag.getBoolean(GLOWS));
	}
}
