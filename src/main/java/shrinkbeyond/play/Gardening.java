package shrinkbeyond.play;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractCandleBlock;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.circuit.Working;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.TinyWater;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.size.TinySize;
import shrinkbeyond.size.TinyVoices;

/** Hoeing, buckets, bottling, lighters, mud and bone meal, one pixel at a time. The crops themselves grow in the hidden world. */
final class Gardening {
	/** How finely a look is followed to find water, in steps for every block. */
	private static final int STEPS = PixelGrid.SIZE * 4;

	private Gardening() {
	}

	/** Whether the thing in this hand is for gardening. Only tiny ones, which are the right size for it. */
	static boolean isTool(Player player, ItemStack held) {
		Item item = TinyItem.grow(held).getItem();
		return (TinyItem.isTiny(held) || player.hasInfiniteMaterials())
			&& (item instanceof HoeItem || item == Items.BUCKET || item == Items.WATER_BUCKET || item == Items.BONE_MEAL
			|| item == Items.GLASS_BOTTLE || item == Items.LAVA_BUCKET || LittleFire.isLighter(item) || isWaterBottle(held));
	}

	private static boolean isWaterBottle(ItemStack held) {
		ItemStack normal = TinyItem.grow(held);
		return normal.is(Items.POTION) && normal.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).is(Potions.WATER);
	}

	/** Uses a garden tool on what is looked at. Returns false when there is nothing for it to do. */
	static boolean use(Player player, InteractionHand hand, BlockHitResult hit) {
		Item item = TinyItem.grow(player.getItemInHand(hand)).getItem();
		if (item instanceof HoeItem) {
			return till(player, hand, hit);
		}
		if (item == Items.WATER_BUCKET || item == Items.LAVA_BUCKET) {
			return pour(player, hand, hit, item == Items.LAVA_BUCKET ? Blocks.LAVA : Blocks.WATER);
		}
		if (LittleFire.isLighter(item)) {
			return LittleFire.light(player, hand, hit);
		}
		if (item == Items.BUCKET) {
			return scoop(player, hand) || takeSnow(player, hand, hit);
		}
		if (item == Items.POTION) {
			return muddy(player, hand, hit);
		}
		return item == Items.GLASS_BOTTLE ? scoop(player, hand) : feed(player, hand, hit);
	}

	/** A bucket takes little powder snow back up. */
	private static boolean takeSnow(Player player, InteractionHand hand, BlockHitResult hit) {
		PixelRegion region = PixelRegion.lookedAt(hit, 1);
		PixelLevel pixels = new PixelLevel(player.level());
		BlockPos at = region.first();
		Pixel snow = pixels.pixel(at);
		if (!snow.isBuilt() || !snow.state().is(Blocks.POWDER_SNOW) || !pixels.canChange(at) || !PixelActions.canWorkOn(player, region)
			|| !change(player, pixels, at, Pixel.AIR)) {
			return false;
		}
		player.setItemInHand(hand, ItemUtils.createFilledResult(player.getItemInHand(hand), player, TinyItem.shrink(new ItemStack(Items.POWDER_SNOW_BUCKET))));
		sound(player, region, SoundEvents.BUCKET_FILL_POWDER_SNOW);
		return true;
	}

	/** Water out of a bottle turns dirt into mud, as at normal size. */
	private static boolean muddy(Player player, InteractionHand hand, BlockHitResult hit) {
		PixelRegion region = PixelRegion.lookedAt(hit, 1);
		PixelLevel pixels = new PixelLevel(player.level());
		BlockPos at = region.first();
		Pixel soil = pixels.pixel(at);
		BlockState mud = Blocks.MUD.defaultBlockState();
		if (hit.getDirection() == Direction.DOWN || !soil.state().is(BlockTags.CONVERTABLE_TO_MUD) || !pixels.canChange(at)
			|| !PixelActions.canWorkOn(player, region) || !change(player, pixels, at, soil.isBuilt() ? Pixel.built(mud) : Pixel.natural(mud))) {
			return false;
		}
		player.setItemInHand(hand, ItemUtils.createFilledResult(player.getItemInHand(hand), player, TinyItem.shrink(new ItemStack(Items.GLASS_BOTTLE))));
		sound(player, region, SoundEvents.GENERIC_SPLASH);
		sound(player, region, SoundEvents.BOTTLE_EMPTY);
		if (player.level() instanceof ServerLevel level) {
			Vec3 middle = region.box().getCenter();
			level.sendParticles(ParticleTypes.SPLASH, middle.x, region.box().maxY, middle.z, 3, 0.02, 0.0, 0.02, 0.1);
		}
		return true;
	}

	/** A bottle held near a dragon's breath catches some of it, as at normal size. */
	private static boolean catchBreath(Player player, InteractionHand hand) {
		Level level = player.level();
		List<AreaEffectCloud> clouds = level.getEntitiesOfClass(AreaEffectCloud.class, player.getBoundingBox().inflate(2.0 * TinySize.TINY_SCALE),
			cloud -> cloud.isAlive() && cloud.getOwner() instanceof EnderDragon);
		if (clouds.isEmpty()) {
			return false;
		}
		clouds.getFirst().setRadius(clouds.getFirst().getRadius() - 0.5F);
		TinyVoices.little(level, null, player.position(), SoundEvents.BOTTLE_FILL_DRAGONBREATH, SoundSource.NEUTRAL, 1.0F, 1.0F);
		player.setItemInHand(hand, ItemUtils.createFilledResult(player.getItemInHand(hand), player, TinyItem.shrink(new ItemStack(Items.DRAGON_BREATH))));
		return true;
	}

	private static boolean till(Player player, InteractionHand hand, BlockHitResult hit) {
		PixelRegion region = PixelRegion.lookedAt(hit, 1);
		PixelLevel pixels = new PixelLevel(player.level());
		BlockPos at = region.first();
		Pixel soil = pixels.pixel(at);
		BlockState state = soil.state();
		Pixel tilled;
		if (state.is(Blocks.COARSE_DIRT) || state.is(Blocks.ROOTED_DIRT)) {
			tilled = soil.isBuilt() ? Pixel.built(Blocks.DIRT.defaultBlockState()) : Pixel.natural(Blocks.DIRT.defaultBlockState());
		} else if ((state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT) || state.is(Blocks.DIRT_PATH))
			&& hit.getDirection() != Direction.DOWN && pixels.getBlockState(at.above()).isAir()) {
			tilled = Pixel.built(Blocks.FARMLAND.defaultBlockState());
		} else {
			return false;
		}
		if (!pixels.canChange(at) || !PixelActions.canWorkOn(player, region) || !change(player, pixels, at, tilled)) {
			return false;
		}
		sound(player, region, SoundEvents.HOE_TILL);
		if (!player.level().isClientSide) {
			if (state.is(Blocks.ROOTED_DIRT)) {
				PixelActions.dropTiny((ServerLevel) player.level(), region.box().getCenter(), new ItemStack(Items.HANGING_ROOTS));
			}
			player.getItemInHand(hand).hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
		}
		return true;
	}

	/** A bucket holds one drop at this size, which is the source of a little stream. */
	private static boolean pour(Player player, InteractionHand hand, BlockHitResult hit, Block liquid) {
		Level level = player.level();
		PixelLevel pixels = new PixelLevel(level);
		PixelRegion region = PixelRegion.lookedAt(hit, 1);
		// Little stairs, fences and the like take the water in.
		boolean soaks = liquid == Blocks.WATER && soaks(player, pixels, region.first());
		region = soaks ? region : PixelRegion.inFrontOf(hit, 1);
		BlockPos at = region.first();
		if (!pixels.canChange(at) || !soaks && !isPourable(pixels.pixel(at), liquid) || !PixelActions.canWorkOn(player, region)) {
			return false;
		}
		boolean lava = liquid == Blocks.LAVA;
		if (!lava && level.dimensionType().ultraWarm()) {
			TinyVoices.little(player.level(), player, region.box().getCenter(), SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 2.0F);
		} else if (change(player, pixels, at, soaks ? filled(pixels.pixel(at), liquid) : Pixel.built(liquid.defaultBlockState()))) {
			sound(player, region, lava ? SoundEvents.BUCKET_EMPTY_LAVA : SoundEvents.BUCKET_EMPTY);
		} else {
			return false;
		}
		if (!player.hasInfiniteMaterials()) {
			player.setItemInHand(hand, TinyItem.shrink(new ItemStack(Items.BUCKET)));
		}
		return true;
	}

	/** What becomes of a pixel that water or lava is poured on: little stairs and the like take the water in. */
	static Pixel filled(Pixel pixel, Block liquid) {
		BlockState state = pixel.state();
		if (!pixel.isBuilt() || liquid != Blocks.WATER || !(state.getBlock() instanceof SimpleWaterloggedBlock)) {
			return Pixel.built(liquid.defaultBlockState());
		}
		return Pixel.built(state.getBlock() instanceof CampfireBlock || state.getBlock() instanceof AbstractCandleBlock
			? state.setValue(BlockStateProperties.WATERLOGGED, true).setValue(BlockStateProperties.LIT, false)
			: state.setValue(BlockStateProperties.WATERLOGGED, true));
	}

	/** Whether the little block here holds water. */
	static boolean isSoaked(Pixel pixel) {
		return pixel.isBuilt() && pixel.state().getBlock() instanceof SimpleWaterloggedBlock && pixel.state().getValue(BlockStateProperties.WATERLOGGED);
	}

	/** Whether the little block here is dry and can hold water. */
	static boolean soaks(@Nullable Player player, PixelLevel pixels, BlockPos at) {
		BlockState state = pixels.pixel(at).state();
		return pixels.pixel(at).isBuilt() && state.getBlock() instanceof SimpleWaterloggedBlock block && !state.getValue(BlockStateProperties.WATERLOGGED)
			&& block.canPlaceLiquid(player, pixels, at, state, Fluids.WATER);
	}

	/** Water can be poured where there is nothing, or where water only runs past. */
	static boolean isPourable(Pixel pixel) {
		return isPourable(pixel, Blocks.WATER);
	}

	/** The same for water or lava, which also drown a flame and each other. */
	static boolean isPourable(Pixel pixel, Block liquid) {
		BlockState state = pixel.state();
		return pixel.isAir() || pixel.isBuilt() && (state.getBlock() instanceof BaseFireBlock
			|| TinyWater.isLiquid(state) && !(state.getFluidState().createLegacyBlock().is(liquid) && state.getFluidState().isSource()));
	}

	/** Only a source fills a bucket, as with big water. */
	static boolean isScoopable(Pixel pixel) {
		return pixel.isBuilt() && TinyWater.isLiquid(pixel.state()) && pixel.state().getFluidState().isSource()
			&& pixel.state().getFluidState().is(FluidTags.WATER);
	}

	/** Whether a bucket fills here with lava. */
	static boolean isLavaSource(Pixel pixel) {
		return pixel.isBuilt() && pixel.state().is(Blocks.LAVA) && pixel.state().getFluidState().isSource();
	}

	/** Takes up a drop of water or lava, or a drop out of a big pool, which does not miss it. */
	static boolean scoop(Player player, InteractionHand hand) {
		Level level = player.level();
		if (isBottle(player, hand) && catchBreath(player, hand)) {
			return true;
		}
		Vec3 from = player.getEyePosition();
		Vec3 to = from.add(player.getViewVector(1.0F).scale(player.blockInteractionRange()));
		// Water cannot be looked at, so follow the look through it up to the first thing that can.
		BlockHitResult wall = level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
		Vec3 way = (wall.getType() == HitResult.Type.MISS ? to : wall.getLocation()).subtract(from);
		int steps = (int) Math.ceil(way.length() * STEPS);
		PixelLevel pixels = new PixelLevel(level);
		for (int i = 0; i <= steps; i++) {
			Vec3 point = from.add(way.scale((double) i / Math.max(1, steps)));
			BlockPos at = BlockPos.containing(point.scale(PixelGrid.SIZE));
			Pixel pixel = pixels.pixel(at);
			PixelRegion region = new PixelRegion(
				PixelLevel.blockOf(at), PixelGrid.index(at.getX() & 15, at.getY() & 15, at.getZ() & 15), 1
			);
			boolean lava = isLavaSource(pixel);
			if (isScoopable(pixel) || lava) {
				// A bottle dips into water without taking it, as at normal size, and holds no lava.
				if (!PixelActions.canWorkOn(player, region) || lava && isBottle(player, hand)
					|| !isBottle(player, hand) && !change(player, pixels, at, Pixel.AIR)) {
					return false;
				}
				fill(player, hand, region, lava);
				return true;
			}
			BlockPos block = BlockPos.containing(point);
			FluidState big = level.getFluidState(block);
			if ((big.is(FluidTags.WATER) || big.is(FluidTags.LAVA)) && big.isSource() && point.y - block.getY() < big.getHeight(level, block)) {
				if (!PixelActions.canWorkOn(player, region) || big.is(FluidTags.LAVA) && isBottle(player, hand)) {
					return false;
				}
				fill(player, hand, region, big.is(FluidTags.LAVA));
				return true;
			}
		}
		return wall.getType() == HitResult.Type.BLOCK && wring(player, hand, PixelRegion.lookedAt(wall, 1), pixels);
	}

	/** Takes the water out of a little block that holds some. A bottle leaves it there. */
	private static boolean wring(Player player, InteractionHand hand, PixelRegion region, PixelLevel pixels) {
		BlockPos at = region.first();
		BlockState state = pixels.pixel(at).state();
		if (!isSoaked(pixels.pixel(at))
			|| !PixelActions.canWorkOn(player, region)
			|| !isBottle(player, hand) && !change(player, pixels, at, Pixel.built(state.setValue(BlockStateProperties.WATERLOGGED, false)))) {
			return false;
		}
		fill(player, hand, region, false);
		return true;
	}

	private static void fill(Player player, InteractionHand hand, PixelRegion region, boolean lava) {
		boolean bottle = isBottle(player, hand);
		ItemStack full = TinyItem.shrink(bottle ? PotionContents.createItemStack(Items.POTION, Potions.WATER) : new ItemStack(lava ? Items.LAVA_BUCKET : Items.WATER_BUCKET));
		player.setItemInHand(hand, ItemUtils.createFilledResult(player.getItemInHand(hand), player, full));
		sound(player, region, bottle ? SoundEvents.BOTTLE_FILL : lava ? SoundEvents.BUCKET_FILL_LAVA : SoundEvents.BUCKET_FILL);
	}

	private static boolean isBottle(Player player, InteractionHand hand) {
		return TinyItem.grow(player.getItemInHand(hand)).is(Items.GLASS_BOTTLE);
	}

	/** Bone meal on a little plant. */
	private static boolean feed(Player player, InteractionHand hand, BlockHitResult hit) {
		PixelRegion region = PixelRegion.lookedAt(hit, 1);
		PixelLevel pixels = new PixelLevel(player.level());
		BlockPos at = region.first();
		Pixel pixel = pixels.pixel(at);
		if (!PixelActions.canWorkOn(player, region)) {
			return false;
		}
		if (!pixel.isBuilt() || !Working.grows(pixel.state())) {
			if (!LittlePlants.feed(region, pixels, player.level())) {
				return false;
			}
			if (player.level() instanceof ServerLevel level) {
				pixels.updateNeighbours();
				if (!pixels.write()) {
					return false;
				}
				fed(player, hand, region, level);
			}
			return true;
		}
		if (!(pixel.state().getBlock() instanceof BonemealableBlock plant) || !plant.isValidBonemealTarget(pixels, at, pixel.state())) {
			return false;
		}
		if (player.level() instanceof ServerLevel level) {
			if (!Circuits.bonemeal(level, region.pos(), region.corner())) {
				return false;
			}
			fed(player, hand, region, level);
		}
		return true;
	}

	/** Uses up the bone meal and shows that it worked. */
	private static void fed(Player player, InteractionHand hand, PixelRegion region, ServerLevel level) {
		if (!player.hasInfiniteMaterials()) {
			player.getItemInHand(hand).shrink(1);
		}
		Vec3 middle = region.box().getCenter();
		level.sendParticles(ParticleTypes.COMPOSTER, middle.x, middle.y, middle.z, 3, 0.02, 0.02, 0.02, 0.0);
		TinyVoices.little(level, null, middle, SoundEvents.BONE_MEAL_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
	}

	private static boolean change(Player player, PixelLevel pixels, BlockPos at, Pixel pixel) {
		pixels.set(at, pixel);
		return Support.settle(player.level(), pixels, player);
	}

	private static void sound(Player player, PixelRegion region, SoundEvent sound) {
		Vec3 at = region.box().getCenter();
		TinyVoices.little(player.level(), player, at, sound, SoundSource.BLOCKS, 1.0F, 1.0F);
	}
}
