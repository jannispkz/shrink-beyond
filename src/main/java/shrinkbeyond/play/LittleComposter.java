package shrinkbeyond.play;

import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.component.DataComponents;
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
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.size.TinyVoices;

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
	public CompoundTag save(HolderGetter.Provider registries) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("waited", this.waited);
		return tag;
	}

	@Override
	public void load(CompoundTag tag, HolderGetter.Provider registries) {
		this.waited = tag.getIntOr("waited", 0);
	}

	static boolean takes(ItemStack stack) {
		return TinyItem.grow(stack).has(DataComponents.COMPOSTABLE);
	}

	/** Puts one of these in, which fills it a step more or is simply gone, as with a big one. */
	static void fill(ServerLevel level, PixelRegion pixel, BlockState state, ItemStack stack) {
		int filled = state.getValue(ComposterBlock.LEVEL);
		if (filled < FULL) {
			LootContext context = new LootContext.Builder(new LootParams.Builder(level)
				.withParameter(LootContextParams.BLOCK_STATE, state)
				.withParameter(LootContextParams.ORIGIN, pixel.box().getCenter())
				.create(LootContextParamSets.BLOCK_INTERACT)).create(Optional.empty());
			int more = TinyItem.grow(stack).get(DataComponents.COMPOSTABLE).layers().get(context, 0);
			play(level, pixel, more > 0 ? SoundEvents.COMPOSTER_FILL_SUCCESS : SoundEvents.COMPOSTER_FILL);
			if (more > 0) {
				filled = Math.min(filled + more, FULL);
				set(level, pixel, state.setValue(ComposterBlock.LEVEL, filled));
			}
		}
		// A full one starts to settle.
		if (filled == FULL && level.getBlockEntity(pixel.pos()) instanceof PixelBlockEntity pixels) {
			pixels.stations().at(pixel.corner(), state);
		}
	}

	/** Takes the bone meal out, which falls out on top. */
	static void harvest(ServerLevel level, PixelRegion pixel, BlockState state) {
		if (!set(level, pixel, state.setValue(ComposterBlock.LEVEL, 0))) {
			return;
		}
		play(level, pixel, SoundEvents.COMPOSTER_EMPTY);
		BlockPos top = pixel.first().above();
		PixelRegion above = PixelRegion.of(top);
		TinyDrops.scatter(level, above, List.of(TinyItem.shrink(new ItemStack(Items.BONE_MEAL))));
	}

	private static boolean set(Level level, PixelRegion pixel, BlockState state) {
		return changed(level, pixel, state).write();
	}

	/** Whether it can be this full. A block that holds very many different things may have no room for one more. */
	static boolean canBe(Level level, PixelRegion pixel, BlockState state, int filled) {
		return changed(level, pixel, state.setValue(ComposterBlock.LEVEL, filled)).fits();
	}

	private static PixelLevel changed(Level level, PixelRegion pixel, BlockState state) {
		PixelLevel pixels = new PixelLevel(level);
		pixels.set(pixel.first(), Pixel.built(state));
		pixels.updateNeighbours();
		return pixels;
	}

	private static void play(Level level, PixelRegion pixel, SoundEvent sound) {
		Vec3 at = pixel.box().getCenter();
		TinyVoices.little(level, null, at, sound, SoundSource.BLOCKS, 1.0F, 1.0F);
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
		/** Every opening takes one thing, like the one of a big composter: after that the composter is no longer what it was. */
		private boolean used;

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

		/** One at a time, or a whole stack put in at once would count as one. */
		@Override
		public int getMaxStackSize() {
			return 1;
		}

		@Override
		public void setItem(int slot, ItemStack stack) {
			if (!stack.isEmpty() && !this.used) {
				this.used = true;
				fill(this.level, this.pixel, this.state, stack);
			}
		}

		@Override
		public ItemStack removeItem(int slot, int count) {
			if (this.getItem(slot).isEmpty() || !set(this.level, this.pixel, this.state.setValue(ComposterBlock.LEVEL, 0))) {
				return ItemStack.EMPTY;
			}
			play(this.level, this.pixel, SoundEvents.COMPOSTER_EMPTY);
			return super.removeItem(slot, count);
		}

		@Override
		public int[] getSlotsForFace(Direction face) {
			return SLOT;
		}

		@Override
		public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction face) {
			int filled = this.state.getValue(ComposterBlock.LEVEL);
			return !this.used && face == Direction.UP && filled < FULL && TinyItem.isTiny(stack) && takes(stack) && canBe(this.level, this.pixel, this.state, filled + 1);
		}

		@Override
		public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction face) {
			return face == Direction.DOWN && this.state.getValue(ComposterBlock.LEVEL) == READY && canBe(this.level, this.pixel, this.state, 0);
		}
	}
}
