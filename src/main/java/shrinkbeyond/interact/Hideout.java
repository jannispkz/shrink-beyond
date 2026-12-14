package shrinkbeyond.interact;

import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import shrinkbeyond.Saving;

/**
 * What there is to see inside a chest or the like: the walls, and what is stored there. It is there while someone
 * tiny is in it, while it is open, and for as long as it has holes, and it tells everyone's game what to draw.
 */
public class Hideout extends Entity {
	private static final EntityDataAccessor<CompoundTag> ITEMS = SynchedEntityData.defineId(Hideout.class, Saving.SYNCED);

	private static final EntityDataAccessor<CompoundTag> HOLES = SynchedEntityData.defineId(Hideout.class, Saving.SYNCED);
	/** Long enough for a lid that was just clicked to start opening. */
	private static final int SETTLE_TICKS = 10;

	/** Who is in here, as far as the server knows. */
	private final Set<Player> guests = new HashSet<>();

	public Hideout(EntityType<? extends Hideout> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	@Override
	public void tick() {
		super.tick();
		BlockPos pos = this.blockPosition();
		if (this.level().isClientSide()) {
			this.showHoles(pos);
			return;
		}
		// Hiding used to be sitting on this.
		this.ejectPassengers();
		this.guests.removeIf(player -> player.isRemoved() || player.level() != this.level() || !pos.equals(Hideouts.around(player)));
		BlockState state = this.level().getBlockState(pos);
		if (!Hideouts.isHidingPlace(state)
			|| this.guests.isEmpty() && this.tickCount > SETTLE_TICKS && !Shells.isChanged(this.level(), pos, state)) {
			this.discard();
		} else if (this.tickCount % 5 == 1) {
			this.publish();
		}
	}

	/** Tells everyone's game what is in here now and where the holes are. */
	void publish() {
		BlockPos pos = this.blockPosition();
		this.entityData.set(ITEMS, this.contents(pos));
		CompoundTag holes = new CompoundTag();
		holes.putIntArray("Pixels", Shells.dug(this.level().getBlockEntity(pos)).stream().toArray());
		this.entityData.set(HOLES, holes);
	}

	/** On the client, hands the holes to the block, which is drawn again when they changed. */
	private void showHoles(BlockPos pos) {
		BlockEntity entity = this.level().getBlockEntity(pos);
		if (entity == null) {
			return;
		}
		BitSet dug = Shells.unpack(this.entityData.get(HOLES).getIntArray("Pixels").orElseGet(() -> new int[0]));
		if (!dug.equals(Shells.dug(entity))) {
			((Shells.Holder) entity).shrinkbeyond$setDug(dug);
			BlockState state = entity.getBlockState();
			this.level().sendBlockUpdated(pos, state, state, Block.UPDATE_IMMEDIATE);
		}
	}

	/** It is part of the block, not something that can be got rid of on its own. */
	@Override
	public void kill(ServerLevel level) {
	}

	void welcome(Player player) {
		if (this.guests.add(player)) {
			this.publish();
		}
	}

	private CompoundTag contents(BlockPos pos) {
		CompoundTag found = new CompoundTag();
		BlockEntity entity = this.level().getBlockEntity(pos);
		// Loot that nobody has looked at yet stays a surprise, and unmade.
		if (entity instanceof Container container && !(entity instanceof RandomizableContainer loot && loot.getLootTable() != null)) {
			for (int slot = 0; slot < container.getContainerSize(); slot++) {
				ItemStack stack = container.getItem(slot);
				if (!stack.isEmpty()) {
					found.put(Integer.toString(slot), Saving.item(this.registryAccess(), stack));
				}
			}
		}
		return found;
	}

	/** What is stored here, by slot. */
	public Map<Integer, ItemStack> items() {
		CompoundTag saved = this.entityData.get(ITEMS);
		Map<Integer, ItemStack> items = new HashMap<>();
		for (String slot : saved.keySet()) {
			items.put(Integer.parseInt(slot), Saving.item(this.registryAccess(), saved.getCompoundOrEmpty(slot)));
		}
		return items;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(ITEMS, new CompoundTag());
		builder.define(HOLES, new CompoundTag());
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
	}
}
