package shrinkbeyond.play;

import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.size.TinySize;

/** Tiny items lying around. Anyone can pick them up. */
final class TinyDrops {
	private TinyDrops() {
	}

	static void register() {
		// Whatever dropped or threw it did so with the force for a normal item, which would send it flying. A big player
		// still throws as far as ever, or they would pick it straight back up: falling 16 times as gently, that takes a
		// quarter of the speed.
		MinecraftForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> {
			if (!event.getLevel().isClientSide && !event.loadedFromDisk() && event.getEntity() instanceof ItemEntity item && TinyItem.isTiny(item.getItem())) {
				boolean thrownByBig = item.getOwner() instanceof Player thrower && !TinySize.isTiny(thrower);
				item.setDeltaMovement(item.getDeltaMovement().scale(thrownByBig ? Math.sqrt(TinySize.TINY_SCALE) : TinySize.TINY_SCALE));
			}
		});
		// Tiny things are hard to find again, so what someone lost by dying waits for them.
		MinecraftForge.EVENT_BUS.addListener((LivingDropsEvent event) -> {
			if (event.getEntity() instanceof Player) {
				for (ItemEntity item : event.getDrops()) {
					if (TinyItem.isTiny(item.getItem())) {
						item.setUnlimitedLifetime();
					}
				}
			}
		});
		MinecraftForge.EVENT_BUS.addListener((EntityItemPickupEvent event) -> {
			if (TinyItem.isTiny(event.getItem().getItem()) && TinySize.isTiny(event.getEntity()) && !isWithinReach(event.getEntity(), event.getItem())) {
				event.setCanceled(true);
			}
		});
	}

	/** For a tiny player: as near as a normal player has to be to a normal item, both made tiny. */
	private static boolean isWithinReach(Player player, ItemEntity item) {
		double reach = TinySize.TINY_SCALE;
		return player.getBoundingBox().inflate(reach, reach / 2.0, reach).intersects(item.getBoundingBox());
	}

	/** What was dug out falls to the floor from where it was. */
	static void drop(Level level, PixelRegion region, List<ItemStack> stacks) {
		if (level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS)) {
			scatter(level, region, stacks);
		}
	}

	/** Puts these on the floor where a pixel was, whatever the world's rules say about digging. */
	static void scatter(Level level, PixelRegion region, List<ItemStack> stacks) {
		RandomSource random = level.random;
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
				level.addFreshEntity(item);
			}
		}
	}

	/** How many of these lie around here. */
	static int count(Level level, AABB area, ItemStack wanted) {
		return find(level, area, wanted).stream().mapToInt(item -> item.getItem().getCount()).sum();
	}

	/** Removes up to this many of these from the floor and returns how many that were. */
	static int take(Level level, AABB area, ItemStack wanted, int amount) {
		int taken = 0;
		for (ItemEntity item : find(level, area, wanted)) {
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

	private static List<ItemEntity> find(Level level, AABB area, ItemStack wanted) {
		return level.getEntitiesOfClass(ItemEntity.class, area, item -> ItemStack.isSameItemSameComponents(item.getItem(), wanted));
	}
}
