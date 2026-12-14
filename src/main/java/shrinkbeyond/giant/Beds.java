package shrinkbeyond.giant;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.SleepingTimeCheckEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.common.util.Result;

/** A bed is not made for a giant. They get as far as lying down on it, and then it gives way. */
public final class Beds {
	/** How many ticks the bed holds. */
	private static final int HOLDS = 14;

	private static final Map<UUID, Lying> LYING = new HashMap<>();

	private record Lying(ServerPlayer giant, BlockPos bed, Vec3 stood, int ticks) {
	}

	private Beds() {
	}

	public static void register() {
		PlayerInteractEvent.RightClickBlock.BUS.addListener(Beds::onUse);
		TickEvent.ServerTickEvent.Post.BUS.addListener(event -> tick());
		// Otherwise the game gets them up again right away during the day.
		SleepingTimeCheckEvent.BUS.addListener(event -> {
			if (LYING.containsKey(event.getEntity().getUUID())) {
				event.setResult(Result.ALLOW);
			}
		});
		PlayerEvent.PlayerLoggedOutEvent.BUS.addListener(event -> LYING.remove(event.getEntity().getUUID()));
		ServerStoppedEvent.BUS.addListener(event -> LYING.clear());
	}

	private static boolean onUse(PlayerInteractEvent.RightClickBlock event) {
		Player player = event.getEntity();
		Level level = event.getLevel();
		BlockPos pos = event.getPos();
		BlockState state = level.getBlockState(pos);
		// Where beds blow up, they still do.
		if (!(state.getBlock() instanceof AbstractBedBlock bed) || bed.getBedRule(level, pos).destroyOnUse() || !GiantSize.isGiant(player)
			|| player.isSpectator() || !player.mayBuild() || !Crushing.isAllowed(level)) {
			return false;
		}
		// Sneaking with something in hand uses that instead, as with every other block.
		if (player.isSecondaryUseActive() && !(player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty())) {
			return false;
		}
		event.setCancellationResult(InteractionResult.SUCCESS);
		if (player instanceof ServerPlayer giant) {
			lieDown(giant, state.getValue(AbstractBedBlock.PART) == BedPart.HEAD ? pos : pos.relative(state.getValue(AbstractBedBlock.FACING)));
		}
		return true;
	}

	private static void lieDown(ServerPlayer giant, BlockPos head) {
		if (!(giant.level().getBlockState(head).getBlock() instanceof AbstractBedBlock) || giant.isSleeping()
			|| LYING.containsKey(giant.getUUID()) || GiantSize.isChanging(giant)) {
			return;
		}
		Vec3 stood = giant.position();
		giant.startSleeping(head);
		LYING.put(giant.getUUID(), new Lying(giant, head, stood, 0));
		creak(giant.level(), head, 0.7F);
	}

	private static void tick() {
		for (Lying lying : List.copyOf(LYING.values())) {
			ServerPlayer giant = lying.giant;
			int ticks = lying.ticks + 1;
			if (giant.isRemoved() || !giant.isAlive()) {
				LYING.remove(giant.getUUID());
			} else if (ticks < HOLDS && giant.isSleeping()) {
				if (ticks == HOLDS / 2) {
					creak(giant.level(), lying.bed, 0.5F);
				}
				LYING.put(giant.getUUID(), new Lying(giant, lying.bed, lying.stood, ticks));
			} else {
				LYING.remove(giant.getUUID());
				giveWay(lying);
			}
		}
	}

	private static void giveWay(Lying lying) {
		ServerPlayer giant = lying.giant;
		ServerLevel level = giant.level();
		if (level.getBlockState(lying.bed).getBlock() instanceof AbstractBedBlock && Crushing.mayBreak(giant, lying.bed)) {
			// The bed itself drops, the half it takes with it does not.
			level.destroyBlock(lying.bed, true, giant);
			level.playSound(null, lying.bed, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.BLOCKS, 1.0F, 0.8F);
		}
		if (giant.isSleeping()) {
			giant.stopSleepInBed(true, true);
		}
		// Back on their feet where they stood, which is where they are known to fit.
		giant.teleportTo(lying.stood.x, lying.stood.y, lying.stood.z);
	}

	private static void creak(ServerLevel level, BlockPos pos, float pitch) {
		level.playSound(null, pos, SoundEvents.WOODEN_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 1.0F, pitch);
		level.playSound(null, pos, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundSource.BLOCKS, 0.4F, pitch);
	}
}
