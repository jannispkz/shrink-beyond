package shrinkbeyond.mixin;

import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.config.Settings;
import shrinkbeyond.interact.Openings;
import shrinkbeyond.interact.Solids;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.size.TinySize;

@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class BlockStateBaseMixin {
	/** A pixel of a big block is no block of its own, so in the hidden world it leaves nothing. */
	@Inject(method = "getDrops", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$dropAsAPiece(LootParams.Builder where, CallbackInfoReturnable<List<ItemStack>> info) {
		Vec3 at = Circuits.isHidden(where.getLevel()) ? where.getOptionalParameter(LootContextParams.ORIGIN) : null;
		if (at != null && Circuits.isPiece(where.getLevel(), BlockPos.containing(at))) {
			info.setReturnValue(List.of());
		}
	}

	/** A little blast breaks nothing big that cannot be dug, like bedrock or a chest. What stands in for it stays as well. */
	@Inject(method = "onExplosionHit", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$standInForSomethingBig(
		ServerLevel level, BlockPos pos, Explosion explosion, BiConsumer<ItemStack, BlockPos> drops, CallbackInfo info
	) {
		if (Circuits.isHidden(level) && Circuits.isFixed(level, pos)) {
			info.cancel();
		}
	}

	/** What a tiny player or item bumps into. The second one keeps the camera behind them inside a room as well. */
	@Inject(
		method = {
			"getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
			"getVisualShape"
		},
		at = @At("HEAD"),
		cancellable = true
	)
	private void shrinkbeyond$fitThroughHoles(BlockGetter level, BlockPos pos, CollisionContext context, CallbackInfoReturnable<VoxelShape> info) {
		if (context instanceof EntityCollisionContext entity && TinySize.fitsInTinyPlaces(entity.getEntity())) {
			if (entity.getEntity() instanceof Player player && !Settings.of(player.level()).fitThroughGaps() && Openings.isBarrier((BlockState) (Object) this)) {
				// As closed as it is for everyone else, but no higher than it looks.
				info.setReturnValue(TinyShapes.normal((BlockState) (Object) this));
				return;
			}
			VoxelShape shape = TinyShapes.of((BlockState) (Object) this, level, pos);
			if (shape != null) {
				BlockState state = (BlockState) (Object) this;
				// Plants are drawn a bit off the middle, differently from place to place.
				if (state.hasOffsetFunction()) {
					Vec3 offset = state.getOffset(pos);
					shape = shape.move(offset.x, offset.y, offset.z);
				}
				info.setReturnValue(shape);
			}
		} else if (context instanceof EntityCollisionContext entity && Solids.isSoft((BlockState) (Object) this) && Solids.isLittle(entity.getEntity())) {
			info.setReturnValue(TinyShapes.normal((BlockState) (Object) this));
		}
	}
}
