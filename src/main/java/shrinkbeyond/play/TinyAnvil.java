package shrinkbeyond.play;

import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.size.TinyVoices;

/** An anvil made of a single pixel. It mends and names things, and wears out like a big one. */
final class TinyAnvil extends AnvilMenu {
	/** The chance a big anvil has to show wear after each use. */
	private static final float WEAR = 0.12F;

	private final PixelRegion pixel;

	private TinyAnvil(int id, Inventory inventory, PixelRegion pixel) {
		// With a real place the game would look for a big anvil there.
		super(id, inventory, ContainerLevelAccess.NULL);
		this.pixel = pixel;
	}

	static void open(Player player, PixelRegion pixel) {
		player.openMenu(new SimpleMenuProvider((id, inventory, opener) -> new TinyAnvil(id, inventory, pixel), Component.translatable("container.repair")));
	}

	@Override
	public boolean stillValid(Player player) {
		PixelGrid grid = Pixels.read(player.level(), this.pixel.pos());
		return grid != null && grid.get(this.pixel.corner()).is(BlockTags.ANVIL) && PixelActions.canReach(player, this.pixel);
	}

	@Override
	protected void onTake(Player player, ItemStack stack) {
		super.onTake(player, stack);
		if (player.level().isClientSide()) {
			return;
		}
		PixelLevel pixels = new PixelLevel(player.level());
		BlockState anvil = pixels.pixel(this.pixel.first()).state();
		boolean broke = false;
		if (anvil.is(BlockTags.ANVIL) && !player.hasInfiniteMaterials() && player.getRandom().nextFloat() < WEAR) {
			BlockState worn = AnvilBlock.damage(anvil);
			pixels.set(this.pixel.first(), worn == null ? Pixel.AIR : Pixel.built(worn));
			// It holds on when something on somebody else's land stands on it.
			broke = Support.use(player.level(), pixels, player) && worn == null;
		}
		Vec3 at = this.pixel.box().getCenter();
		TinyVoices.little(
			player.level(), null, at, broke ? SoundEvents.ANVIL_DESTROY : SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 1.0F, player.getRandom().nextFloat() * 0.1F + 0.9F
		);
	}

	@Override
	public void removed(Player player) {
		super.removed(player);
		// What was left in it goes back, which the game only does for an anvil with a place.
		this.clearContainer(player, this.inputSlots);
	}
}
