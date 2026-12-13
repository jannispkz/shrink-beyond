package shrinkbeyond.play;

import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.little.TinyHands;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.size.TinyVoices;

/** Tiny things used on a little campfire, composter, cauldron, lodestone, banner or respawn anchor. */
public final class LittleUses {
	private LittleUses() {
	}

	/** Uses what is held on the pixel that is clicked, or returns null when that does nothing here. */
	@Nullable
	public static ItemInteractionResult use(ItemStack held, Player player, InteractionHand hand, BlockHitResult hit) {
		PixelRegion region = PixelRegion.lookedAt(hit, 1);
		if (held.isEmpty() || !TinyItem.isTiny(held) && !player.hasInfiniteMaterials() || !PixelActions.canWorkOn(player, region)) {
			return null;
		}
		Pixel pixel = new PixelLevel(player.level()).pixel(region.first());
		if (!pixel.isBuilt()) {
			return null;
		}
		BlockState state = pixel.state();
		Item item = TinyItem.grow(held).getItem();
		if (state.is(Blocks.LODESTONE) && item == Items.COMPASS) {
			if (!player.level().isClientSide) {
				TinyHands.bind(player, held, region.pos());
			}
			return ItemInteractionResult.sidedSuccess(player.level().isClientSide);
		}
		if (state.getBlock() instanceof AbstractBannerBlock && item == Items.FILLED_MAP) {
			return mark(held, player, region);
		}
		if (state.is(Blocks.RESPAWN_ANCHOR)) {
			return LittleAnchors.charge(held, player, region, state);
		}
		if (state.is(Blocks.CAKE) && state.getValue(CakeBlock.BITES) == 0 && Block.byItem(item) instanceof CandleBlock candle) {
			return decorate(held, player, region, candle);
		}
		if (state.getBlock() instanceof CampfireBlock) {
			return cook(held, player, region, state);
		}
		if (state.is(Blocks.COMPOSTER)) {
			return compost(held, player, region, state);
		}
		return state.getBlock() instanceof AbstractCauldronBlock ? cauldron(held, player, hand, region, state) : null;
	}

	/** Whether there is a little lodestone in this block of pixels, or most of a big one that was dug into. */
	public static boolean hasLodestone(Level level, BlockPos pos) {
		PixelGrid grid = Pixels.read(level, pos);
		return grid != null && (grid.isDugLodestone()
			|| IntStream.range(0, PixelGrid.VOLUME).anyMatch(i -> grid.pixel(i).isBuilt() && grid.get(i).is(Blocks.LODESTONE)));
	}

	/** A little banner shows up on a map like a big one, see MapBannerMixin. */
	private static ItemInteractionResult mark(ItemStack held, Player player, PixelRegion region) {
		Level level = player.level();
		if (!level.isClientSide) {
			MapItemSavedData map = MapItem.getSavedData(held, level);
			if (map != null && !map.toggleBanner(level, region.pos())) {
				return ItemInteractionResult.FAIL;
			}
		}
		return ItemInteractionResult.sidedSuccess(level.isClientSide);
	}

	private static ItemInteractionResult decorate(ItemStack held, Player player, PixelRegion region, CandleBlock candle) {
		Level level = player.level();
		if (!level.isClientSide) {
			PixelLevel pixels = new PixelLevel(level);
			pixels.set(region.first(), Pixel.built(CandleCakeBlock.byCandle(candle)));
			if (!pixels.write()) {
				return ItemInteractionResult.CONSUME;
			}
			held.consume(1, player);
			Vec3 at = region.box().getCenter();
			TinyVoices.little(level, null, at, SoundEvents.CAKE_ADD_CANDLE, SoundSource.BLOCKS, 1.0F, 1.0F);
		}
		return ItemInteractionResult.sidedSuccess(level.isClientSide);
	}

	@Nullable
	private static ItemInteractionResult cook(ItemStack held, Player player, PixelRegion region, BlockState state) {
		Level level = player.level();
		if (!LittleCampfire.cooks(level, held)) {
			return null;
		}
		if (level instanceof ServerLevel server && level.getBlockEntity(region.pos()) instanceof PixelBlockEntity pixels
			&& pixels.stations().at(region.corner(), state) instanceof LittleCampfire campfire && campfire.lay(server, region, TinyItem.shrink(held.copy()))) {
			held.consume(1, player);
			return ItemInteractionResult.SUCCESS;
		}
		return ItemInteractionResult.CONSUME;
	}

	@Nullable
	private static ItemInteractionResult compost(ItemStack held, Player player, PixelRegion region, BlockState state) {
		// A ready one is emptied first, whatever you hold.
		if (state.getValue(ComposterBlock.LEVEL) == ComposterBlock.READY || !LittleComposter.takes(held)) {
			return null;
		}
		if (player.level() instanceof ServerLevel server) {
			boolean room = state.getValue(ComposterBlock.LEVEL) < ComposterBlock.READY - 1;
			if (room && !LittleComposter.canBe(server, region, state, state.getValue(ComposterBlock.LEVEL) + 1)) {
				return ItemInteractionResult.CONSUME;
			}
			LittleComposter.fill(server, region, state, held);
			if (room) {
				held.consume(1, player);
			}
		}
		return ItemInteractionResult.sidedSuccess(player.level().isClientSide);
	}

	/** Buckets and bottles in and out, and dye and patterns washed off, as with a big cauldron. */
	@Nullable
	private static ItemInteractionResult cauldron(ItemStack held, Player player, InteractionHand hand, PixelRegion region, BlockState state) {
		ItemStack normal = TinyItem.grow(held);
		Item item = normal.getItem();
		boolean water = state.is(Blocks.WATER_CAULDRON);
		boolean waterBottle = item == Items.POTION && normal.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).is(Potions.WATER);
		boolean full = state.hasProperty(LayeredCauldronBlock.LEVEL) && state.getValue(LayeredCauldronBlock.LEVEL) == LayeredCauldronBlock.MAX_FILL_LEVEL;

		BlockState after;
		ItemStack back;
		SoundEvent sound = null;
		// Of a stack of banners only one is washed.
		boolean keepsTheRest = false;
		BannerPatternLayers patterns = normal.getOrDefault(DataComponents.BANNER_PATTERNS, BannerPatternLayers.EMPTY);
		if (item == Items.WATER_BUCKET) {
			after = filled(Blocks.WATER_CAULDRON.defaultBlockState());
			back = new ItemStack(Items.BUCKET);
			sound = SoundEvents.BUCKET_EMPTY;
		} else if (item == Items.LAVA_BUCKET) {
			after = Blocks.LAVA_CAULDRON.defaultBlockState();
			back = new ItemStack(Items.BUCKET);
			sound = SoundEvents.BUCKET_EMPTY_LAVA;
		} else if (item == Items.POWDER_SNOW_BUCKET) {
			after = filled(Blocks.POWDER_SNOW_CAULDRON.defaultBlockState());
			back = new ItemStack(Items.BUCKET);
			sound = SoundEvents.BUCKET_EMPTY_POWDER_SNOW;
		} else if (item == Items.BUCKET && (water && full || state.is(Blocks.LAVA_CAULDRON) || state.is(Blocks.POWDER_SNOW_CAULDRON) && full)) {
			after = Blocks.CAULDRON.defaultBlockState();
			back = new ItemStack(water ? Items.WATER_BUCKET : full ? Items.POWDER_SNOW_BUCKET : Items.LAVA_BUCKET);
			sound = water ? SoundEvents.BUCKET_FILL : full ? SoundEvents.BUCKET_FILL_POWDER_SNOW : SoundEvents.BUCKET_FILL_LAVA;
		} else if (item == Items.GLASS_BOTTLE && water) {
			after = lowered(state);
			back = PotionContents.createItemStack(Items.POTION, Potions.WATER);
			sound = SoundEvents.BOTTLE_FILL;
		} else if (waterBottle && (state.is(Blocks.CAULDRON) || water && !full)) {
			after = water ? state.cycle(LayeredCauldronBlock.LEVEL) : Blocks.WATER_CAULDRON.defaultBlockState();
			back = new ItemStack(Items.GLASS_BOTTLE);
			sound = SoundEvents.BOTTLE_EMPTY;
		} else if (water && normal.is(ItemTags.DYEABLE) && normal.has(DataComponents.DYED_COLOR)) {
			after = lowered(state);
			back = null;
		} else if (water && item instanceof BannerItem && !patterns.layers().isEmpty()) {
			after = lowered(state);
			back = normal.copyWithCount(1);
			back.set(DataComponents.BANNER_PATTERNS, patterns.removeLast());
			keepsTheRest = true;
		} else if (water && Block.byItem(item) instanceof ShulkerBoxBlock box && box.getColor() != null) {
			after = lowered(state);
			back = normal.transmuteCopy(Blocks.SHULKER_BOX, 1);
		} else {
			return null;
		}

		Level level = player.level();
		if (!level.isClientSide) {
			// Nothing is swapped when there is no room for one more kind of thing in the block.
			PixelLevel pixels = new PixelLevel(level);
			pixels.set(region.first(), Pixel.built(after));
			pixels.updateNeighbours();
			if (!pixels.write()) {
				return ItemInteractionResult.CONSUME;
			}
			if (back == null) {
				held.remove(DataComponents.DYED_COLOR);
			} else {
				player.setItemInHand(hand, ItemUtils.createFilledResult(held, player, TinyItem.shrink(back), !keepsTheRest));
			}
			if (sound != null) {
				Vec3 at = region.box().getCenter();
				TinyVoices.little(level, null, at, sound, SoundSource.BLOCKS, 1.0F, 1.0F);
			}
		}
		return ItemInteractionResult.sidedSuccess(level.isClientSide);
	}

	private static BlockState filled(BlockState cauldron) {
		return cauldron.setValue(LayeredCauldronBlock.LEVEL, LayeredCauldronBlock.MAX_FILL_LEVEL);
	}

	private static BlockState lowered(BlockState water) {
		int left = water.getValue(LayeredCauldronBlock.LEVEL) - 1;
		return left == 0 ? Blocks.CAULDRON.defaultBlockState() : water.setValue(LayeredCauldronBlock.LEVEL, left);
	}
}
