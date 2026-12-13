package shrinkbeyond.play;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractCandleBlock;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.size.TinyVoices;

/** Striking a little flame. It burns, spreads and goes out in the hidden world, like any fire. */
public final class LittleFire {
	private LittleFire() {
	}

	static boolean isLighter(Item item) {
		return item == Items.FLINT_AND_STEEL || item == Items.FIRE_CHARGE;
	}

	/** Uses a tiny flint and steel or fire charge. Returns false when no flame can burn there. */
	static boolean light(Player player, InteractionHand hand, BlockHitResult hit) {
		Level level = player.level();
		// Things with a wick or a fuse are lit themselves, which is not a flame next to them.
		if (isLitDirectly(level.getBlockState(hit.getBlockPos()))
			|| isLitDirectly(new PixelLevel(level).pixel(PixelRegion.lookedAt(hit, 1).first()).state())) {
			return false;
		}
		PixelRegion region = PixelRegion.inFrontOf(hit, 1);
		if (!PixelActions.canWorkOn(player, region) || !kindle(level, region.first())) {
			return false;
		}
		ItemStack held = player.getItemInHand(hand);
		boolean charge = TinyItem.grow(held).is(Items.FIRE_CHARGE);
		SoundEvent sound = charge ? SoundEvents.FIRECHARGE_USE : SoundEvents.FLINTANDSTEEL_USE;
		Vec3 at = region.box().getCenter();
		TinyVoices.little(level, player, at, sound, SoundSource.BLOCKS, 1.0F, level.random.nextFloat() * 0.4F + 0.8F);
		if (!level.isClientSide) {
			if (!charge) {
				held.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
			} else if (!player.hasInfiniteMaterials()) {
				held.shrink(1);
			}
		}
		return true;
	}

	private static boolean isLitDirectly(BlockState state) {
		return state.getBlock() instanceof TntBlock || state.getBlock() instanceof AbstractCandleBlock
			|| state.getBlock() instanceof CampfireBlock;
	}

	/**
	 * Little lava sets things near it alight, by the same chances as big lava. The block of pixels has had its random
	 * tick, so every drop of lava in it takes its own.
	 */
	public static void lavaCatches(ServerLevel level, BlockPos pos, PixelGrid grid, RandomSource random) {
		if (!grid.hasLava() || !level.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK)) {
			return;
		}
		PixelLevel pixels = new PixelLevel(level);
		BlockPos first = new BlockPos(pos.getX() * PixelGrid.SIZE, pos.getY() * PixelGrid.SIZE, pos.getZ() * PixelGrid.SIZE);
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			if (grid.get(i).is(Blocks.LAVA)) {
				lick(level, pixels, first.offset(i & 15, i >> 8, i >> 4 & 15), random);
			}
		}
		pixels.updateNeighbours();
		pixels.write();
	}

	private static void lick(Level level, PixelLevel pixels, BlockPos from, RandomSource random) {
		int steps = random.nextInt(3);
		BlockPos at = from;
		for (int i = 0; i < steps; i++) {
			at = at.offset(random.nextInt(3) - 1, 1, random.nextInt(3) - 1);
			BlockState there = pixels.getBlockState(at);
			if (there.isAir()) {
				for (Direction direction : Direction.values()) {
					if (catches(pixels, at.relative(direction), direction.getOpposite())) {
						flame(level, pixels, at);
						return;
					}
				}
			} else if (there.blocksMotion()) {
				return;
			}
		}
		if (steps == 0) {
			for (int i = 0; i < 3; i++) {
				BlockPos beside = from.offset(random.nextInt(3) - 1, 0, random.nextInt(3) - 1);
				if (pixels.getBlockState(beside.above()).isAir() && catches(pixels, beside, Direction.UP)) {
					flame(level, pixels, beside.above());
				}
			}
		}
	}

	private static boolean catches(PixelLevel pixels, BlockPos at, Direction face) {
		BlockState state = pixels.getBlockState(at);
		return state.ignitedByLava() && state.isFlammable(pixels, at, face);
	}

	private static void flame(Level level, PixelLevel pixels, BlockPos at) {
		if (pixels.canChange(at) && !LittlePortals.open(level, pixels, at)) {
			pixels.set(at, Pixel.built(BaseFireBlock.getState(pixels, at)));
		}
	}

	/** Whether this little thing starts to burn, or is set off, when something hot touches it. */
	static boolean takesLight(BlockState state) {
		return state.getBlock() instanceof TntBlock || CampfireBlock.canLight(state) || CandleBlock.canLight(state) || CandleCakeBlock.canLight(state);
	}

	/**
	 * What a lighter that is not in a hand, from a dispenser or thrown by one, does to the little thing in this pixel:
	 * sets off TNT, or lights a candle or campfire. False when there is nothing of the kind there.
	 */
	public static boolean catchLight(ServerLevel level, BlockPos at) {
		PixelLevel pixels = new PixelLevel(level);
		Pixel pixel = pixels.pixel(at);
		if (!pixel.isBuilt() || !takesLight(pixel.state()) || !pixels.canChange(at)) {
			return false;
		}
		if (pixel.state().getBlock() instanceof TntBlock) {
			return Circuits.ignite(level, PixelLevel.blockOf(at), PixelGrid.index(at.getX() & 15, at.getY() & 15, at.getZ() & 15));
		}
		pixels.set(at, Pixel.built(pixel.state().setValue(BlockStateProperties.LIT, true)));
		pixels.updateNeighbours();
		return pixels.write();
	}

	/** What a splash of water does to the little thing in this pixel: no flame, and no lit candle or campfire, stays lit. */
	public static void douse(ServerLevel level, BlockPos at) {
		PixelLevel pixels = new PixelLevel(level);
		Pixel pixel = pixels.pixel(at);
		BlockState state = pixel.state();
		boolean flame = state.is(BlockTags.FIRE);
		if (!pixel.isBuilt() || !(flame || AbstractCandleBlock.isLit(state) || CampfireBlock.isLitCampfire(state)) || !pixels.canChange(at)) {
			return;
		}
		pixels.set(at, flame ? Pixel.AIR : Pixel.built(state.setValue(BlockStateProperties.LIT, false)));
		pixels.updateNeighbours();
		if (pixels.write()) {
			Vec3 middle = Vec3.atCenterOf(at).scale(1.0 / PixelGrid.SIZE);
			TinyVoices.little(level, null, middle, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 2.6F + (level.random.nextFloat() - level.random.nextFloat()) * 0.8F);
		}
	}

	/** Puts a little flame in this pixel, when one can burn there. In a frame of little obsidian it opens a portal. */
	public static boolean kindle(Level level, BlockPos at) {
		PixelLevel pixels = new PixelLevel(level);
		if (!pixels.canChange(at) || !pixels.pixel(at).isAir()) {
			return false;
		}
		if (LittlePortals.open(level, pixels, at)) {
			return pixels.write();
		}
		BlockState fire = BaseFireBlock.getState(pixels, at);
		if (!fire.canSurvive(pixels, at)) {
			return false;
		}
		pixels.set(at, Pixel.built(fire));
		pixels.updateNeighbours();
		return pixels.write();
	}
}
