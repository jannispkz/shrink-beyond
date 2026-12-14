package shrinkbeyond.play;

import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Prediction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import shrinkbeyond.depth.Depth;
import shrinkbeyond.size.TinySize;

/**
 * What someone wears or fights with has to be their size. Normal armour, pumpkins and heads come off someone tiny and
 * stay off, a normal weapon is no better than their fist, and a normal shield is too heavy to lift.
 */
public final class TinyGear {
	private TinyGear() {
	}

	static void register() {
		// However it got there, whether they shrank in it or something put it on them.
		TickEvent.PlayerTickEvent.Post.BUS.addListener(event -> {
			if (event.player() instanceof ServerPlayer player && player.isAlive() && TinySize.usesTinyThings(player)) {
				takeOff(player);
			}
		});
		// Dying makes you normal sized again, and with keepInventory on you would still be wearing the tiny things.
		PlayerEvent.PlayerRespawnEvent.BUS.addListener(event -> {
			if (event.getEntity() instanceof ServerPlayer player && !TinySize.usesTinyThings(player)) {
				TinyItem.takeOffArmour(player);
			}
		});
		PlayerInteractEvent.RightClickItem.BUS.addListener(event -> {
			ItemStack held = event.getItemStack();
			if (TinySize.usesTinyThings(event.getEntity()) && (isTooBigToWear(held) || held.getItem() instanceof ShieldItem)) {
				event.setCancellationResult(InteractionResult.FAIL);
				return true;
			}
			return false;
		});
	}

	/** Whatever normal sized thing is worn. The tiny ones are an item of their own, so they never count. */
	public static boolean isTooBigToWear(ItemStack stack) {
		Equippable worn = stack.get(DataComponents.EQUIPPABLE);
		return worn != null && worn.slot().isArmor() && !TinyItem.isTiny(stack);
	}

	private static void takeOff(ServerPlayer player) {
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			if (slot.isArmor() && isTooBigToWear(player.getItemBySlot(slot))) {
				player.getInventory().placeItemBackInInventory(player.getItemBySlot(slot).copyAndClear(), Prediction.SERVER_ONLY);
			}
		}
	}

	/** Whether what they hold is a normal thing, far too big to swing. */
	public static boolean holdsSomethingTooBig(Player player) {
		return TinySize.usesTinyThings(player) && !player.getMainHandItem().isEmpty() && !TinyItem.isTiny(player.getMainHandItem());
	}

	/** How hard someone hits with nothing in their hand, whatever is in it now. */
	public static double bareHanded(Player player) {
		AttributeInstance bare = new AttributeInstance(Attributes.ATTACK_DAMAGE, changed -> {
		});
		bare.replaceFrom(player.getAttribute(Attributes.ATTACK_DAMAGE));
		player.getMainHandItem().forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
			if (attribute.equals(Attributes.ATTACK_DAMAGE)) {
				bare.removeModifier(modifier.id());
			}
		});
		return bare.getValue();
	}

	/** Whether this is the thing, or a tiny one in the hands of someone small enough for it to do them any good. */
	public static boolean counts(ItemStack stack, Item item, Entity user) {
		return stack.is(item) || TinyItem.isTiny(stack) && TinyItem.grow(stack).is(item) && (TinySize.isTiny(user) || Depth.of(user.level()) != null);
	}
}
