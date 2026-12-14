package shrinkbeyond.play;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** How big a cube of pixels you work with at once: 1, 2, 4 or 8 wide. */
public final class Brush {
	public static final int BIGGEST = 8;

	private static final Map<UUID, Integer> ON_SERVER = new HashMap<>();
	private static int onClient = 1;

	private Brush() {
	}

	public static int of(Player player) {
		return player.level().isClientSide() ? onClient : ON_SERVER.getOrDefault(player.getUUID(), 1);
	}

	public static void set(Player player, int size) {
		if (player.level().isClientSide()) {
			onClient = size;
		} else if (size == 1 || size == 2 || size == 4 || size == BIGGEST) {
			ON_SERVER.put(player.getUUID(), size);
		}
	}

	/** Everyone starts with single pixels when they join. */
	public static void forget(Player player) {
		ON_SERVER.remove(player.getUUID());
	}

	public static void forgetOnClient() {
		onClient = 1;
	}

	public static int next(int size) {
		return size >= BIGGEST ? 1 : size * 2;
	}

	/** Better tools can dig bigger pieces. */
	public static int digLimit(Player player) {
		if (player.hasInfiniteMaterials()) {
			return BIGGEST;
		}
		return digLimit(TinyItem.grow(player.getMainHandItem()));
	}

	/** Like diamond, like iron, or any less than that, by what the tool is too soft for. */
	private static int digLimit(ItemStack held) {
		Tool tool = held.get(DataComponents.TOOL);
		if (tool == null) {
			return 1;
		}
		if (held.is(ItemTags.SWORDS)) {
			// Those dig nothing in particular, but they are as hard as they hit.
			double damage = held.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).compute(Attributes.ATTACK_DAMAGE, 0.0, EquipmentSlot.MAINHAND);
			return damage >= 6.0 ? 8 : damage >= 5.0 ? 4 : 2;
		}
		// Shears and the like are no tools of a kind.
		if (tool.rules().stream().noneMatch(rule -> rule.correctForDrops().isPresent() && !rule.correctForDrops().get())) {
			return 1;
		}
		return !isTooSoft(tool, Blocks.OBSIDIAN) ? 8 : !isTooSoft(tool, Blocks.DIAMOND_ORE) ? 4 : 2;
	}

	private static boolean isTooSoft(Tool tool, Block block) {
		return tool.rules().stream().anyMatch(rule -> rule.correctForDrops().isPresent() && !rule.correctForDrops().get()
			&& block.defaultBlockState().is(rule.blocks()));
	}

	public static int forDigging(Player player) {
		return Math.min(of(player), digLimit(player));
	}

	/**
	 * One pixel takes as long as a whole block does at normal size. Bigger pieces take longer, but always less time than
	 * digging the same pixels one by one.
	 */
	static float speed(int size) {
		return switch (size) {
			case 1 -> 1.0F;
			case 2 -> 0.625F;
			case 4 -> 0.375F;
			default -> 0.1875F;
		};
	}
}
