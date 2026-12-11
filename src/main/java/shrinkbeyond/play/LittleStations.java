package shrinkbeyond.play;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.ItemCombinerMenuSlotDefinition;
import net.minecraft.world.inventory.MenuConstructor;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelRegion;

/** The little stations with a screen of their own, other than the furnaces and the anvil. */
public final class LittleStations {
	private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, ShrinkBeyond.ID);
	/** The normal smithing screen, but its slots take tiny things. */
	public static final RegistryObject<MenuType<SmithingMenu>> SMITHING_MENU = MENUS.register(
		"tiny_smithing", () -> IForgeMenuType.create((id, inventory, data) -> new Smithing(id, inventory, ContainerLevelAccess.NULL, null))
	);

	/** The normal stonecutter screen, with one more cut: into tiny ones. */
	public static final RegistryObject<MenuType<StonecutterMenu>> STONECUTTER_MENU = MENUS.register(
		"tiny_stonecutter", () -> IForgeMenuType.create((id, inventory, data) -> new LittleStonecutter(id, inventory, ContainerLevelAccess.NULL, null))
	);

	/** The normal enchanting screen, but its slots take tiny things. */
	public static final RegistryObject<MenuType<EnchantmentMenu>> ENCHANTING_MENU = MENUS.register(
		"tiny_enchanting", () -> IForgeMenuType.create((id, inventory, data) -> new TinyEnchanting(id, inventory, ContainerLevelAccess.NULL, null))
	);

	/** The normal brewing screen, but its slots take tiny things. */
	public static final RegistryObject<MenuType<BrewingStandMenu>> BREWING_MENU = MENUS.register(
		"tiny_brewing_stand", () -> IForgeMenuType.create((id, inventory, data) -> new TinyBrewing.Menu(id, inventory))
	);

	private LittleStations() {
	}

	public static void register(IEventBus bus) {
		MENUS.register(bus);
		MinecraftForge.EVENT_BUS.addListener(TinyEnchanting::offer);
	}

	/** Opens the little station that is clicked, and says whether it is one of these. */
	static boolean use(Player player, PixelRegion pixel, BlockState state) {
		if (state.is(Blocks.COMPOSTER) && state.getValue(ComposterBlock.LEVEL) == ComposterBlock.READY) {
			if (player.level() instanceof ServerLevel server) {
				LittleComposter.harvest(server, pixel, state);
			}
			return true;
		}
		if (state.is(Blocks.BREWING_STAND)) {
			if (player.level().getBlockEntity(pixel.pos()) instanceof PixelBlockEntity pixels && !player.level().isClientSide
				&& pixels.stations().at(pixel.corner(), state) instanceof TinyBrewing brewing) {
				brewing.open(player, pixel);
			}
			return true;
		}
		ContainerLevelAccess access = ContainerLevelAccess.create(player.level(), pixel.pos());
		MenuConstructor menu;
		String title;
		if (state.is(Blocks.GRINDSTONE)) {
			title = "container.grindstone_title";
			menu = (id, inventory, opener) -> new GrindstoneMenu(id, inventory, access) {
				@Override
				public boolean stillValid(Player user) {
					return TinyFurnace.isStillThere(user, Blocks.GRINDSTONE, pixel);
				}
			};
		} else if (state.is(Blocks.STONECUTTER)) {
			title = "container.stonecutter";
			menu = (id, inventory, opener) -> new LittleStonecutter(id, inventory, access, pixel);
		} else if (state.is(Blocks.ENCHANTING_TABLE)) {
			title = "container.enchant";
			menu = (id, inventory, opener) -> new TinyEnchanting(id, inventory, access, pixel);
		} else if (state.is(Blocks.SMITHING_TABLE)) {
			title = "container.upgrade";
			menu = (id, inventory, opener) -> new Smithing(id, inventory, access, pixel);
		} else {
			return false;
		}
		if (!player.level().isClientSide) {
			player.openMenu(new SimpleMenuProvider(menu, Component.translatable(title)));
		}
		return true;
	}

	/** Upgrades and trims tiny gear with tiny things, and normal gear with normal ones. */
	private static final class Smithing extends SmithingMenu {
		@Nullable
		private final PixelRegion pixel;

		private Smithing(int id, Inventory inventory, ContainerLevelAccess access, @Nullable PixelRegion pixel) {
			super(id, inventory, access);
			this.pixel = pixel;
		}

		@Override
		public MenuType<?> getType() {
			return SMITHING_MENU.get();
		}

		@Override
		protected ItemCombinerMenuSlotDefinition createInputSlotDefinitions() {
			ItemCombinerMenuSlotDefinition normal = super.createInputSlotDefinitions();
			ItemCombinerMenuSlotDefinition.Builder either = ItemCombinerMenuSlotDefinition.create();
			for (ItemCombinerMenuSlotDefinition.SlotDefinition slot : normal.getSlots()) {
				either.withSlot(slot.slotIndex(), slot.x(), slot.y(), stack -> slot.mayPlace().test(TinyItem.grow(stack)));
			}
			ItemCombinerMenuSlotDefinition.SlotDefinition result = normal.getResultSlot();
			return either.withResultSlot(result.slotIndex(), result.x(), result.y()).build();
		}

		@Override
		public boolean canMoveIntoInputSlots(ItemStack stack) {
			return super.canMoveIntoInputSlots(TinyItem.grow(stack));
		}

		@Override
		public int getSlotToQuickMoveTo(ItemStack stack) {
			return super.getSlotToQuickMoveTo(TinyItem.grow(stack));
		}

		@Override
		public void createResult() {
			ItemStack template = this.inputSlots.getItem(TEMPLATE_SLOT);
			ItemStack base = this.inputSlots.getItem(BASE_SLOT);
			ItemStack addition = this.inputSlots.getItem(ADDITIONAL_SLOT);
			boolean tiny = TinyItem.isTiny(base);
			ItemStack result = ItemStack.EMPTY;
			// It all has to be of one size.
			if (TinyItem.isTiny(template) == tiny && TinyItem.isTiny(addition) == tiny) {
				SmithingRecipeInput input = new SmithingRecipeInput(TinyItem.grow(template), TinyItem.grow(base), TinyItem.grow(addition));
				var recipe = this.player.level().getRecipeManager().getRecipeFor(RecipeType.SMITHING, input, this.player.level());
				if (recipe.isPresent()) {
					result = recipe.get().value().assemble(input, this.player.level().registryAccess());
					this.resultSlots.setRecipeUsed(recipe.get());
				}
			}
			this.resultSlots.setItem(0, tiny ? TinyItem.shrink(result) : result);
		}

		@Override
		protected boolean mayPickup(Player user, boolean hasResult) {
			return hasResult;
		}

		@Override
		public boolean stillValid(Player user) {
			return TinyFurnace.isStillThere(user, Blocks.SMITHING_TABLE, this.pixel);
		}
	}
}
