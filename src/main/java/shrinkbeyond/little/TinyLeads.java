package shrinkbeyond.little;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/** A tiny lead and a tiny name tag on a creature. The lead that comes off again is as tiny as the one that went on. */
public final class TinyLeads {
	/** Noted on whoever is on a tiny lead, as the game only knows one kind of lead. */
	private static final String TINY = "shrinkbeyond:tiny_lead";

	private TinyLeads() {
	}

	static void register() {
		PlayerInteractEvent.EntityInteractSpecific.BUS.addListener(event -> {
			InteractionResult result = use(event.getEntity(), event.getTarget(), event.getItemStack());
			if (result != null) {
				event.setCancellationResult(result);
				return true;
			}
			return false;
		});
	}

	/** Null when the game should carry on with what it would do. */
	private static InteractionResult use(Player player, Entity target, ItemStack stack) {
		if (stack.is(Items.LEAD) && target instanceof Leashable leashable && !leashable.isLeashed()) {
			target.getPersistentData().remove(TINY);
		}
		if (!TinySize.isTiny(player) || TinySize.isSpeck(player) || player.isSpectator() || !TinyItem.isTiny(stack) || !target.isAlive()) {
			return null;
		}
		Item item = TinyItem.grow(stack).getItem();
		boolean client = player.level().isClientSide();
		if (item == Items.LEAD && target instanceof Leashable leashable && leashable.getLeashHolder() != player && leashable.canBeLeashed()) {
			if (!client) {
				leashable.setLeashedTo(player, true);
				target.getPersistentData().putBoolean(TINY, true);
				stack.consume(1, player);
			}
			return InteractionResult.SUCCESS;
		}
		if (item == Items.NAME_TAG && target instanceof LivingEntity living) {
			InteractionResult named = item.interactLivingEntity(player.hasInfiniteMaterials() ? stack.copy() : stack, player, living, player.getUsedItemHand());
			return named.consumesAction() ? named : null;
		}
		return null;
	}

	/** What really drops when this entity drops these. */
	public static ItemStack dropped(Entity from, ItemStack stack) {
		if (stack.is(Items.LEAD) && from.getPersistentData().getBooleanOr(TINY, false)) {
			from.getPersistentData().remove(TINY);
			return TinyItem.shrink(stack);
		}
		return stack;
	}
}
