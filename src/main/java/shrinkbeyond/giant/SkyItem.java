package shrinkbeyond.giant;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/**
 * The sun or the moon in your pocket. Put the sun down and it goes straight back where it belongs. Put the moon down and
 * it is as big as the moon is, however small it looked in a giant's hand. Either can be given back too: hold it up where
 * you took it from, or up to the sky as one of the bigger giants.
 */
public class SkyItem extends BlockItem {
	/** It hangs this far above the spot it is put on, so that nobody ends up inside it. */
	private static final int ABOVE = 6;

	private final boolean sun;

	public SkyItem(Block block, boolean sun, Properties properties) {
		super(block, properties);
		this.sun = sun;
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		boolean fromBelow = GiantSize.isHuge(player)
			&& SkyBodies.hasSky(level)
			&& player.getXRot() <= -10.0F
			&& SkyBodies.isOpen(level, player.getEyePosition(), player.getViewVector(1.0F));
		if (!fromBelow && !(Orbit.isIn(level) && SkyBodies.isGone(this.sun))) {
			return InteractionResultHolder.pass(stack);
		}
		if (player instanceof ServerPlayer giant) {
			SkyBodies.putBack(giant, this.sun, stack);
		}
		return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
	}

	@Override
	public InteractionResult place(BlockPlaceContext context) {
		Player player = context.getPlayer();
		if (player == null || !context.canPlace() || !(this.getBlock() instanceof SkyBlock block)) {
			return InteractionResult.FAIL;
		}
		if (this.sun) {
			// The sun does not stay down.
			if (player instanceof ServerPlayer server) {
				if (!SkyBodies.release(server, context.getClickLocation())) {
					return InteractionResult.FAIL;
				}
				context.getItemInHand().consume(1, player);
			}
		} else if (context.getLevel() instanceof ServerLevel level) {
			int radius = SkyBlock.radius(this.sun);
			int highest = level.getMaxBuildHeight() - radius - 1;
			BlockPos middle = context.getClickedPos().above(radius + ABOVE);
			if (block.build(level, middle.atY(Math.min(middle.getY(), highest)), radius) == 0) {
				return InteractionResult.FAIL;
			}
			context.getItemInHand().consume(1, player);
			level.playSound(null, context.getClickedPos(), SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 4.0F, 1.2F);
		}
		return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
	}

	/** It never disappears, and cannot be lost for good. */
	@Override
	public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
		entity.setUnlimitedLifetime();
		entity.setInvulnerable(true);
		if (entity.level() instanceof ServerLevel level && entity.getY() < level.getMinBuildHeight() - 8) {
			SkyBodies.fellOut(level.getServer(), this.sun);
			entity.discard();
			return true;
		}
		return false;
	}
}
