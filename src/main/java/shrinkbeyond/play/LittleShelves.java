package shrinkbeyond.play;

import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ShelfBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;

/**
 * Shelves made of a single pixel. Like big ones they show three things, and a row of them with power swaps the whole
 * hotbar. How they join up is worked out in the hidden world, see {@link shrinkbeyond.circuit.Working}.
 */
public final class LittleShelves {
	public static final int SLOTS = 3;

	private LittleShelves() {
	}

	/** The slot that was clicked, or -1 when it was not the front. */
	private static int slot(BlockHitResult hit, PixelRegion region, Direction facing) {
		if (hit.getDirection() != facing) {
			return -1;
		}
		Vec3 in = hit.getLocation().scale(PixelGrid.SIZE).subtract(Vec3.atLowerCornerOf(region.first()));
		double along = switch (facing) {
			case NORTH -> 1.0 - in.x;
			case SOUTH -> in.x;
			case WEST -> in.z;
			default -> 1.0 - in.z;
		};
		// The big one measures in whole sixteenths, so the last slot is a little wider.
		return Math.clamp(Mth.floor(along * 16.0 / 5.0), 0, SLOTS - 1);
	}

	static boolean use(Player player, InteractionHand hand, BlockHitResult hit, PixelRegion region, BlockState state) {
		int slot = slot(hit, region, state.getValue(ShelfBlock.FACING));
		if (slot < 0 || hand != InteractionHand.MAIN_HAND || !(player.level().getBlockEntity(region.pos()) instanceof PixelBlockEntity pixels)) {
			return false;
		}
		boolean powered = state.getValue(ShelfBlock.POWERED);
		ItemStack held = player.getMainHandItem();
		LittleContainer inside = pixels.container(region.corner());
		if (!powered && (held.isEmpty() ? inside.getItem(slot).isEmpty() : !TinyItem.isTiny(held))) {
			return false;
		}
		if (!(player.level() instanceof ServerLevel level)) {
			return true;
		}
		if (powered) {
			if (swapAll(player.getInventory(), level, region.first(), (ShelfBlock) state.getBlock())) {
				sound(level, region, SoundEvents.SHELF_MULTI_SWAP);
				Circuits.hear(level, region.box().getCenter(), GameEvent.ENTITY_INTERACT, GameEvent.Context.of(player));
			}
			return true;
		}
		ItemStack taken = inside.getItem(slot);
		inside.setItem(slot, held.copy());
		if (!taken.isEmpty() || !player.hasInfiniteMaterials()) {
			player.setItemInHand(hand, taken);
		}
		sound(level, region, taken.isEmpty() ? SoundEvents.SHELF_PLACE_ITEM : held.isEmpty() ? SoundEvents.SHELF_TAKE_ITEM : SoundEvents.SHELF_SINGLE_SWAP);
		Circuits.hear(level, region.box().getCenter(), GameEvent.ITEM_INTERACT_FINISH, GameEvent.Context.of(player));
		return true;
	}

	/** Swaps the right end of the hotbar with everything on this shelf and the ones joined to it. What is not tiny stays. */
	private static boolean swapAll(Inventory inventory, ServerLevel level, BlockPos at, ShelfBlock block) {
		// A big shelf right beside it is in the list as well, but that one is not joined to these.
		List<LittleContainer> row = block.getAllBlocksConnectedTo(new PixelLevel(level), at).stream()
			.map(one -> level.getBlockEntity(PixelLevel.blockOf(one)) instanceof PixelBlockEntity pixels
				? pixels.container(PixelGrid.index(one.getX() & 15, one.getY() & 15, one.getZ() & 15)) : null)
			.filter(Objects::nonNull)
			.toList();
		boolean swapped = false;
		int hotbar = Inventory.getSelectionSize() - row.size() * SLOTS;
		for (LittleContainer shelf : row) {
			for (int slot = 0; slot < SLOTS; slot++, hotbar++) {
				ItemStack carried = inventory.getItem(hotbar);
				ItemStack shown = shelf.getItem(slot);
				if (carried.isEmpty() && shown.isEmpty() || !carried.isEmpty() && !TinyItem.isTiny(carried)) {
					continue;
				}
				shelf.setItem(slot, carried);
				inventory.setItem(hotbar, shown);
				swapped = true;
			}
		}
		return swapped;
	}

	/** What a comparator reads that stands behind one: which of its three places have something on them. */
	static int signal(LittleContainer inside) {
		int signal = 0;
		for (int slot = 0; slot < SLOTS; slot++) {
			signal |= inside.getItem(slot).isEmpty() ? 0 : 1 << slot;
		}
		return signal;
	}

	private static void sound(ServerLevel level, PixelRegion region, SoundEvent sound) {
		LittleKeepsakes.sound(level, region, sound, 1.0F);
	}
}
