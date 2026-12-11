package shrinkbeyond.play;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;

/**
 * A composter made of a single pixel. It takes tiny plants and gives tiny bone meal. What it keeps is only how long
 * a full one still takes to be ready.
 */
final class LittleComposter implements LittleStation {
	private static final int FULL = 7;
	private static final int READY = 8;
	private static final int SETTLING = 20;

	private int waited;

	@Override
	public Block block() {
		return Blocks.COMPOSTER;
	}

	@Override
	public BlockState tick(ServerLevel level, PixelRegion pixel, BlockState state) {
		if (state.getValue(ComposterBlock.LEVEL) != FULL) {
			this.waited = 0;
			return state;
		}
		if (++this.waited < SETTLING) {
			return state;
		}
		this.waited = 0;
		play(level, pixel, SoundEvents.COMPOSTER_READY);
		return state.setValue(ComposterBlock.LEVEL, READY);
	}

	@Override
	public CompoundTag save(HolderLookup.Provider registries) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("waited", this.waited);
		return tag;
	}

	@Override
	public void load(CompoundTag tag, HolderLookup.Provider registries) {
		this.waited = tag.getInt("waited");
	}

	static boolean takes(ItemStack stack) {
		return ComposterBlock.COMPOSTABLES.containsKey(TinyItem.grow(stack).getItem());
	}

	/** Puts one of these in, which fills it a step more or is simply gone, as with a big one. */
	static void fill(ServerLevel level, PixelRegion pixel, BlockState state, ItemStack stack) {
		int filled = state.getValue(ComposterBlock.LEVEL);
		if (filled < FULL) {
			float chance = ComposterBlock.COMPOSTABLES.getFloat(TinyItem.grow(stack).getItem());
			// Something always sticks in an empty one.
			boolean more = filled == 0 && chance > 0.0F || level.random.nextDouble() < chance;
			play(level, pixel, more ? SoundEvents.COMPOSTER_FILL_SUCCESS : SoundEvents.COMPOSTER_FILL);
			if (more) {
				set(level, pixel, state.setValue(ComposterBlock.LEVEL, filled + 1));
				filled++;
			}
		}
		// A full one starts to settle.
		if (filled == FULL && level.getBlockEntity(pixel.pos()) instanceof PixelBlockEntity pixels) {
			pixels.stations().at(pixel.corner(), state);
		}
	}

	/** Takes the bone meal out, which falls out on top. */
	static void harvest(ServerLevel level, PixelRegion pixel, BlockState state) {
		set(level, pixel, state.setValue(ComposterBlock.LEVEL, 0));
		play(level, pixel, SoundEvents.COMPOSTER_EMPTY);
		BlockPos top = pixel.first().above();
		PixelRegion above = new PixelRegion(PixelLevel.blockOf(top), PixelGrid.index(top.getX() & 15, top.getY() & 15, top.getZ() & 15), 1);
		TinyDrops.scatter(level, above, List.of(TinyItem.shrink(new ItemStack(Items.BONE_MEAL))));
	}

	private static void set(Level level, PixelRegion pixel, BlockState state) {
		PixelLevel pixels = new PixelLevel(level);
		pixels.set(pixel.first(), Pixel.built(state));
		pixels.updateNeighbours();
		pixels.write();
	}

	private static void play(Level level, PixelRegion pixel, SoundEvent sound) {
		Vec3 at = pixel.box().getCenter();
		level.playSound(null, at.x, at.y, at.z, sound, SoundSource.BLOCKS, 0.3F, 1.6F);
	}

	/** What a little hopper finds here: room for plants on top, or the bone meal at the bottom. */
	static WorldlyContainer forHoppers(ServerLevel level, PixelRegion pixel, BlockState state) {
		return new Opening(level, pixel, state);
	}

	static final class Opening extends SimpleContainer implements WorldlyContainer {
		private static final int[] SLOT = {0};

		private final ServerLevel level;
		private final PixelRegion pixel;
		private final BlockState state;

		private Opening(ServerLevel level, PixelRegion pixel, BlockState state) {
			super(1);
			this.level = level;
			this.pixel = pixel;
			this.state = state;
			if (state.getValue(ComposterBlock.LEVEL) == READY) {
				this.getItems().set(0, TinyItem.shrink(new ItemStack(Items.BONE_MEAL)));
			}
		}

		/** What a comparator reads from this composter. */
		int fullness() {
			return this.state.getValue(ComposterBlock.LEVEL);
		}

		@Override
		public void setItem(int slot, ItemStack stack) {
			if (!stack.isEmpty()) {
				fill(this.level, this.pixel, this.state, stack);
			}
		}

		@Override
		public ItemStack removeItem(int slot, int count) {
			ItemStack taken = super.removeItem(slot, count);
			if (!taken.isEmpty()) {
				set(this.level, this.pixel, this.state.setValue(ComposterBlock.LEVEL, 0));
				play(this.level, this.pixel, SoundEvents.COMPOSTER_EMPTY);
			}
			return taken;
		}

		@Override
		public int[] getSlotsForFace(Direction face) {
			return SLOT;
		}

		@Override
		public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction face) {
			return face == Direction.UP && this.state.getValue(ComposterBlock.LEVEL) < FULL && TinyItem.isTiny(stack) && takes(stack);
		}

		@Override
		public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction face) {
			return face == Direction.DOWN && this.state.getValue(ComposterBlock.LEVEL) == READY;
		}
	}
}
