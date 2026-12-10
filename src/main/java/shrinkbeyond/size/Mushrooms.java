package shrinkbeyond.size;

import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import shrinkbeyond.depth.Depth;
import shrinkbeyond.depth.Journey;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.giant.Orbit;
import shrinkbeyond.net.Network;
import shrinkbeyond.play.TinyItem;

/** Red mushrooms make you one size smaller, brown mushrooms one size bigger, from a speck all the way to a giant. */
public final class Mushrooms {
	private static final FoodProperties FOOD = new FoodProperties.Builder().nutrition(1).saturationModifier(0.1F).alwaysEdible().build();

	private Mushrooms() {
	}

	public static void register() {
		MinecraftForge.EVENT_BUS.addListener(Mushrooms::onStartEating);
		MinecraftForge.EVENT_BUS.addListener((LivingEntityUseItemEvent.Finish event) -> {
			if (event.getEntity() instanceof ServerPlayer player) {
				onEaten(player, event.getItem());
			}
		});
		MinecraftForge.EVENT_BUS.addListener(Mushrooms::onUseBlock);
	}

	/** The usual data of a mushroom item, plus what makes it edible. */
	public static DataComponentMap asFood(DataComponentMap components) {
		return DataComponentMap.composite(components, DataComponentMap.builder().set(DataComponents.FOOD, FOOD).build());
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
				player.getInventory().placeItemBackInInventory(stack.copyWithCount(1));
			}
		}
	}

	/** A brown mushroom that would not make you grow stays uneaten. Otherwise it would be a meal that never runs out. */
	private static void onStartEating(LivingEntityUseItemEvent.Start event) {
		if (!(event.getEntity() instanceof Player player) || !event.getItem().is(Items.BROWN_MUSHROOM)
			|| Depth.of(player.level()) != null || TinySize.isTiny(player)) {
			return;
		}
		ServerPlayer server = player instanceof ServerPlayer found ? found : null;
		// The player's own game only knows how big they are right now, the server also what they are growing to.
		boolean biggest = (server == null ? GiantSize.scaleOf(player) : GiantSize.target(server)) >= GiantSize.COLOSSAL * 0.99;
		if (server != null && (Orbit.isLeaving(server) || Journey.isBusy(server))) {
			// Already on the way. One more mushroom would be wasted.
			event.setCanceled(true);
		} else if (Orbit.isIn(player.level()) || biggest && player.level().dimension() != Level.OVERWORLD) {
			// Past the last size, and with the biggest one where there is no planet to stand on, there is nothing left to grow into.
			event.setCanceled(true);
		} else if (!biggest && GiantSize.roomToGrow(player).isEmpty()) {
			event.setCanceled(true);
		}

		if (server == null) {
			return;
		}
		if (event.isCanceled()) {
			// Their own game may have started chewing anyway, and would never stop.
			Network.sendTo(server, new Network.StopEating());
		} else if (biggest) {
			// Leaving the planet has to wait until the growing is over, so this one takes a little longer.
			event.setDuration(Math.max(event.getDuration(), GiantSize.ticksStillGrowing(server) + 2));
		}
	}

	/** A tiny player can nibble a brown mushroom that is growing in the world, so they are never stuck for good. */
	private static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
		Level level = event.getLevel();
		if (event.getEntity().isSpectator() || !TinySize.isTiny(event.getEntity()) || !level.getBlockState(event.getPos()).is(Blocks.BROWN_MUSHROOM)) {
			return;
		}
		if (event.getEntity() instanceof ServerPlayer player) {
			if (Journey.bigger(player)) {
				level.removeBlock(event.getPos(), false);
				level.playSound(null, event.getPos(), SoundEvents.GENERIC_EAT, SoundSource.PLAYERS, 1.0F, 1.0F);
			} else {
				tellNoRoom(player);
			}
		}
		event.setCanceled(true);
		event.setCancellationResult(InteractionResult.SUCCESS);
	}

	private static void tellNoRoom(Player player) {
		player.displayClientMessage(Component.translatable("message.shrinkbeyond.no_room"), true);
	}
}
