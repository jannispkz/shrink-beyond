package shrinkbeyond.mixin;

import java.util.BitSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.interact.Shells;

/** The game tells nobody what a hive is like inside, but the holes in it are there for everyone to see. */
@Mixin(BeehiveBlockEntity.class)
abstract class ShellsHiveMixin extends BlockEntity {
	private ShellsHiveMixin(BlockEntityType<?> type, BlockPos pos, BlockState state) {
		super(type, pos, state);
	}

	@Override
	public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
		CompoundTag tag = super.getUpdateTag(registries);
		BitSet dug = Shells.dug(this);
		if (!dug.isEmpty()) {
			tag.putIntArray(Shells.SAVED, dug.stream().toArray());
		}
		return tag;
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Inject(method = "loadAdditional", at = @At("RETURN"))
	private void shrinkbeyond$showHoles(ValueInput input, CallbackInfo info) {
		if (this.level != null && this.level.isClientSide()) {
			this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), Block.UPDATE_ALL_IMMEDIATE);
		}
	}

	/** Bees look for a place to live that has some comb in it. */
	@Inject(method = "isFull", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$wantComb(CallbackInfoReturnable<Boolean> info) {
		if (!info.getReturnValue() && Shells.isBare(this)) {
			info.setReturnValue(true);
		}
	}
}
