package shrinkbeyond.interact;

import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinyAnimals;

/**
 * Tiny food is a proper meal for a tiny animal: they follow it, and it feeds, breeds, tames and heals them as the
 * normal one does a big one. Big animals only know the normal one, so they take no notice of it.
 */
public final class TinyFood {
	private TinyFood() {
	}

	static void register() {
		PlayerInteractEvent.EntityInteractSpecific.BUS.addListener(event -> {
			Player player = event.getEntity();
			ItemStack held = player.getItemInHand(event.getHand());
			Entity target = event.getTarget();
			if (!player.isSpectator() && TinyItem.isTiny(held) && TinyAnimals.is(target)
				&& (target instanceof Animal animal && isFor(animal, TinyItem.grow(held))
					// And a tiny ingot mends a little iron golem.
					|| target instanceof IronGolem && TinyItem.grow(held).is(Items.IRON_INGOT))) {
				event.setCancellationResult(give(player, event.getHand(), target, event.getLocalPos()));
				return true;
			}
			return false;
		});
	}

	/** What an animal sees in a hand: to a tiny one, tiny food is the real thing. */
	public static ItemStack seenBy(Entity animal, ItemStack held) {
		return TinyItem.isTiny(held) && TinyAnimals.is(animal) ? TinyItem.grow(held) : held;
	}

	private static boolean isFor(Animal animal, ItemStack food) {
		return animal.isFood(food)
			// What tames these is not what they breed on.
			|| animal instanceof Wolf && food.is(Items.BONE)
			|| animal instanceof Parrot && (food.is(ItemTags.PARROT_FOOD) || food.is(ItemTags.PARROT_POISONOUS_FOOD));
	}

	/** Lets the game do all of it with the normal food, and what is left is tiny again. */
	private static InteractionResult give(Player player, InteractionHand hand, Entity animal, Vec3 location) {
		ItemStack tiny = player.getItemInHand(hand);
		ItemStack normal = TinyItem.grow(tiny).copy();
		ItemStack untouched = normal.copy();
		player.setItemInHand(hand, normal);
		InteractionResult result = animal.interact(player, hand, location);
		ItemStack left = player.getItemInHand(hand);
		player.setItemInHand(hand, ItemStack.matches(left, untouched) ? tiny : TinyItem.shrink(left));
		return result;
	}
}
