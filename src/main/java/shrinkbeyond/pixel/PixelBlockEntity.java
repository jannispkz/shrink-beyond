package shrinkbeyond.pixel;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class PixelBlockEntity extends BlockEntity {
	/** Also read by the model while it builds the chunk on another thread. */
	private volatile PixelGrid grid = PixelGrid.EMPTY;

	public PixelBlockEntity(BlockPos pos, BlockState state) {
		super(Pixels.BLOCK_ENTITY.get(), pos, state);
	}

	public PixelGrid grid() {
		return this.grid;
	}

	void setGrid(PixelGrid grid) {
		this.grid = grid;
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
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		this.grid = PixelGrid.load(tag, registries.lookupOrThrow(Registries.BLOCK));
		if (this.level != null && this.level.isClientSide) {
			this.redraw();
		}
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		return this.saveWithoutMetadata(registries);
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}
}
