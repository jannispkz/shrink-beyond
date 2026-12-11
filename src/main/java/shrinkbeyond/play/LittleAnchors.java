package shrinkbeyond.play;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;

/**
 * A respawn anchor of one pixel, by the rules of a big one: tiny glowstone charges it, in the nether it is a home that
 * costs a charge every time, and anywhere else it blows up. Coming back to one, you are tiny, see {@link LittleBeds}.
 */
final class LittleAnchors {
	private LittleAnchors() {
	}

	/** Someone tiny uses a little anchor with anything that does not charge it. An empty one does nothing. */
	static boolean use(Player player, PixelRegion region, BlockState state) {
		int charge = state.getValue(RespawnAnchorBlock.CHARGE);
		// What the other hand holds gets to charge it first.
		if (charge == 0 || charge < RespawnAnchorBlock.MAX_CHARGES && isFuel(player.getOffhandItem()) && !isFuel(player.getMainHandItem())) {
			return false;
		}
		if (player instanceof ServerPlayer server) {
			ServerLevel level = server.serverLevel();
			if (!RespawnAnchorBlock.canSetSpawn(level)) {
				LittleBeds.blowUp(level, region);
			} else if (server.getRespawnDimension() != level.dimension() || !region.pos().equals(server.getRespawnPosition())) {
				server.setRespawnPosition(level.dimension(), region.pos(), 0.0F, false, true);
				sound(level, region, SoundEvents.RESPAWN_ANCHOR_SET_SPAWN);
			}
		}
		return true;
	}

	/** Tiny glowstone on a little anchor with room for it, or null for everything else. */
	@Nullable
	static ItemInteractionResult charge(ItemStack held, Player player, PixelRegion region, BlockState state) {
		int charge = state.getValue(RespawnAnchorBlock.CHARGE);
		if (!isFuel(held) || charge >= RespawnAnchorBlock.MAX_CHARGES) {
			return null;
		}
		Level level = player.level();
		if (!level.isClientSide) {
			set(level, region, state.setValue(RespawnAnchorBlock.CHARGE, charge + 1));
			sound(level, region, SoundEvents.RESPAWN_ANCHOR_CHARGE);
		}
		held.consume(1, player);
		return ItemInteractionResult.sidedSuccess(level.isClientSide);
	}

	/** Where someone whose home is a charged little anchor comes back, or null when it is not one. */
	@Nullable
	static DimensionTransition respawn(
		ServerPlayer player, ServerLevel level, BlockPos pos, boolean alive, DimensionTransition.PostDimensionTransition then
	) {
		if (!RespawnAnchorBlock.canSetSpawn(level) || !(level.getBlockEntity(pos) instanceof PixelBlockEntity pixels)) {
			return null;
		}
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			Pixel pixel = pixels.grid().pixel(i);
			if (!pixel.isBuilt() || !pixel.state().is(Blocks.RESPAWN_ANCHOR) || pixel.state().getValue(RespawnAnchorBlock.CHARGE) == 0) {
				continue;
			}
			PixelRegion region = new PixelRegion(pos, i, 1);
			DimensionTransition back = LittleBeds.wakeBy(player, level, pos, List.of(region.first()), then);
			if (back != null) {
				// Coming home from the End costs nothing.
				if (!alive) {
					set(level, region, pixel.state().setValue(RespawnAnchorBlock.CHARGE, pixel.state().getValue(RespawnAnchorBlock.CHARGE) - 1));
					sound(level, region, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value());
				}
				return back;
			}
		}
		return null;
	}

	private static boolean isFuel(ItemStack stack) {
		return TinyItem.grow(stack).is(Items.GLOWSTONE);
	}

	private static void set(Level level, PixelRegion region, BlockState state) {
		PixelLevel pixels = new PixelLevel(level);
		pixels.set(region.first(), Pixel.built(state));
		pixels.updateNeighbours();
		pixels.write();
	}

	private static void sound(Level level, PixelRegion region, SoundEvent sound) {
		Vec3 at = region.box().getCenter();
		level.playSound(null, at.x, at.y, at.z, sound, SoundSource.BLOCKS, 0.5F, 1.4F);
	}
}
