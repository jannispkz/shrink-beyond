package shrinkbeyond.size;

import net.minecraft.util.Prediction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import shrinkbeyond.config.Limits;
import shrinkbeyond.depth.Depth;
import shrinkbeyond.depth.Journey;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.giant.Orbit;
import shrinkbeyond.giant.Protection;
import shrinkbeyond.net.Network;
import shrinkbeyond.play.TinyItem;

/** Red mushrooms make you one size smaller, brown mushrooms one size bigger, from a speck all the way to a giant. */
public final class Mushrooms {
	private static final FoodProperties FOOD = new FoodProperties.Builder().nutrition(1).saturationModifier(0.1F).alwaysEdible().build();

	private Mushrooms() {
	}

	public static void register() {
		for (Item mushroom : new Item[] {Items.RED_MUSHROOM, Items.BROWN_MUSHROOM}) {
			BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.add(
				mushroom.builtInRegistryHolder().key(), (data, registries, key) -> data.set(DataComponents.FOOD, FOOD).set(DataComponents.CONSUMABLE, Consumables.DEFAULT_FOOD)
			);
		}
		LivingEntityUseItemEvent.Start.BUS.addListener(Mushrooms::onStartEating);
		LivingEntityUseItemEvent.Tick.BUS.addListener(Mushrooms::onLastBite);
		LivingEntityUseItemEvent.Finish.BUS.addListener(event -> {
			if (event.getEntity() instanceof ServerPlayer player) {
				onEaten(player, event.getItem());
			}
		});
		PlayerInteractEvent.RightClickBlock.BUS.addListener(Mushrooms::onUseBlock);
	}

	/** Tiny ones count too, they do all that normal ones do. */
	public static boolean isMushroom(ItemStack stack) {
		ItemStack normal = TinyItem.grow(stack);
		return normal.is(Items.RED_MUSHROOM) || normal.is(Items.BROWN_MUSHROOM);
	}

	private static void onEaten(ServerPlayer player, ItemStack stack) {
		ItemStack normal = TinyItem.grow(stack);
		if (normal.is(Items.RED_MUSHROOM)) {
			Journey.smaller(player);
		} else if (normal.is(Items.BROWN_MUSHROOM) && !Journey.bigger(player)) {
			tellNoRoom(player);
			if (!player.hasInfiniteMaterials()) {
				player.getInventory().placeItemBackInInventory(stack.copyWithCount(1), Prediction.SERVER_ONLY);
			}
		}
	}

	/**
	 * A brown mushroom that would not make you grow stays uneaten. Otherwise it would be a meal that never runs out. So
	 * does a red one where nobody may be any smaller.
	 */
	private static boolean onStartEating(LivingEntityUseItemEvent.Start event) {
		if (!(event.getEntity() instanceof Player player) || !isMushroom(event.getItem()) || Depth.of(player.level()) != null) {
			return false;
		}
		boolean red = TinyItem.grow(event.getItem()).is(Items.RED_MUSHROOM);
		if (red && Limits.canShrink(player)) {
			return false;
		}
		ServerPlayer server = player instanceof ServerPlayer found ? found : null;
		if (red && server != null) {
			server.sendOverlayMessage(Component.translatable("message.shrinkbeyond.smallest"));
		}
		if (red || isWasted(player)) {
			if (server != null) {
				// Their own game may have started chewing anyway, and would never stop.
				Network.sendTo(server, new Network.StopEating());
			}
			return true;
		} else if (server != null && isBiggest(server)) {
			// Leaving the planet has to wait until the growing is over, so this one takes a little longer.
			event.setDuration(Math.max(event.getDuration(), GiantSize.ticksStillGrowing(server) + 2));
		}
		return false;
	}

	/** Whoever went somewhere without room while chewing does not get to swallow it either, nor who is changing size by now. */
	private static void onLastBite(LivingEntityUseItemEvent.Tick event) {
		if (event.getDuration() <= 1 && event.getEntity() instanceof ServerPlayer player && TinyItem.grow(event.getItem()).is(Items.BROWN_MUSHROOM)
			&& Depth.of(player.level()) == null && (Journey.isBusy(player) || isWasted(player))) {
			player.stopUsingItem();
			// Refusing this event would finish it on the spot.
			event.setDuration(2);
			Network.sendTo(player, new Network.StopEating());
		}
	}

	private static boolean isBiggest(Player player) {
		// The player's own game only knows how big they are right now, the server also what they are growing to.
		return (player instanceof ServerPlayer server ? GiantSize.target(server) : GiantSize.scaleOf(player)) >= GiantSize.COLOSSAL * 0.99;
	}

	/** Whether a brown mushroom would do nothing for this player where they are. Tells them when it is for want of room. */
	private static boolean isWasted(Player player) {
		ServerPlayer server = player instanceof ServerPlayer found ? found : null;
		if (TinySize.isTiny(player)) {
			if (server == null || Journey.hasRoomToGrow(server)) {
				return false;
			}
			tellNoRoom(server);
			return true;
		}
		if (server != null && (Orbit.isLeaving(server) || Journey.isBusy(server))) {
			// Already on the way. One more would be wasted.
			return true;
		}
		if (!Limits.canGrow(player)) {
			if (server != null) {
				server.sendOverlayMessage(Component.translatable("message.shrinkbeyond.biggest"));
			}
			return true;
		}
		// Past the last size, and with the biggest one where there is no planet to stand on, there is nothing left to grow into.
		boolean biggest = isBiggest(player);
		return Orbit.isIn(player.level()) || biggest && player.level().dimension() != Level.OVERWORLD
			|| !biggest && GiantSize.roomToGrow(player).isEmpty();
	}

	/** A tiny player can nibble a brown mushroom that is growing in the world, so they are never stuck for good. */
	private static boolean onUseBlock(PlayerInteractEvent.RightClickBlock event) {
		Level level = event.getLevel();
		if (event.getEntity().isSpectator() || !TinySize.isTiny(event.getEntity()) || !level.getBlockState(event.getPos()).is(Blocks.BROWN_MUSHROOM)) {
			return false;
		}
		// While someone is still on the way to another size it would do nothing, and be gone.
		if (event.getEntity() instanceof ServerPlayer player && !Journey.isBusy(player)) {
			if (Journey.bigger(player)) {
				// On someone else's land it stays, but nobody has to stay tiny because of that.
				if (player.mayBuild() && Protection.letsChange(player, event.getPos())) {
					level.removeBlock(event.getPos(), false);
				}
				level.playSound(null, event.getPos(), SoundEvents.GENERIC_EAT, SoundSource.PLAYERS, 1.0F, 1.0F);
			} else {
				tellNoRoom(player);
			}
		}
		event.setCancellationResult(InteractionResult.SUCCESS);
		return true;
	}

	private static void tellNoRoom(Player player) {
		player.sendOverlayMessage(Component.translatable("message.shrinkbeyond.no_room"));
	}
}
