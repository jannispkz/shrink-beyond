package shrinkbeyond.giant;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/**
 * The sun or the moon in your pocket. Put either down and it goes straight back where it belongs. It can be given back
 * from further off too: hold it up where you took it from, or up to the sky as one of the bigger giants.
 */
public class SkyItem extends BlockItem {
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
		if (player == null || !context.canPlace()) {
			return InteractionResult.FAIL;
		}
		// Neither stays down.
		if (player instanceof ServerPlayer server) {
			if (!SkyBodies.release(server, context.getClickLocation(), this.sun)) {
				return InteractionResult.FAIL;
			}
			context.getItemInHand().consume(1, player);
		}
		return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
	}

	boolean isSun() {
		return this.sun;
	}

	/** Neither goes into a shulker box or a bundle. */
	@Override
	public boolean canFitInsideContainerItems() {
		return false;
	}

	/** A copy that someone still had somewhere is gone the moment it turns up. */
	@Override
	public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
		if (level instanceof ServerLevel server && SkyBodies.isStale(server.getServer(), stack, this.sun)) {
			stack.setCount(0);
		}
	}

	/** It never disappears, and cannot be lost for good. */
	@Override
	public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
		if (entity.level() instanceof ServerLevel server && SkyBodies.isStale(server.getServer(), stack, this.sun)) {
			entity.discard();
			return true;
		}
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
