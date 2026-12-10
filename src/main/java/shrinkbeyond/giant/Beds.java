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
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.SleepingTimeCheckEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.Event;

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
		MinecraftForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock event) -> onUse(event));
		MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent.Post event) -> tick());
		// Otherwise the game gets them up again right away during the day.
		MinecraftForge.EVENT_BUS.addListener((SleepingTimeCheckEvent event) -> {
			if (LYING.containsKey(event.getEntity().getUUID())) {
				event.setResult(Event.Result.ALLOW);
			}
		});
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> LYING.remove(event.getEntity().getUUID()));
		MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> LYING.clear());
	}

	private static void onUse(PlayerInteractEvent.RightClickBlock event) {
		Player player = event.getEntity();
		Level level = event.getLevel();
		BlockPos pos = event.getPos();
		BlockState state = level.getBlockState(pos);
		// Where beds blow up, they still do.
		if (!(state.getBlock() instanceof BedBlock) || !BedBlock.canSetSpawn(level) || !GiantSize.isGiant(player)
			|| player.isSpectator() || !player.mayBuild() || !Crushing.isAllowed(level)) {
			return;
		}
		// Sneaking with something in hand uses that instead, as with every other block.
		if (player.isSecondaryUseActive() && !(player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty())) {
			return;
		}
		event.setCanceled(true);
		event.setCancellationResult(InteractionResult.SUCCESS);
		if (player instanceof ServerPlayer giant) {
			lieDown(giant, state.getValue(BedBlock.PART) == BedPart.HEAD ? pos : pos.relative(state.getValue(BedBlock.FACING)));
		}
	}

	private static void lieDown(ServerPlayer giant, BlockPos head) {
		if (!(giant.level().getBlockState(head).getBlock() instanceof BedBlock) || giant.isSleeping()
			|| LYING.containsKey(giant.getUUID()) || GiantSize.isChanging(giant)) {
			return;
		}
		Vec3 stood = giant.position();
		giant.startSleeping(head);
		LYING.put(giant.getUUID(), new Lying(giant, head, stood, 0));
		creak(giant.serverLevel(), head, 0.7F);
	}

	private static void tick() {
		for (Lying lying : List.copyOf(LYING.values())) {
			ServerPlayer giant = lying.giant;
			int ticks = lying.ticks + 1;
			if (giant.isRemoved() || !giant.isAlive()) {
				LYING.remove(giant.getUUID());
			} else if (ticks < HOLDS && giant.isSleeping()) {
				if (ticks == HOLDS / 2) {
					creak(giant.serverLevel(), lying.bed, 0.5F);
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
		ServerLevel level = giant.serverLevel();
		if (level.getBlockState(lying.bed).getBlock() instanceof BedBlock && Crushing.mayBreak(giant, lying.bed)) {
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
