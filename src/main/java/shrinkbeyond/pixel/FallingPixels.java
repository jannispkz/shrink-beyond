package shrinkbeyond.pixel;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import shrinkbeyond.Saving;
import shrinkbeyond.play.PixelActions;

/** A dug block of sand, gravel or the like on its way down, holes and all. It moves and lands like the game's own. */
public class FallingPixels extends Entity {
	private static final EntityDataAccessor<CompoundTag> PIXELS = SynchedEntityData.defineId(FallingPixels.class, Saving.SYNCED);

	/** Everything the block was holding, to put back where it lands. Only the server has this. */
	private CompoundTag block = new CompoundTag();
	private PixelGrid grid = PixelGrid.EMPTY;
	private int time;
	/** Where whoever looks first saw it, so it keeps the look it had there. */
	private BlockPos from = BlockPos.ZERO;

	public FallingPixels(EntityType<? extends FallingPixels> type, Level level) {
		super(type, level);
		this.blocksBuilding = true;
	}

	static void fall(ServerLevel level, BlockPos pos, PixelBlockEntity pixels) {
		FallingPixels falling = new FallingPixels(Pixels.FALLING.get(), level);
		falling.grid = pixels.grid();
		falling.block = pixels.takeAll(level.registryAccess());
		falling.entityData.set(PIXELS, falling.grid.save());
		falling.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
		falling.xo = falling.getX();
		falling.yo = falling.getY();
		falling.zo = falling.getZ();
		level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		level.addFreshEntity(falling);
	}

	public PixelGrid grid() {
		return this.grid;
	}

	public BlockPos from() {
		return this.from;
	}

	@Override
	public void recreateFromPacket(ClientboundAddEntityPacket packet) {
		super.recreateFromPacket(packet);
		this.from = this.blockPosition();
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(PIXELS, new CompoundTag());
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);
		if (PIXELS.equals(key) && this.level().isClientSide()) {
			this.grid = PixelGrid.load(this.entityData.get(PIXELS), this.level().holderLookup(Registries.BLOCK));
		}
	}

	@Override
	public void tick() {
		this.time++;
		this.applyGravity();
		this.move(MoverType.SELF, this.getDeltaMovement());
		this.applyEffectsFromBlocks();
		this.handlePortal();
		if (this.level() instanceof ServerLevel level && this.isAlive()) {
			BlockPos pos = this.blockPosition();
			if (this.grid.count() == 0) {
				this.discard();
			} else if (this.onGround()) {
				BlockState there = level.getBlockState(pos);
				this.setDeltaMovement(this.getDeltaMovement().multiply(0.7, -0.5, 0.7));
				if (!there.is(Blocks.MOVING_PISTON)) {
					this.land(level, pos, there);
				}
			} else if (this.time > 100 && (pos.getY() <= level.getMinY() || pos.getY() > level.getMaxY() + 1) || this.time > 600) {
				this.comeApart(level, pos);
			}
		}
		this.setDeltaMovement(this.getDeltaMovement().scale(0.98));
	}

	private void land(ServerLevel level, BlockPos pos, BlockState there) {
		if (!there.canBeReplaced(new DirectionalPlaceContext(level, pos, Direction.DOWN, ItemStack.EMPTY, Direction.UP))
			|| FallingBlock.isFree(level.getBlockState(pos.below()))) {
			this.comeApart(level, pos);
			return;
		}
		this.discard();
		Pixels.write(level, pos, this.grid);
		if (level.getBlockEntity(pos) instanceof PixelBlockEntity pixels) {
			pixels.putAll(this.block, level.registryAccess());
		}
		if (this.isAnvil()) {
			level.levelEvent(LevelEvent.SOUND_ANVIL_LAND, pos, 0);
		}
	}

	/** It could not come down in one piece, so it leaves what breaking it would have. */
	private void comeApart(ServerLevel level, BlockPos pos) {
		this.discard();
		if (level.getGameRules().get(GameRules.ENTITY_DROPS)) {
			PixelActions.leftBy(level, pos, this.grid, Map.of()).forEach(stack -> this.spawnAtLocation(level, stack));
		}
		PixelBlockEntity.spill(level, pos, this.block);
		if (this.isAnvil()) {
			level.levelEvent(LevelEvent.SOUND_ANVIL_BROKEN, pos, 0);
		}
	}

	private boolean isAnvil() {
		return this.grid.material().is(BlockTags.ANVIL);
	}

	/** A falling anvil hurts whoever it comes down on. */
	@Override
	public boolean causeFallDamage(double distance, float multiplier, DamageSource source) {
		int blocks = Mth.ceil(distance - 1.0);
		if (blocks > 0 && this.level() instanceof ServerLevel level && this.isAnvil()) {
			float damage = Math.min(blocks * 2, 40);
			level.getEntities(this, this.getBoundingBox(), EntitySelector.NO_CREATIVE_OR_SPECTATOR.and(EntitySelector.LIVING_ENTITY_STILL_ALIVE))
				.forEach(entity -> entity.hurtServer(level, this.damageSources().anvil(this), damage));
		}
		return false;
	}

	@Override
	protected double getDefaultGravity() {
		return 0.04;
	}

	@Override
	public boolean isPickable() {
		return !this.isRemoved();
	}

	@Override
	public boolean isAttackable() {
		return false;
	}

	@Override
	protected MovementEmission getMovementEmission() {
		return MovementEmission.NONE;
	}

	@Override
	public boolean displayFireAnimation() {
		return false;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput tag) {
		tag.store("block", CompoundTag.CODEC, this.block);
		tag.putInt("time", this.time);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput tag) {
		this.block = tag.read("block", CompoundTag.CODEC).orElseGet(CompoundTag::new);
		this.time = tag.getIntOr("time", 0);
		this.grid = PixelGrid.load(this.block, this.level().holderLookup(Registries.BLOCK));
		this.entityData.set(PIXELS, this.grid.save());
	}
}
