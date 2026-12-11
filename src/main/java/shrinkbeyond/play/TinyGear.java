package shrinkbeyond.play;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ElytraItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import shrinkbeyond.depth.Depth;
import shrinkbeyond.size.TinySize;

/**
 * What someone wears or fights with has to be their size. Normal armour comes off someone tiny and stays off, a normal
 * weapon is no better than their fist, and a normal shield is too heavy to lift.
 */
public final class TinyGear {
	private TinyGear() {
	}

	static void register() {
		// However it got there, whether they shrank in it or something put it on them.
		MinecraftForge.EVENT_BUS.addListener((TickEvent.PlayerTickEvent.Post event) -> {
			if (event.player instanceof ServerPlayer player && player.isAlive() && TinySize.usesTinyThings(player)) {
				takeOff(player);
			}
		});
		// Dying makes you normal sized again, and with keepInventory on you would still be wearing the tiny things.
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent event) -> {
			if (event.getEntity() instanceof ServerPlayer player && !TinySize.usesTinyThings(player)) {
				TinyItem.takeOffArmour(player);
			}
		});
		MinecraftForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickItem event) -> {
			ItemStack held = event.getItemStack();
			if (TinySize.usesTinyThings(event.getEntity()) && (isTooBigToWear(held) || held.getItem() instanceof ShieldItem)) {
				event.setCancellationResult(InteractionResult.FAIL);
				event.setCanceled(true);
			}
		});
	}

	/** Normal armour and wings. The tiny ones are an item of their own, so they never count. */
	public static boolean isTooBigToWear(ItemStack stack) {
		return stack.getItem() instanceof ArmorItem || stack.getItem() instanceof ElytraItem;
	}

	private static void takeOff(ServerPlayer player) {
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			if (slot.isArmor() && isTooBigToWear(player.getItemBySlot(slot))) {
				player.getInventory().placeItemBackInInventory(player.getItemBySlot(slot).copyAndClear());
			}
		}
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
