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
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.play.TinyFurnace;

public class PixelBlockEntity extends BlockEntity {
	private static final String FURNACES = "furnaces";
	private static final String SIGNALS = "signals";

	/** Also read by the model while it builds the chunk on another thread. */
	private volatile PixelGrid grid = PixelGrid.EMPTY;
	/** The power the little redstone in here gives out on each side, four numbers a side. See Circuits. */
	private byte[] signals = new byte[24];
	/** What is in the little furnaces in here, by the pixel they are. Only the server knows. */
	private final Map<Integer, TinyFurnace> furnaces = new HashMap<>();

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

	void tick(ServerLevel level) {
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

	/** Empties the little furnaces that are not there any more, or all of them. */
	void spill(boolean all) {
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
		if (this.level != null && this.level.isClientSide) {
			this.redraw();
		}
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		CompoundTag tag = this.saveWithoutMetadata(registries);
		tag.remove(FURNACES);
		tag.remove(SIGNALS);
		return tag;
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}
}
