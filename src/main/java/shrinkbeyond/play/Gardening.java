package shrinkbeyond.play;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.circuit.Working;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;

/** Hoeing, buckets, lighters and bone meal, one pixel at a time. The crops themselves grow in the hidden world. */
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
			|| item == Items.LAVA_BUCKET || LittleFire.isLighter(item));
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
		return item == Items.BUCKET ? scoop(player, hand) : feed(player, hand, hit);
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
		if (!pixels.canChange(at) || !PixelActions.canWorkOn(player, region) || !change(pixels, at, tilled)) {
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
		PixelRegion region = PixelRegion.inFrontOf(hit, 1);
		PixelLevel pixels = new PixelLevel(level);
		BlockPos at = region.first();
		if (!pixels.canChange(at) || !isPourable(pixels.pixel(at), liquid) || !PixelActions.canWorkOn(player, region)) {
			return false;
		}
		boolean lava = liquid == Blocks.LAVA;
		if (!lava && level.dimensionType().ultraWarm()) {
			sound(player, region, SoundEvents.FIRE_EXTINGUISH);
		} else if (change(pixels, at, Pixel.built(liquid.defaultBlockState()))) {
			sound(player, region, lava ? SoundEvents.BUCKET_EMPTY_LAVA : SoundEvents.BUCKET_EMPTY);
		} else {
			return false;
		}
		if (!player.hasInfiniteMaterials()) {
			player.setItemInHand(hand, TinyItem.shrink(new ItemStack(Items.BUCKET)));
		}
		return true;
	}

	/** Water can be poured where there is nothing, or where water only runs past. */
	static boolean isPourable(Pixel pixel) {
		return isPourable(pixel, Blocks.WATER);
	}

	/** The same for water or lava, which also drown a flame and each other. */
	static boolean isPourable(Pixel pixel, Block liquid) {
		BlockState state = pixel.state();
		return pixel.isAir() || pixel.isBuilt() && (state.getBlock() instanceof BaseFireBlock
			|| state.getBlock() instanceof LiquidBlock && !(state.is(liquid) && state.getFluidState().isSource()));
	}

	/** Only a source fills a bucket, as with big water. */
	static boolean isScoopable(Pixel pixel) {
		return pixel.isBuilt() && pixel.state().is(Blocks.WATER) && pixel.state().getFluidState().isSource();
	}

	/** Whether a bucket fills here with lava. */
	static boolean isLavaSource(Pixel pixel) {
		return pixel.isBuilt() && pixel.state().is(Blocks.LAVA) && pixel.state().getFluidState().isSource();
	}

	/** Takes up a drop of water or lava, or a drop out of a big pool, which does not miss it. */
	static boolean scoop(Player player, InteractionHand hand) {
		Level level = player.level();
		Vec3 from = player.getEyePosition();
		Vec3 to = from.add(player.getViewVector(1.0F).scale(player.blockInteractionRange()));
		// Water cannot be looked at, so follow the look through it up to the first thing that can.
		HitResult wall = level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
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
			if (isScoopable(pixel) || isLavaSource(pixel)) {
				boolean lava = isLavaSource(pixel);
				if (!PixelActions.canWorkOn(player, region) || !change(pixels, at, Pixel.AIR)) {
					return false;
				}
				fill(player, hand, region, lava);
				return true;
			}
			BlockPos block = BlockPos.containing(point);
			FluidState big = level.getFluidState(block);
			if ((big.is(FluidTags.WATER) || big.is(FluidTags.LAVA)) && big.isSource() && point.y - block.getY() < big.getHeight(level, block)) {
				if (!PixelActions.canWorkOn(player, region)) {
					return false;
				}
				fill(player, hand, region, big.is(FluidTags.LAVA));
				return true;
			}
		}
		return false;
	}

	private static void fill(Player player, InteractionHand hand, PixelRegion region, boolean lava) {
		ItemStack full = TinyItem.shrink(new ItemStack(lava ? Items.LAVA_BUCKET : Items.WATER_BUCKET));
		player.setItemInHand(hand, ItemUtils.createFilledResult(player.getItemInHand(hand), player, full));
		sound(player, region, lava ? SoundEvents.BUCKET_FILL_LAVA : SoundEvents.BUCKET_FILL);
	}

	/** Bone meal on a little plant. */
	private static boolean feed(Player player, InteractionHand hand, BlockHitResult hit) {
		PixelRegion region = PixelRegion.lookedAt(hit, 1);
		PixelLevel pixels = new PixelLevel(player.level());
		BlockPos at = region.first();
		Pixel pixel = pixels.pixel(at);
		if (!pixel.isBuilt() || !Working.grows(pixel.state()) || !(pixel.state().getBlock() instanceof BonemealableBlock plant)
			|| !plant.isValidBonemealTarget(pixels, at, pixel.state()) || !PixelActions.canWorkOn(player, region)) {
			return false;
		}
		if (player.level() instanceof ServerLevel level) {
			if (!Circuits.bonemeal(level, region.pos(), region.corner())) {
				return false;
			}
			if (!player.hasInfiniteMaterials()) {
				player.getItemInHand(hand).shrink(1);
			}
			Vec3 middle = region.box().getCenter();
			level.sendParticles(ParticleTypes.COMPOSTER, middle.x, middle.y, middle.z, 3, 0.02, 0.02, 0.02, 0.0);
			level.playSound(null, middle.x, middle.y, middle.z, SoundEvents.BONE_MEAL_USE, SoundSource.BLOCKS, 0.35F, 1.6F);
		}
		return true;
	}

	private static boolean change(PixelLevel pixels, BlockPos at, Pixel pixel) {
		pixels.set(at, pixel);
		pixels.updateNeighbours();
		return pixels.write();
	}

	private static void sound(Player player, PixelRegion region, SoundEvent sound) {
		Vec3 at = region.box().getCenter();
		player.level().playSound(player, at.x, at.y, at.z, sound, SoundSource.BLOCKS, 0.35F, 1.6F);
	}
}
