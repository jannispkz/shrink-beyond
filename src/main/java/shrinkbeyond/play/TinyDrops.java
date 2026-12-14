package shrinkbeyond.play;

import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.depth.Depth;
import shrinkbeyond.mixin.ItemThrowerAccessor;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.size.TinySize;

/** Tiny items lying around. Anyone can pick them up, someone big only by crouching. */
public final class TinyDrops {
	private TinyDrops() {
	}

	static void register() {
		// Whatever dropped or threw it did so with the force for a normal item, which would send it flying. A big player
		// still throws as far as ever, or they would pick it straight back up: falling 16 times as gently, that takes a
		// quarter of the speed.
		EntityJoinLevelEvent.BUS.addListener(event -> {
			if (!event.getLevel().isClientSide() && !event.loadedFromDisk() && event.getEntity() instanceof ItemEntity item && TinyItem.isTiny(item.getItem())) {
				boolean thrownByBig = item.getOwner() instanceof Player thrower && !TinySize.isTiny(thrower);
				item.setDeltaMovement(item.getDeltaMovement().scale(thrownByBig ? Math.sqrt(TinySize.TINY_SCALE) : TinySize.TINY_SCALE));
			}
		});
		// Someone big would sweep up what a tiny friend dropped without even noticing, so they have to bend down for it.
		// Further down players are only drawn big, and are smaller than any of it.
		EntityItemPickupEvent.BUS.addListener(event -> {
			if (isOverlooked(event.getItem().getItem(), event.getEntity())) {
				return true;
			}
			return false;
		});
	}

	/** What someone lets go of by dying. Tiny things are hard to find again, so those wait for them. */
	@Nullable
	public static ItemEntity lost(LivingEntity loser, ItemStack stack, boolean around, boolean thrown) {
		ItemEntity item = loser.createItemStackToDrop(stack, around, thrown);
		if (item != null && loser instanceof Player && TinyItem.isTiny(stack)) {
			item.setUnlimitedLifetime();
		}
		return item;
	}

	/** Whether this is something tiny that somebody big walks over without picking it up. */
	public static boolean isOverlooked(ItemStack stack, Player player) {
		return TinyItem.isTiny(stack) && !TinySize.isTiny(player) && !player.isShiftKeyDown() && Depth.of(player.level()) == null;
	}

	/** What came off falls to the floor from where it was. */
	static void drop(Level level, PixelRegion region, List<ItemStack> stacks) {
		drop(level, region, stacks, null);
	}

	/** @param digger whoever dug it out, who can take it back by undoing */
	static void drop(Level level, PixelRegion region, List<ItemStack> stacks, @Nullable Player digger) {
		if (level instanceof ServerLevel server && server.getGameRules().get(GameRules.BLOCK_DROPS)) {
			scatter(level, region, stacks, digger);
		}
	}

	/** Puts these on the floor where a pixel was, whatever the world's rules say about digging. */
	static void scatter(Level level, PixelRegion region, List<ItemStack> stacks) {
		scatter(level, region, stacks, null);
	}

	private static void scatter(Level level, PixelRegion region, List<ItemStack> stacks, @Nullable Player digger) {
		RandomSource random = level.getRandom();
		AABB box = region.box();
		double spread = box.getXsize() / 4.0;
		double halfHeight = 0.125 * TinySize.TINY_SCALE;
		for (ItemStack stack : stacks) {
			ItemStack left = stack.copy();
			while (!left.isEmpty()) {
				ItemEntity item = new ItemEntity(
					level,
					box.getCenter().x + Mth.nextDouble(random, -spread, spread),
					box.getCenter().y + Mth.nextDouble(random, -spread, spread) - halfHeight,
					box.getCenter().z + Mth.nextDouble(random, -spread, spread),
					left.split(left.getMaxStackSize())
				);
				item.setDefaultPickUpDelay();
				if (digger != null) {
					item.setThrower(digger);
				}
				level.addFreshEntity(item);
			}
		}
	}

	/** How many of these lie around here that this player dug out or threw there. */
	static int count(Player player, AABB area, ItemStack wanted) {
		return find(player, area, wanted).stream().mapToInt(item -> item.getItem().getCount()).sum();
	}

	/** Removes up to this many of these from the floor and returns how many that were. */
	static int take(Player player, AABB area, ItemStack wanted, int amount) {
		int taken = 0;
		for (ItemEntity item : find(player, area, wanted)) {
			ItemStack rest = item.getItem().copy();
			int here = Math.min(amount - taken, rest.getCount());
			taken += here;
			rest.shrink(here);
			if (rest.isEmpty()) {
				item.discard();
			} else {
				item.setItem(rest);
			}
		}
		return taken;
	}

	private static List<ItemEntity> find(Player player, AABB area, ItemStack wanted) {
		return player.level().getEntitiesOfClass(ItemEntity.class, area, item -> ItemStack.isSameItemSameComponents(item.getItem(), wanted)
			&& ((ItemThrowerAccessor) item).shrinkbeyond$thrower() != null && ((ItemThrowerAccessor) item).shrinkbeyond$thrower().matches(player));
	}
}
