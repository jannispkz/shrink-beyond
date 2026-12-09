package shrinkbeyond.interact;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.size.TinySize;

/**
 * Things a tiny player works with their whole body: jumping on a note block plays it, running into a lever throws it,
 * and jumping on a button presses it. A button on a wall or ceiling only needs a bump. Sneaking does nothing.
 */
public final class Touching {
	/** The lever or button someone is against, so that it only reacts when they get there. */
	private static final String TOUCHING = "shrinkbeyond.touching";

	private Touching() {
	}

	static void register() {
		MinecraftForge.EVENT_BUS.addListener((TickEvent.PlayerTickEvent.Post event) -> {
			if (event.player instanceof ServerPlayer player && TinySize.isTiny(player)) {
				touch(player);
			}
		});
	}

	/** Someone came down on a block, which the server hears from their game. */
	public static void landed(Entity entity, BlockState state, BlockPos pos) {
		if (!(entity instanceof Player player) || player.level().isClientSide || !TinySize.isTiny(player) || player.isSpectator()) {
			return;
		}
		if (state.is(Blocks.SLIME_BLOCK) && !player.isSuppressingBounce()) {
			Bounces.launched(player);
		}
		// Half a pixel, so that only a real jump or step down counts.
		if (state.getBlock() instanceof NoteBlock && !player.isShiftKeyDown() && player.fallDistance > 0.5 * TinySize.scaleOf(player)) {
			state.attack(player.level(), pos, player);
		}
		// A button is too low to be what the game says they landed on: that is the block under it.
		BlockPos feet = player.blockPosition();
		BlockState at = player.level().getBlockState(feet);
		if (at.getBlock() instanceof ButtonBlock button && at.getValue(ButtonBlock.FACE) == AttachFace.FLOOR && !at.getValue(ButtonBlock.POWERED)
			&& !player.isShiftKeyDown() && player.fallDistance > 0.5 * TinySize.scaleOf(player) && isOn(player, at, feet)) {
			button.press(at, player.level(), feet, null);
		}
	}

	/** Whether this body is over the button, not just next to it. */
	private static boolean isOn(Entity entity, BlockState state, BlockPos pos) {
		AABB button = TinyShapes.of(state).bounds().move(pos);
		AABB body = entity.getBoundingBox();
		return body.maxX > button.minX && body.minX < button.maxX && body.maxZ > button.minZ && body.minZ < button.maxZ;
	}

	private static void touch(ServerPlayer player) {
		BlockPos pos = player.isSpectator() || player.isPassenger() ? null : find(player.level(), player.getBoundingBox());
		if (pos == null) {
			player.getPersistentData().remove(TOUCHING);
			return;
		}
		if (player.getPersistentData().contains(TOUCHING) && player.getPersistentData().getLong(TOUCHING) == pos.asLong()) {
			return;
		}
		player.getPersistentData().putLong(TOUCHING, pos.asLong());
		if (player.isShiftKeyDown()) {
			return;
		}
		BlockState state = player.level().getBlockState(pos);
		if (state.getBlock() instanceof LeverBlock lever) {
			lever.pull(state, player.level(), pos, null);
		} else if (state.getBlock() instanceof ButtonBlock button && !state.getValue(ButtonBlock.POWERED)) {
			button.press(state, player.level(), pos, null);
		}
	}

	/** The lever, or button on a wall or ceiling, that this body is up against. */
	@Nullable
	private static BlockPos find(Level level, AABB body) {
		AABB close = body.inflate(0.002);
		for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(close.minX, close.minY, close.minZ), BlockPos.containing(close.maxX, close.maxY, close.maxZ))) {
			BlockState state = level.getBlockState(pos);
			if (state.getBlock() instanceof LeverBlock || state.getBlock() instanceof ButtonBlock && state.getValue(ButtonBlock.FACE) != AttachFace.FLOOR) {
				// Standing on something is not running into it.
				if (TinyShapes.of(state).toAabbs().stream().map(box -> box.move(pos)).anyMatch(box -> box.intersects(close) && box.maxY > body.minY + 0.002)) {
					return pos.immutable();
				}
			}
		}
		return null;
	}
}
