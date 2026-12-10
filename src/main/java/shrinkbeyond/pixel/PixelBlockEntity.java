package shrinkbeyond.pixel;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.play.LittleContainer;
import shrinkbeyond.play.LittleMachines;
import shrinkbeyond.play.TinyFurnace;

public class PixelBlockEntity extends BlockEntity {
	private static final String FURNACES = "furnaces";
	private static final String CONTAINERS = "containers";
	private static final String SIGNALS = "signals";

	/** Also read by the model while it builds the chunk on another thread. */
	private volatile PixelGrid grid = PixelGrid.EMPTY;
	/** The power the little redstone in here gives out on each side, four numbers a side. See Circuits. */
	private byte[] signals = new byte[24];
	/** What is in the little furnaces in here, by the pixel they are. Only the server knows. */
	private final Map<Integer, TinyFurnace> furnaces = new HashMap<>();
	/** The same for the little dispensers, droppers and hoppers. */
	private final Map<Integer, LittleContainer> containers = new HashMap<>();
	/** Whether each of those has its insides, so that a hopper works before anyone has looked into it. */
	private boolean furnished;

	public PixelBlockEntity(BlockPos pos, BlockState state) {
		super(Pixels.BLOCK_ENTITY.get(), pos, state);
	}

	public PixelGrid grid() {
		return this.grid;
	}

	/**
	 * What something next to this side is given.
	 *
	 * @param strong whether it is the power that goes on through a solid block
	 */
	int signal(Direction side, boolean strong) {
		if (strong && Circuits.isListening(this)) {
			return 0;
		}
		int at = side.ordinal() * 4 + (strong ? 2 : 0);
		int all = this.signals[at];
		int other = this.signals[at + 1];
		if (Circuits.isDustAsking()) {
			// One wire to the next gets weaker, also from little to big.
			return strong ? other : Math.max(other, all - 1);
		}
		return all;
	}

	/** Returns whether anything is different. */
	public boolean setSignals(byte[] signals) {
		if (Arrays.equals(this.signals, signals)) {
			return false;
		}
		this.signals = signals;
		this.setChanged();
		return true;
	}

	@Override
	public void onLoad() {
		super.onLoad();
		if (this.level != null) {
			Circuits.changed(this.level, this.worldPosition);
		}
	}

	@Override
	public void setRemoved() {
		super.setRemoved();
		if (this.level != null) {
			Circuits.changed(this.level, this.worldPosition);
		}
	}

	/** The insides of the little furnace at this pixel. */
	public TinyFurnace furnace(int index) {
		return this.furnaces.computeIfAbsent(index, at -> new TinyFurnace(this::setChanged));
	}

	/** The insides of the little dispenser, dropper or hopper at this pixel, or null when there is none. */
	@Nullable
	public LittleContainer container(int index) {
		BlockState state = this.grid.get(index);
		if (!LittleContainer.isOne(state)) {
			return null;
		}
		return this.containers.computeIfAbsent(index, at -> this.newContainer(at, state.getBlock()));
	}

	private LittleContainer newContainer(int index, Block block) {
		return new LittleContainer(block, () -> {
			this.setChanged();
			// A little comparator may be reading how full it is.
			Circuits.contentsChanged(this, index);
		});
	}

	private void tickContainers(ServerLevel level) {
		if (!this.furnished) {
			this.furnished = true;
			if (this.grid.hasContainers()) {
				for (int i = 0; i < PixelGrid.VOLUME; i++) {
					this.container(i);
				}
			}
		}
		for (Map.Entry<Integer, LittleContainer> entry : List.copyOf(this.containers.entrySet())) {
			BlockState state = this.grid.get(entry.getKey());
			if (state.getBlock() instanceof HopperBlock) {
				LittleMachines.hop(level, new PixelRegion(this.worldPosition, entry.getKey(), 1), state, entry.getValue());
			}
		}
	}

	void tick(ServerLevel level) {
		this.tickContainers(level);
		if (this.furnaces.isEmpty()) {
			return;
		}
		List<Integer> relight = new ArrayList<>();
		this.furnaces.forEach((index, furnace) -> {
			BlockState state = this.grid.get(index);
			if (state.is(Blocks.FURNACE)) {
				furnace.tick(level);
				if (state.getValue(AbstractFurnaceBlock.LIT) != furnace.isLit()) {
					relight.add(index);
				}
			}
		});
		if (!relight.isEmpty()) {
			PixelLevel pixels = new PixelLevel(level);
			for (int index : relight) {
				pixels.set(new PixelRegion(this.worldPosition, index, 1).first(), Pixel.built(this.grid.get(index).cycle(AbstractFurnaceBlock.LIT)));
			}
			pixels.write();
		}
	}

	/** Empties the little furnaces and containers that are not there any more, or all of them. */
	void spill(boolean all) {
		this.containers.entrySet().removeIf(entry -> {
			if (!all && this.grid.get(entry.getKey()).is(entry.getValue().block())) {
				return false;
			}
			entry.getValue().spill(this.level, new PixelRegion(this.worldPosition, entry.getKey(), 1));
			return true;
		});
		this.furnaces.entrySet().removeIf(entry -> {
			if (!all && this.grid.get(entry.getKey()).is(Blocks.FURNACE)) {
				return false;
			}
			entry.getValue().spill(this.level, new PixelRegion(this.worldPosition, entry.getKey(), 1));
			return true;
		});
	}

	void setGrid(PixelGrid grid) {
		this.grid = grid;
		this.furnished = false;
		if (this.level != null && !this.level.isClientSide) {
			this.spill(false);
			Circuits.changed(this.level, this.worldPosition);
		}
		this.setChanged();
		this.redraw();
	}

	/** On the server this sends the pixels to everyone nearby, on the client it draws them again. */
	private void redraw() {
		if (this.level != null) {
			this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), Block.UPDATE_ALL_IMMEDIATE);
		}
	}

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		tag.merge(this.grid.save());
		ListTag list = new ListTag();
		this.furnaces.forEach((index, furnace) -> {
			CompoundTag saved = furnace.save(registries);
			saved.putInt("at", index);
			list.add(saved);
		});
		if (!list.isEmpty()) {
			tag.put(FURNACES, list);
		}
		ListTag inside = new ListTag();
		this.containers.forEach((index, container) -> {
			CompoundTag saved = container.save(registries);
			saved.putInt("at", index);
			inside.add(saved);
		});
		if (!inside.isEmpty()) {
			tag.put(CONTAINERS, inside);
		}
		if (this.grid.isWired()) {
			tag.putByteArray(SIGNALS, this.signals);
		}
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		this.grid = PixelGrid.load(tag, registries.lookupOrThrow(Registries.BLOCK));
		byte[] signals = tag.getByteArray(SIGNALS);
		this.signals = signals.length == 24 ? signals : new byte[24];
		this.furnaces.clear();
		for (Tag saved : tag.getList(FURNACES, Tag.TAG_COMPOUND)) {
			this.furnace(((CompoundTag) saved).getInt("at")).load((CompoundTag) saved, registries);
		}
		this.containers.clear();
		this.furnished = false;
		for (Tag saved : tag.getList(CONTAINERS, Tag.TAG_COMPOUND)) {
			CompoundTag inside = (CompoundTag) saved;
			int index = inside.getInt("at");
			LittleContainer container = this.newContainer(index, LittleContainer.blockIn(inside));
			container.load(inside, registries);
			this.containers.put(index, container);
		}
		if (this.level != null && this.level.isClientSide) {
			this.redraw();
		}
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		CompoundTag tag = this.saveWithoutMetadata(registries);
		tag.remove(FURNACES);
		tag.remove(CONTAINERS);
		tag.remove(SIGNALS);
		return tag;
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}
}
