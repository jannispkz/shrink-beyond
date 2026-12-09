package shrinkbeyond.interact;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.Container;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * What there is to see inside a chest or the like while someone tiny is in it: the walls, and what is stored there.
 * It is only there that long, and it tells everyone's game what to draw.
 */
public class Hideout extends Entity {
	private static final EntityDataAccessor<CompoundTag> ITEMS = SynchedEntityData.defineId(Hideout.class, EntityDataSerializers.COMPOUND_TAG);

	/** Who is in here, as far as the server knows. */
	private final Set<Player> guests = new HashSet<>();

	public Hideout(EntityType<? extends Hideout> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level().isClientSide) {
			return;
		}
		// Hiding used to be sitting on this.
		this.ejectPassengers();
		BlockPos pos = this.blockPosition();
		this.guests.removeIf(player -> player.isRemoved() || player.level() != this.level() || !pos.equals(Hideouts.around(player)));
		if (this.guests.isEmpty()) {
			this.discard();
		} else if (this.tickCount % 5 == 1) {
			this.entityData.set(ITEMS, this.contents(pos));
		}
	}

	/** Returns true when they were not in here yet. */
	boolean welcome(Player player) {
		if (!this.guests.add(player)) {
			return false;
		}
		this.entityData.set(ITEMS, this.contents(this.blockPosition()));
		return true;
	}

	List<Player> guests() {
		return List.copyOf(this.guests);
	}

	private CompoundTag contents(BlockPos pos) {
		CompoundTag found = new CompoundTag();
		BlockEntity entity = this.level().getBlockEntity(pos);
		// Loot that nobody has looked at yet stays a surprise, and unmade.
		if (entity instanceof Container container && !(entity instanceof RandomizableContainer loot && loot.getLootTable() != null)) {
			for (int slot = 0; slot < container.getContainerSize(); slot++) {
				ItemStack stack = container.getItem(slot);
				if (!stack.isEmpty()) {
					found.put(Integer.toString(slot), stack.save(this.registryAccess()));
				}
			}
		}
		return found;
	}

	/** What is stored here, by slot. */
	public Map<Integer, ItemStack> items() {
		CompoundTag saved = this.entityData.get(ITEMS);
		Map<Integer, ItemStack> items = new HashMap<>();
		for (String slot : saved.getAllKeys()) {
			items.put(Integer.parseInt(slot), ItemStack.parseOptional(this.registryAccess(), saved.getCompound(slot)));
		}
		return items;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(ITEMS, new CompoundTag());
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
	}
}
