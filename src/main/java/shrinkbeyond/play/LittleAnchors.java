package shrinkbeyond.play;

import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.EntityType;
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
import shrinkbeyond.giant.Protection;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.size.TinySize;
import shrinkbeyond.size.TinyVoices;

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
				if (Protection.letsChange(server, region.pos())) {
					LittleBeds.blowUp(level, region);
				}
			} else if (!LittleBeds.isHome(server, region)) {
				LittleBeds.makeHome(server, region, 0.0F);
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
			if (!set(level, region, state.setValue(RespawnAnchorBlock.CHARGE, charge + 1))) {
				return ItemInteractionResult.CONSUME;
			}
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
		int home = LittleBeds.homePixel(player);
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			Pixel pixel = pixels.grid().pixel(i);
			if (home >= 0 && home != i || !pixel.isBuilt() || !pixel.state().is(Blocks.RESPAWN_ANCHOR) || pixel.state().getValue(RespawnAnchorBlock.CHARGE) == 0) {
				continue;
			}
			// Whoever is big and alive stays big while there is room, as with beds.
			if (alive && !TinySize.isTiny(player)) {
				Optional<Vec3> room = RespawnAnchorBlock.findStandUpPosition(EntityType.PLAYER, level, pos);
				if (room.isPresent()) {
					return LittleBeds.transition(level, pos, room.get(), then);
				}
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

	private static boolean set(Level level, PixelRegion region, BlockState state) {
		PixelLevel pixels = new PixelLevel(level);
		pixels.set(region.first(), Pixel.built(state));
		pixels.updateNeighbours();
		return pixels.write();
	}

	private static void sound(Level level, PixelRegion region, SoundEvent sound) {
		Vec3 at = region.box().getCenter();
		TinyVoices.little(level, null, at, sound, SoundSource.BLOCKS, 1.0F, 1.0F);
	}
}
