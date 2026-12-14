package shrinkbeyond.interact;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.WebBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.Sounds;
import shrinkbeyond.client.BodiesClient;
import shrinkbeyond.size.TinySize;
import shrinkbeyond.size.TinyVoices;

/**
 * A cobweb holds a tiny player for good. A friend frees them with a click, on them or on the web with an empty hand.
 * Alone they have to keep wriggling for a while. With Weaving a web only slows them, as it does anyone.
 */
public final class Webs {
	/** Not quite nothing, because the game ignores a web that stops movement completely. */
	public static final Vec3 HOLD = new Vec3(0.0, 0.001, 0.0);
	/** How long someone who got loose can walk through webs, enough to get out of this one. */
	public static final int FREE_TICKS = 160;

	private static final String FREE_UNTIL = "shrinkbeyond.web_free_until";

	private static final SimpleChannel CHANNEL = ChannelBuilder.named(ShrinkBeyond.id("webs"))
		.networkProtocolVersion(1)
		.simpleChannel()
		.play()
		.serverbound()
		.addMain(Wriggled.class, StreamCodec.unit(new Wriggled()), (wriggled, context) -> wriggle(context.getSender()))
		.clientbound()
		.addMain(Freed.class, ByteBufCodecs.VAR_INT.<RegistryFriendlyByteBuf>cast().map(Freed::new, Freed::ticks), (freed, context) -> {
			if (FMLEnvironment.dist == Dist.CLIENT) {
				BodiesClient.freed(freed.ticks());
			}
		})
		.build();

	/** A player struggled long enough to get out on their own. */
	public record Wriggled() {
	}

	/** Sent to a player who is loose now, because their own game does their moving. */
	public record Freed(int ticks) {
	}

	private Webs() {
	}

	static void register() {
		PlayerInteractEvent.RightClickBlock.BUS.addListener(Webs::onUseBlock);
	}

	public static boolean isStuck(Player player) {
		return TinySize.isTiny(player) && !player.hasEffect(MobEffects.WEAVING) && !player.isSpectator() && !player.getAbilities().flying && !player.isPassenger() && !isFree(player)
			&& BlockPos.betweenClosedStream(player.getBoundingBox().deflate(1.0E-7))
				.anyMatch(pos -> player.level().getBlockState(pos).getBlock() instanceof WebBlock);
	}

	public static boolean isFree(Player player) {
		long left = player.getPersistentData().getLongOr(FREE_UNTIL, 0L) - player.level().getGameTime();
		// The clock in a player's own game gets corrected now and then. Far more than that is left over from another world.
		return left > 0 && left <= FREE_TICKS * 2;
	}

	/** Lets someone walk through webs for a while, on this side only. */
	public static void loosen(Player player, int ticks) {
		player.getPersistentData().putLong(FREE_UNTIL, player.level().getGameTime() + ticks);
	}

	public static void free(ServerPlayer player) {
		loosen(player, FREE_TICKS);
		CHANNEL.send(new Freed(FREE_TICKS), PacketDistributor.PLAYER.with(player));
		TinyVoices.little(player.level(), null, player.position(), Sounds.of(SoundEvents.COBWEB.breakSound()), SoundSource.PLAYERS, 1.0F, 0.8F);
	}

	public static void sendWriggled() {
		CHANNEL.send(new Wriggled(), PacketDistributor.SERVER.noArg());
	}

	private static void wriggle(ServerPlayer player) {
		// Their game already let go of the web, so this side may not see them as stuck for a moment.
		if (TinySize.isTiny(player)) {
			free(player);
		}
	}

	/** Big friends can click the web itself, which is a lot easier than hitting someone a pixel wide. */
	private static boolean onUseBlock(PlayerInteractEvent.RightClickBlock event) {
		Player player = event.getEntity();
		if (event.getHand() != InteractionHand.MAIN_HAND || player.isSpectator() || !player.getMainHandItem().isEmpty()
			|| !(event.getLevel().getBlockState(event.getPos()).getBlock() instanceof WebBlock)) {
			return false;
		}
		var stuck = event.getLevel().getEntitiesOfClass(Player.class, new AABB(event.getPos()), other -> other != player && isStuck(other));
		if (stuck.isEmpty()) {
			return false;
		}
		for (Player other : stuck) {
			if (other instanceof ServerPlayer friend) {
				free(friend);
			}
		}
		event.setCancellationResult(InteractionResult.SUCCESS);
		return true;
	}
}
