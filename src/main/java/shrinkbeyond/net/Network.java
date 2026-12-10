package shrinkbeyond.net;

import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.client.Giants;
import shrinkbeyond.client.HoleView;
import shrinkbeyond.client.TravelView;
import shrinkbeyond.client.TrophyShelf;
import shrinkbeyond.depth.Creature;
import shrinkbeyond.depth.Hips;
import shrinkbeyond.depth.Journey;
import shrinkbeyond.depth.Trip;
import shrinkbeyond.depth.Trophies;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.play.Brush;
import shrinkbeyond.play.PixelActions;

/** The messages between the game and the server. */
public final class Network {
	private static final SimpleChannel CHANNEL = ChannelBuilder.named(ShrinkBeyond.id("main"))
		.networkProtocolVersion(8)
		.simpleChannel()
		.play()
		.serverbound()
		.addMain(Dig.class, PixelRegion.STREAM_CODEC.map(Dig::new, Dig::region), onServer((player, dig) -> PixelActions.dig(player, dig.region())))
		.addMain(BrushSize.class, ByteBufCodecs.VAR_INT.<RegistryFriendlyByteBuf>cast().map(BrushSize::new, BrushSize::size), onServer((player, brush) -> Brush.set(player, brush.size())))
		.addMain(Undo.class, StreamCodec.unit(new Undo()), onServer((player, undo) -> PixelActions.undo(player)))
		.addMain(Hip.class, ByteBufCodecs.BOOL.<RegistryFriendlyByteBuf>cast().map(Hip::new, Hip::smaller), onServer((player, hip) -> Hips.press(player, hip.smaller())))
		.addMain(Press.class, ByteBufCodecs.BOOL.<RegistryFriendlyByteBuf>cast().map(Press::new, Press::smaller), onServer((player, press) -> Journey.prepare(player, press.smaller())))
		.addMain(Arrived.class, StreamCodec.unit(new Arrived()), onServer((player, arrived) -> Journey.onArrived(player)))
		.addMain(ThroughHoop.class, StreamCodec.unit(new ThroughHoop()), onServer((player, through) -> Trophies.win(player)))
		.clientbound()
		.addMain(Travel.class, ByteBufCodecs.VAR_INT.<RegistryFriendlyByteBuf>cast().map(trip -> new Travel(Trip.values()[trip]), travel -> travel.trip().ordinal()), (travel, context) -> {
			if (FMLEnvironment.dist == Dist.CLIENT) {
				TravelView.start(travel.trip());
			}
		})
		.addMain(Trophy.class, ByteBufCodecs.VAR_INT.<RegistryFriendlyByteBuf>cast().map(Trophy::new, Trophy::count), (trophy, context) -> {
			if (FMLEnvironment.dist == Dist.CLIENT) {
				TrophyShelf.show(trophy.count());
			}
		})
		.addMain(Creatures.class, Creature.STREAM_CODEC.apply(ByteBufCodecs.list()).map(Creatures::new, Creatures::creatures), (message, context) -> {
			if (FMLEnvironment.dist == Dist.CLIENT) {
				Giants.follow(message.creatures());
			}
		})
		.addMain(HoleChange.class, StreamCodec.of(
			(buffer, change) -> {
				buffer.writeBlockPos(change.pos());
				buffer.writeVarInt(change.block());
				buffer.writeLongArray(change.pixels());
			},
			buffer -> new HoleChange(buffer.readBlockPos(), buffer.readVarInt(), buffer.readLongArray())
		), (change, context) -> {
			if (FMLEnvironment.dist == Dist.CLIENT) {
				HoleView.receive(change);
			}
		})
		.build();

	private Network() {
	}

	public record Dig(PixelRegion region) {
	}

	/** How many pixels wide a player wants to dig and build. */
	public record BrushSize(int size) {
	}

	public record Undo() {
	}

	/** A player started pressing one of their hips. */
	public record Press(boolean smaller) {
	}

	/** A player pressed one of their hips. The left one makes you smaller. */
	public record Hip(boolean smaller) {
	}

	/** Sent to a player right before they are moved to a bigger or smaller world. */
	public record Travel(Trip trip) {
	}

	/** The answer, once the new world is visible. */
	public record Arrived() {
	}

	/** A player floated through the middle of a hoop. */
	public record ThroughHoop() {
	}

	/** The answer, with how many trophies the player has now. */
	public record Trophy(int count) {
	}

	/** What lives right now in the place a player got too small for. */
	public record Creatures(List<Creature> creatures) {
	}

	/** Where the holes in the block at this spot are now. None means they are all gone. */
	public record HoleChange(BlockPos pos, int block, long[] pixels) {
	}

	public static void register() {
		// Loading the class registers the messages.
	}

	private static <T> BiConsumer<T, CustomPayloadEvent.Context> onServer(BiConsumer<ServerPlayer, T> action) {
		return (message, context) -> action.accept(context.getSender(), message);
	}

	public static void sendToServer(Object message) {
		CHANNEL.send(message, PacketDistributor.SERVER.noArg());
	}

	public static void sendTo(ServerPlayer player, Object message) {
		CHANNEL.send(message, PacketDistributor.PLAYER.with(player));
	}
}
