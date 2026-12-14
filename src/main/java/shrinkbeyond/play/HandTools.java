package shrinkbeyond.play;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.BlockTransformer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.HoneycombItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractCandleBlock;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.minecraft.world.level.block.CarvedPumpkinBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ToolActions;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.interact.Fixtures;
import shrinkbeyond.mixin.BeehiveBlockAccessor;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.size.TinyVoices;

/**
 * What tiny players do with the things in their hands besides digging and building, by the rules of the big ones:
 * lighting, putting out, paths, stripping, scraping, waxing, carving and taking from a hive.
 */
final class HandTools {
	private HandTools() {
	}

	/**
	 * Takes from a ripe hive with a tiny bottle or tiny shears. It gives as much as a normal one does, only tiny, or one
	 * hive would be dozens of meals.
	 */
	static boolean harvest(Player player, InteractionHand hand, BlockHitResult hit) {
		Level level = player.level();
		BlockPos pos = hit.getBlockPos();
		BlockState state = level.getBlockState(pos);
		ItemStack held = player.getItemInHand(hand);
		if (!TinyItem.isTiny(held) || !(state.getBlock() instanceof BeehiveBlock hive) || state.getValue(BeehiveBlock.HONEY_LEVEL) < BeehiveBlock.MAX_HONEY_LEVELS) {
			return false;
		}
		boolean bottle = TinyItem.grow(held).is(Items.GLASS_BOTTLE);
		boolean holding = !player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty();
		// Sneaking uses what is in the hand and leaves the block alone, as everywhere.
		if (!bottle && !TinyItem.grow(held).canPerformAction(ToolActions.SHEARS_HARVEST) || player.isSecondaryUseActive() && holding
			|| !PixelActions.canWorkOn(player, PixelRegion.lookedAt(hit, 1))) {
			return false;
		}
		sound(player, hit.getLocation(), bottle ? SoundEvents.BOTTLE_FILL : SoundEvents.BEEHIVE_SHEAR);
		if (!(level instanceof ServerLevel server)) {
			return true;
		}
		if (bottle) {
			player.setItemInHand(hand, ItemUtils.createFilledResult(held, player, TinyItem.shrink(new ItemStack(Items.HONEY_BOTTLE))));
		} else {
			Vec3 out = hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getUnitVec3i()).scale(0.03));
			PixelActions.dropTiny(server, out, new ItemStack(Items.HONEYCOMB, 3));
			held.hurtAndBreak(1, player, hand.asEquipmentSlot());
		}
		// The bees take it as they always do.
		if (CampfireBlock.isSmokeyPos(level, pos)) {
			hive.resetHoneyLevel(level, state, pos);
		} else {
			if (level.getBlockEntity(pos) instanceof BeehiveBlockEntity bees && !bees.isEmpty()) {
				((BeehiveBlockAccessor) hive).shrinkbeyond$angerNearbyBees(level, pos);
			}
			hive.releaseBeesAndResetHoneyLevel(level, state, pos, player, BeehiveBlockEntity.BeeReleaseStatus.EMERGENCY);
		}
		return true;
	}

	/** Digging into a hive upsets who lives there, as breaking one does. Silk touch and smoke keep them calm. */
	static void wakeBees(ServerPlayer player, BlockPos pos) {
		ServerLevel level = player.level();
		BlockState state = level.getBlockState(pos);
		if (player.hasInfiniteMaterials() || !(state.getBlock() instanceof BeehiveBlock hive) || !(level.getBlockEntity(pos) instanceof BeehiveBlockEntity bees)
			|| bees.isEmpty() || CampfireBlock.isSmokeyPos(level, pos) || EnchantmentHelper.hasTag(player.getMainHandItem(), EnchantmentTags.PREVENTS_BEE_SPAWNS_WHEN_MINING)) {
			return;
		}
		((BeehiveBlockAccessor) hive).shrinkbeyond$angerNearbyBees(level, pos);
		bees.emptyAllLivingFromHive(player, state, BeehiveBlockEntity.BeeReleaseStatus.EMERGENCY);
	}

	/** What using this hand on the pixel looked at would do, or null when there is nothing for it to do. */
	@Nullable
	static Runnable work(Player player, InteractionHand hand, BlockHitResult hit) {
		PixelRegion region = PixelRegion.lookedAt(hit, 1);
		PixelLevel pixels = new PixelLevel(player.level());
		Pixel pixel = pixels.pixel(region.first());
		if (player.level().getBlockState(hit.getBlockPos()).getBlock() instanceof CampfireBlock && PixelActions.canWorkOn(player, region)) {
			return bigCampfire(player, hand, hit);
		}
		if (pixel.isAir() || !PixelActions.canWorkOn(player, region)) {
			return null;
		}
		ItemStack held = player.getItemInHand(hand);
		Item item = TinyItem.grow(held).getItem();
		BlockState state = pixel.state();
		if (held.isEmpty()) {
			// An empty hand puts out a candle.
			return hand == InteractionHand.MAIN_HAND && pixel.isBuilt() && state.getBlock() instanceof AbstractCandleBlock && state.getValue(BlockStateProperties.LIT)
				? () -> change(player, region, pixels, state.setValue(BlockStateProperties.LIT, false), SoundEvents.CANDLE_EXTINGUISH)
				: null;
		}
		// A lighter of either size lights what it touches. Only what it would set on fire is a matter of size.
		if (item == Items.FLINT_AND_STEEL || item == Items.FIRE_CHARGE) {
			return pixel.isBuilt() ? light(player, hand, region, pixels, state) : null;
		}
		if (pixel.isBuilt() && state.is(Blocks.CAKE) && TinyItem.blockOf(held) instanceof CandleBlock candle) {
			return addCandle(player, hand, region, pixels, state, candle);
		}
		// Normal sized tools do their normal sized work, but creative players have no tiny ones.
		if (!TinyItem.isTiny(held) && !player.hasInfiniteMaterials()) {
			return null;
		}
		Runnable transforming = transform(player, hand, hit);
		if (transforming != null) {
			return transforming;
		}
		if (TinyItem.grow(held).is(ItemTags.SHOVELS)) {
			return douse(player, hand, hit, region, pixels, state);
		}
		if (item == Items.HONEYCOMB) {
			return HoneycombItem.getWaxed(state).<Runnable>map(waxed -> () -> {
				if (change(player, region, pixels, waxed, SoundEvents.HONEYCOMB_WAX_ON.value())) {
					sparkle(player, region, ParticleTypes.WAX_ON);
					player.getItemInHand(hand).consume(1, player);
				}
			}).orElse(null);
		}
		if (pixel.isBuilt() && state.is(Blocks.PUMPKIN) && held.canPerformAction(ToolActions.SHEARS_CARVE)) {
			return carve(player, hand, hit, region, pixels);
		}
		return null;
	}

	/** Candles, candle cakes and campfires start to burn, and TNT is set off. Fire of its own is something else. */
	@Nullable
	private static Runnable light(Player player, InteractionHand hand, PixelRegion region, PixelLevel pixels, BlockState state) {
		boolean tnt = state.getBlock() instanceof TntBlock;
		if (!tnt && !CampfireBlock.canLight(state) && !CandleBlock.canLight(state) && !CandleCakeBlock.canLight(state)) {
			return null;
		}
		return () -> {
			ItemStack held = player.getItemInHand(hand);
			boolean charge = TinyItem.grow(held).is(Items.FIRE_CHARGE);
			SoundEvent sound = charge ? SoundEvents.FIRECHARGE_USE : SoundEvents.FLINTANDSTEEL_USE;
			if (!tnt) {
				if (!change(player, region, pixels, state.setValue(BlockStateProperties.LIT, true), sound)) {
					return;
				}
			} else {
				sound(player, region.box().getCenter(), sound);
				if (player.level() instanceof ServerLevel level && !Circuits.igniteNow(level, region.pos(), region.corner())) {
					return;
				}
			}
			if (charge) {
				held.consume(1, player);
			} else {
				wear(player, hand);
			}
		};
	}

	@Nullable
	private static Runnable addCandle(Player player, InteractionHand hand, PixelRegion region, PixelLevel pixels, BlockState cake, CandleBlock candle) {
		ItemStack held = player.getItemInHand(hand);
		boolean free = player.hasInfiniteMaterials();
		// Only a whole cake takes a candle, and sneaking puts the candle beside it.
		if (cake.getValue(CakeBlock.BITES) != 0 || player.isSecondaryUseActive() || !free && !TinyInventory.canPay(player, held, 1)) {
			return null;
		}
		return () -> {
			if (change(player, region, pixels, CandleCakeBlock.byCandle(candle), SoundEvents.CAKE_ADD_CANDLE) && !free) {
				TinyInventory.pay(player, held, 1);
			}
		};
	}

	/**
	 * What the tool makes of the block it is used on: paths, farmland, stripped wood and scraped copper. The game's data
	 * says which tool makes what, and it is asked as if the pixel was a block among blocks.
	 */
	@Nullable
	static Runnable transform(Player player, InteractionHand hand, BlockHitResult hit) {
		ItemStack held = player.getItemInHand(hand);
		Holder<BlockTransformer> tool = TinyItem.grow(held).get(DataComponents.BLOCK_TRANSFORMER);
		// Somebody with a shield in the other hand means to hold that up, unless they sneak.
		boolean shielding = hand == InteractionHand.MAIN_HAND && player.getOffhandItem().has(DataComponents.BLOCKS_ATTACKS) && !player.isSecondaryUseActive();
		if (tool == null || shielding) {
			return null;
		}
		PixelRegion region = PixelRegion.lookedAt(hit, 1);
		PixelLevel pixels = new PixelLevel(player.level());
		BlockPos at = region.first();
		for (BlockTransformer.BlockTransformData data : tool.value().transforms()) {
			BlockState result = data.disallowedFaces().contains(hit.getDirection()) ? null
				: data.blockStateProvider().value().getOptionalState(pixels, player.level().getRandom(), at);
			if (result != null) {
				return () -> transform(player, hand, hit, region, pixels, data, result);
			}
		}
		return null;
	}

	private static void transform(
		Player player, InteractionHand hand, BlockHitResult hit, PixelRegion region, PixelLevel pixels, BlockTransformer.BlockTransformData data, BlockState result
	) {
		BlockPos at = region.first();
		BlockState before = pixels.getBlockState(at);
		// Paths and farmland are lower than the ground around them, so each is a little block of its own.
		boolean low = result.is(Blocks.DIRT_PATH) || result.is(Blocks.FARMLAND);
		pixels.set(at, low || pixels.pixel(at).isBuilt() ? Pixel.built(result) : Pixel.natural(result));
		if (!Support.settle(player.level(), pixels, player)) {
			return;
		}
		data.sound().ifPresent(sound -> sound(player, region.box().getCenter(), sound.value()));
		switch (data.particle()) {
			case SCRAPE -> sparkle(player, region, ParticleTypes.SCRAPE);
			case WAX_ON -> sparkle(player, region, ParticleTypes.WAX_ON);
			case WAX_OFF -> sparkle(player, region, ParticleTypes.WAX_OFF);
			default -> {
			}
		}
		ItemStack held = player.getItemInHand(hand);
		if (player.level() instanceof ServerLevel level) {
			data.loot().ifPresent(loot -> Block.dropFromBlockInteractLootTable(
				level, loot, region.pos(), before, null, TinyItem.grow(held), player,
				(server, stack) -> PixelActions.dropTiny(server, region.box().getCenter(), stack)
			));
		}
		if (held.isDamageableItem()) {
			held.hurtAndBreak(data.itemDamagePerUse(), player, hand.asEquipmentSlot());
		} else if (data.consumeOnUse()) {
			held.consume(1, player);
		}
	}

	/** Someone tiny lights a campfire of the normal size and puts it out like everybody else. */
	@Nullable
	private static Runnable bigCampfire(Player player, InteractionHand hand, BlockHitResult hit) {
		Level level = player.level();
		BlockPos pos = hit.getBlockPos();
		BlockState state = level.getBlockState(pos);
		ItemStack held = player.getItemInHand(hand);
		boolean charge = TinyItem.grow(held).is(Items.FIRE_CHARGE);
		if ((charge || TinyItem.grow(held).is(Items.FLINT_AND_STEEL)) && CampfireBlock.canLight(state) && !Fixtures.isDead(level, pos, state)) {
			return () -> {
				sound(player, hit.getLocation(), charge ? SoundEvents.FIRECHARGE_USE : SoundEvents.FLINTANDSTEEL_USE);
				level.setBlock(pos, state.setValue(CampfireBlock.LIT, true), Block.UPDATE_ALL_IMMEDIATE);
				level.gameEvent(player, GameEvent.BLOCK_CHANGE, pos);
				if (charge) {
					held.consume(1, player);
				} else {
					wear(player, hand);
				}
			};
		}
		if (TinyItem.isTiny(held) && TinyItem.grow(held).is(ItemTags.SHOVELS) && hit.getDirection() != Direction.DOWN && state.getValue(CampfireBlock.LIT)) {
			return () -> {
				if (!level.isClientSide()) {
					level.levelEvent(null, LevelEvent.SOUND_EXTINGUISH_FIRE, pos, 0);
				}
				CampfireBlock.douse(player, level, pos, state);
				level.setBlock(pos, state.setValue(CampfireBlock.LIT, false), Block.UPDATE_ALL_IMMEDIATE);
				wear(player, hand);
			};
		}
		return null;
	}

	/** A shovel puts out a campfire. */
	@Nullable
	private static Runnable douse(
		Player player, InteractionHand hand, BlockHitResult hit, PixelRegion region, PixelLevel pixels, BlockState state
	) {
		if (hit.getDirection() != Direction.DOWN && pixels.pixel(region.first()).isBuilt() && state.getBlock() instanceof CampfireBlock
			&& state.getValue(CampfireBlock.LIT)) {
			return () -> {
				if (change(player, region, pixels, state.setValue(CampfireBlock.LIT, false), SoundEvents.FIRE_EXTINGUISH)) {
					wear(player, hand);
				}
			};
		}
		return null;
	}


	private static Runnable carve(Player player, InteractionHand hand, BlockHitResult hit, PixelRegion region, PixelLevel pixels) {
		Direction face = hit.getDirection().getAxis().isVertical() ? player.getDirection().getOpposite() : hit.getDirection();
		return () -> {
			BlockState carved = Blocks.CARVED_PUMPKIN.defaultBlockState().setValue(CarvedPumpkinBlock.FACING, face);
			if (!change(player, region, pixels, carved, SoundEvents.PUMPKIN_CARVE)) {
				return;
			}
			if (player.level() instanceof ServerLevel level) {
				Vec3 out = region.box().getCenter().add(Vec3.atLowerCornerOf(face.getUnitVec3i()).scale(0.65 / 16));
				PixelActions.dropTiny(level, out, new ItemStack(Items.PUMPKIN_SEEDS, 4));
				// Carving the head of one wakes it too.
				LittleGolems.build(level, region.first(), player);
			}
			wear(player, hand);
		};
	}

	/** Turns one pixel into something else, which stays a piece of a block or a little block as it was. */
	private static boolean change(Player player, PixelRegion region, PixelLevel pixels, BlockState state, SoundEvent sound) {
		boolean built = pixels.pixel(region.first()).isBuilt();
		pixels.set(region.first(), built ? Pixel.built(state) : Pixel.natural(state));
		if (!Support.settle(player.level(), pixels, player)) {
			return false;
		}
		sound(player, region.box().getCenter(), sound);
		return true;
	}

	private static void wear(Player player, InteractionHand hand) {
		player.getItemInHand(hand).hurtAndBreak(1, player, hand.asEquipmentSlot());
	}

	private static void sound(Player player, Vec3 at, SoundEvent sound) {
		TinyVoices.little(player.level(), player, at, sound, SoundSource.BLOCKS, 1.0F, 1.0F);
	}

	private static void sparkle(Player player, PixelRegion region, ParticleOptions particle) {
		if (player.level() instanceof ServerLevel level) {
			Vec3 middle = region.box().getCenter();
			level.sendParticles(particle, middle.x, middle.y, middle.z, 3, 0.03, 0.03, 0.03, 0.0);
		}
	}
}
