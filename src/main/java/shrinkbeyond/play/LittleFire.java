package shrinkbeyond.play;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractCandleBlock;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;

/** Striking a little flame. It burns, spreads and goes out in the hidden world, like any fire. */
final class LittleFire {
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
		level.playSound(player, at.x, at.y, at.z, sound, SoundSource.BLOCKS, 0.35F, 1.6F);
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

	/** Puts a little flame in this pixel, when one can burn there. */
	static boolean kindle(Level level, BlockPos at) {
		PixelLevel pixels = new PixelLevel(level);
		if (!pixels.canChange(at) || !pixels.pixel(at).isAir()) {
			return false;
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
