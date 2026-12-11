package shrinkbeyond.play;

import com.mojang.datafixers.util.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EnchantingTableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.enchanting.EnchantmentLevelSetEvent;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;

/**
 * An enchanting table made of a single pixel. Little bookshelves around it count the way big ones do around a big one,
 * and tiny things are enchanted with tiny lapis.
 */
final class TinyEnchanting extends EnchantmentMenu {
	private static final int ITEM = 0;
	private static final int LAPIS = 1;
	/** The table that is working out what it offers right now, as the game only looks for bookshelves a block away. */
	@Nullable
	private static TinyEnchanting asking;

	@Nullable
	private final PixelRegion pixel;
	/** Set while the tiny thing in it is passed off as a normal one. */
	private boolean busy;

	TinyEnchanting(int id, Inventory inventory, ContainerLevelAccess access, @Nullable PixelRegion pixel) {
		super(id, inventory, access);
		this.pixel = pixel;
		Slot old = this.slots.get(LAPIS);
		Slot lapis = new Slot(old.container, LAPIS, old.x, old.y) {
			@Override
			public boolean mayPlace(ItemStack stack) {
				return isLapis(stack);
			}

			@Override
			public Pair<ResourceLocation, ResourceLocation> getNoItemIcon() {
				return old.getNoItemIcon();
			}
		};
		lapis.index = old.index;
		this.slots.set(LAPIS, lapis);
	}

	/** Called by the game for every offer, with the bookshelves it counted around the whole block. */
	static void offer(EnchantmentLevelSetEvent event) {
		TinyEnchanting table = asking;
		if (table == null) {
			return;
		}
		int bookshelves = bookshelvesAround(event.getLevel(), table.pixel);
		// The same dice as the game rolled, so the offers only differ by the bookshelves.
		RandomSource random = RandomSource.create(table.getEnchantmentSeed());
		int cost = 0;
		for (int row = 0; row <= event.getEnchantRow(); row++) {
			cost = EnchantmentHelper.getEnchantmentCost(random, row, bookshelves, event.getItem());
		}
		event.setEnchantLevel(cost < event.getEnchantRow() + 1 ? 0 : cost);
	}

	/** Counts the way the big table does, with a pixel where it has a block. */
	private static int bookshelvesAround(Level level, PixelRegion table) {
		PixelLevel pixels = new PixelLevel(level);
		BlockPos at = table.first();
		float power = 0;
		for (BlockPos offset : EnchantingTableBlock.BOOKSHELF_OFFSETS) {
			BlockPos shelf = at.offset(offset);
			if (!pixels.pixel(shelf).isBuilt()) {
				continue;
			}
			float bonus = pixels.getBlockState(shelf).getEnchantPowerBonus(pixels, shelf);
			BlockState between = pixels.getBlockState(at.offset(offset.getX() / 2, offset.getY(), offset.getZ() / 2));
			if (bonus != 0 && between.is(BlockTags.ENCHANTMENT_POWER_TRANSMITTER)) {
				power += 1 + bonus;
			}
		}
		return (int) power;
	}

	private static boolean isLapis(ItemStack stack) {
		return TinyItem.grow(stack).is(Tags.Items.ENCHANTING_FUELS);
	}

	/** Tiny things take tiny lapis, and normal things normal lapis. */
	private boolean lapisFits() {
		return TinyItem.isTiny(this.getSlot(ITEM).getItem()) == TinyItem.isTiny(this.getSlot(LAPIS).getItem());
	}

	/** Lets the game work on a normal version of a tiny thing, and shrinks what comes of it. */
	private void asNormal(Runnable work) {
		Container slots = this.getSlot(ITEM).container;
		ItemStack held = slots.getItem(ITEM);
		// Only on the server, as the client shares this with it when you play alone.
		if (this.pixel != null) {
			asking = this;
		}
		boolean tiny = TinyItem.isTiny(held);
		this.busy = true;
		try {
			if (tiny) {
				slots.setItem(ITEM, TinyItem.grow(held));
			}
			work.run();
			if (tiny) {
				slots.setItem(ITEM, TinyItem.shrink(slots.getItem(ITEM)));
			}
		} finally {
			this.busy = false;
			if (this.pixel != null) {
				asking = null;
			}
		}
		this.broadcastChanges();
	}

	@Override
	public void slotsChanged(Container container) {
		if (!this.busy) {
			this.asNormal(() -> super.slotsChanged(container));
		}
	}

	@Override
	public void broadcastChanges() {
		if (!this.busy) {
			super.broadcastChanges();
		}
	}

	@Override
	public boolean clickMenuButton(Player user, int button) {
		if (!user.hasInfiniteMaterials() && !this.lapisFits()) {
			return false;
		}
		boolean[] done = new boolean[1];
		this.asNormal(() -> done[0] = super.clickMenuButton(user, button));
		if (done[0]) {
			this.slotsChanged(this.getSlot(ITEM).container);
		}
		return done[0];
	}

	@Override
	public int getGoldCount() {
		return this.lapisFits() ? super.getGoldCount() : 0;
	}

	@Override
	public ItemStack quickMoveStack(Player user, int index) {
		Slot slot = this.slots.get(index);
		if (index <= LAPIS || !isLapis(slot.getItem())) {
			return super.quickMoveStack(user, index);
		}
		ItemStack stack = slot.getItem();
		ItemStack before = stack.copy();
		if (!this.moveItemStackTo(stack, LAPIS, LAPIS + 1, true)) {
			return ItemStack.EMPTY;
		}
		if (stack.isEmpty()) {
			slot.setByPlayer(ItemStack.EMPTY);
		} else {
			slot.setChanged();
		}
		return before;
	}

	@Override
	public MenuType<?> getType() {
		return LittleStations.ENCHANTING_MENU.get();
	}

	@Override
	public boolean stillValid(Player user) {
		return TinyFurnace.isStillThere(user, Blocks.ENCHANTING_TABLE, this.pixel);
	}
}
