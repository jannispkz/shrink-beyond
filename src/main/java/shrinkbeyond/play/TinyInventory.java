package shrinkbeyond.play;

import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.size.TinySize;

/** Giving tiny items to players and taking them away again. */
final class TinyInventory {
	/** How many tiny blocks you get out of a normal one. There would be thousands, but nobody could carry those. */
	private static final int PER_BLOCK = 64;

	private TinyInventory() {
	}

	static void register() {
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> emptyPouch((ServerPlayer) event.getEntity()));
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> TinyCrafting.forget(event.getEntity()));
		// Items are thrown from a bit below the eyes, which is under the floor for a tiny player.
		MinecraftForge.EVENT_BUS.addListener((ItemTossEvent event) -> {
			if (TinySize.isTiny(event.getPlayer())) {
				event.getEntity().setPos(event.getPlayer().getEyePosition());
			}
		});
	}

	static void give(ServerPlayer player, List<ItemStack> stacks) {
		for (ItemStack stack : stacks) {
			player.getInventory().placeItemBackInInventory(stack.copy());
		}
		if (!stacks.isEmpty()) {
			player.level().playSound(
				null, player.getX(), player.getY(), player.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS,
				0.12F, 1.5F + player.getRandom().nextFloat() * 0.5F
			);
		}
	}

	static int count(Player player, ItemStack wanted) {
		int count = 0;
		Inventory inventory = player.getInventory();
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			count += ItemStack.isSameItemSameComponents(stack, wanted) ? stack.getCount() : 0;
		}
		return count;
	}

	/** Whether this player has enough to place this many tiny blocks of what they hold. */
	static boolean canPay(Player player, ItemStack held, int amount) {
		int whole = TinyItem.isTiny(held) ? 0 : held.getCount();
		return count(player, TinyItem.shrink(held)) + whole * perBlock(held) >= amount;
	}

	/** A block of diamonds or the like only gives one tiny one, which holds as many diamonds as the big one did. */
	private static int perBlock(ItemStack held) {
		return Materials.isStorage(held) ? 1 : PER_BLOCK;
	}

	/** Takes tiny blocks out of the hand first and then out of the inventory. When there are not enough, a normal one is taken apart. */
	static void pay(Player player, ItemStack held, int amount) {
		ItemStack tiny = TinyItem.shrink(held).copy();
		if (TinyItem.isTiny(held)) {
			int fromHand = Math.min(amount, held.getCount());
			held.shrink(fromHand);
			amount -= fromHand;
		}
		amount -= take(player, tiny, amount);
		if (amount > 0 && player instanceof ServerPlayer serverPlayer) {
			int per = perBlock(held);
			int whole = (amount + per - 1) / per;
			held.shrink(whole);
			int left = whole * per - amount;
			if (left > 0) {
				give(serverPlayer, List.of(tiny.copyWithCount(left)));
			}
		}
	}

	static int take(Player player, ItemStack wanted, int amount) {
		int taken = 0;
		Inventory inventory = player.getInventory();
		for (int slot = 0; slot < inventory.getContainerSize() && taken < amount; slot++) {
			if (ItemStack.isSameItemSameComponents(inventory.getItem(slot), wanted)) {
				taken += inventory.removeItem(slot, amount - taken).getCount();
			}
		}
		return taken;
	}

	/** Pixels used to be kept in a pouch instead of the inventory. Any good amount of them comes back as a whole block. */
	private static void emptyPouch(ServerPlayer player) {
		CompoundTag data = player.getPersistentData().getCompound(ServerPlayer.PERSISTED_NBT_TAG);
		CompoundTag pixels = data.getCompound("shrinkbeyond:pouch").getCompound("pixels");
		for (String id : pixels.getAllKeys()) {
			Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
			long count = pixels.getLong(id);
			int whole = (int) ((count + PixelGrid.VOLUME - PER_BLOCK) / PixelGrid.VOLUME);
			ItemStack normal = new ItemStack(item, whole > 0 ? whole : (int) count);
			player.getInventory().placeItemBackInInventory(whole > 0 ? normal : TinyItem.shrink(normal));
		}
		data.remove("shrinkbeyond:pouch");
	}
}
