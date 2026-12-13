package shrinkbeyond.interact;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import shrinkbeyond.size.TinySize;
import shrinkbeyond.size.TinyVoices;

/**
 * A tiny player in a hopper goes where the items go: into the chest it points at, on into the next hopper, or out of
 * the spout. Sneaking or holding on to a ladder keeps them in, and so does switching the hopper off with redstone.
 */
final class Hoppers {
	/** Long enough to jump back out of the way. */
	private static final int SLIDE_TICKS = 15;
	private static final double BOWL_FLOOR = 11.0 / 16.0;

	private static final Map<UUID, Integer> SLIDING = new HashMap<>();

	private Hoppers() {
	}

	static void register() {
		MinecraftForge.EVENT_BUS.addListener((TickEvent.PlayerTickEvent.Post event) -> {
			if (event.player instanceof ServerPlayer player) {
				tick(player);
			}
		});
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> SLIDING.remove(event.getEntity().getUUID()));
	}

	private static void tick(ServerPlayer player) {
		BlockPos pos = player.blockPosition();
		BlockState state = player.level().getBlockState(pos);
		if (!(state.getBlock() instanceof HopperBlock) || !state.getValue(HopperBlock.ENABLED) || !canSlide(player, pos)) {
			SLIDING.remove(player.getUUID());
		} else if (SLIDING.merge(player.getUUID(), 1, Integer::sum) >= SLIDE_TICKS) {
			SLIDING.remove(player.getUUID());
			slide(player, pos, state.getValue(HopperBlock.FACING));
		}
	}

	private static boolean canSlide(ServerPlayer player, BlockPos pos) {
		Vec3 inside = player.position().subtract(Vec3.atLowerCornerOf(pos));
		return TinySize.isTiny(player)
			&& !player.isSpectator()
			&& !player.isPassenger()
			&& !player.getAbilities().flying
			&& !player.isShiftKeyDown()
			&& inside.y > BOWL_FLOOR - 0.001
			&& inside.y < BOWL_FLOOR + 1.0 / 16.0
			&& inside.x > 2.0 / 16.0 && inside.x < 14.0 / 16.0
			&& inside.z > 2.0 / 16.0 && inside.z < 14.0 / 16.0
			&& !player.onClimbable();
	}

	private static void slide(ServerPlayer player, BlockPos pos, Direction spout) {
		Level level = player.level();
		BlockPos to = pos.relative(spout);
		BlockState target = level.getBlockState(to);
		if (Hideouts.isHidingPlace(target)) {
			Hideouts.enter(player, to);
			return;
		}

		EntityDimensions size = player.getDimensions(Pose.STANDING);
		Vec3 out;
		if (target.getBlock() instanceof HopperBlock) {
			out = Vec3.atBottomCenterOf(to).add(0.0, BOWL_FLOOR, 0.0);
		} else if (spout == Direction.DOWN) {
			out = Vec3.atBottomCenterOf(pos).add(0.0, -size.height() - 0.001, 0.0);
		} else {
			out = Vec3.atBottomCenterOf(pos).add(0.0, 4.0 / 16.0, 0.0).relative(spout, 0.501 + size.width() / 2.0);
		}
		// Something that is no hiding place and fills the space keeps them in the hopper.
		if (level.noCollision(player, size.makeBoundingBox(out).deflate(1.0E-6))) {
			player.teleportTo(out.x, out.y, out.z);
			player.resetFallDistance();
			TinyVoices.little(level, null, out, SoundEvents.HONEY_BLOCK_SLIDE, SoundSource.BLOCKS, 1.0F, 1.0F);
		}
	}
}
