package shrinkbeyond.net;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;
import shrinkbeyond.config.Settings;
import shrinkbeyond.giant.Plowing;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.client.GiantArrows;
import shrinkbeyond.client.GiantClient;
import shrinkbeyond.client.Giants;
import shrinkbeyond.client.HoleView;
import shrinkbeyond.client.LittleSignScreen;
import shrinkbeyond.client.OldPlace;
import shrinkbeyond.client.OrbitView;
import shrinkbeyond.client.Titans;
import shrinkbeyond.client.TravelView;
import shrinkbeyond.client.TrophyShelf;
import shrinkbeyond.depth.Creature;
import shrinkbeyond.depth.Hips;
import shrinkbeyond.depth.Journey;
import shrinkbeyond.depth.Trip;
import shrinkbeyond.depth.Trophies;
import shrinkbeyond.giant.Protection;
import shrinkbeyond.giant.SkyBodies;
import shrinkbeyond.giant.StuckArrows;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.play.Brush;
import shrinkbeyond.play.LittleSigns;
import shrinkbeyond.play.PixelActions;

/** The messages between the game and the server. */
public final class Network {
	private static final SimpleChannel CHANNEL = ChannelBuilder.named(ShrinkBeyond.id("main"))
		.networkProtocolVersion(25)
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
		.addMain(Punch.class, ByteBufCodecs.BOOL.<RegistryFriendlyByteBuf>cast().map(Punch::new, Punch::sun), onServer((player, punch) -> SkyBodies.punch(player, punch.sun())))
		.addMain(Shove.class, StreamCodec.composite(ByteBufCodecs.FLOAT, Shove::x, ByteBufCodecs.FLOAT, Shove::z, Shove::new).<RegistryFriendlyByteBuf>cast(),
			onServer((player, shove) -> Plowing.shove(player, shove.x(), shove.z())))
		.addMain(WriteSign.class, StreamCodec.composite(
			PixelRegion.STREAM_CODEC, WriteSign::region, ByteBufCodecs.BOOL, WriteSign::front,
			ByteBufCodecs.stringUtf8(LittleSigns.LONGEST_LINE).apply(ByteBufCodecs.list(4)), WriteSign::lines, WriteSign::new
		), onServer((player, sign) -> LittleSigns.write(player, sign.region(), sign.front(), sign.lines())))
		.addMain(PickSlot.class, ByteBufCodecs.VAR_INT.<RegistryFriendlyByteBuf>cast().map(PickSlot::new, PickSlot::slot), onServer((player, pick) -> pick(player, pick.slot())))
		.clientbound()
		.addMain(EditSign.class, StreamCodec.composite(PixelRegion.STREAM_CODEC, EditSign::region, ByteBufCodecs.BOOL, EditSign::front, EditSign::new), (sign, context) -> {
			if (FMLEnvironment.dist == Dist.CLIENT) {
				LittleSignScreen.open(sign.region(), sign.front());
			}
		})
		.addMain(Travel.class, ByteBufCodecs.VAR_INT.<RegistryFriendlyByteBuf>cast().map(trip -> new Travel(Trip.values()[trip]), travel -> travel.trip().ordinal()), (travel, context) -> {
			if (FMLEnvironment.dist == Dist.CLIENT) {
				TravelView.start(travel.trip());
			}
		})
		.addMain(SkyRising.class, StreamCodec.composite(
			ByteBufCodecs.DOUBLE, SkyRising::x, ByteBufCodecs.DOUBLE, SkyRising::y, ByteBufCodecs.DOUBLE, SkyRising::z, ByteBufCodecs.BOOL, SkyRising::sun,
			SkyRising::new
		).<RegistryFriendlyByteBuf>cast(), (rising, context) -> {
			if (FMLEnvironment.dist == Dist.CLIENT) {
				GiantClient.skyRising(rising.x(), rising.y(), rising.z(), rising.sun());
			}
		})
		.addMain(StopEating.class, StreamCodec.unit(new StopEating()), (stop, context) -> {
			if (FMLEnvironment.dist == Dist.CLIENT) {
				GiantClient.stopEating();
			}
		})
		.addMain(Trophy.class, ByteBufCodecs.VAR_INT.<RegistryFriendlyByteBuf>cast().map(Trophy::new, Trophy::count), (trophy, context) -> {
			if (FMLEnvironment.dist == Dist.CLIENT) {
				TrophyShelf.show(trophy.count());
			}
		})
		.addMain(PlaceAbove.class, StreamCodec.composite(
			Identifier.STREAM_CODEC, PlaceAbove::biome, ByteBufCodecs.FLOAT, PlaceAbove::light, PlaceAbove::new
		).<RegistryFriendlyByteBuf>cast(), (place, context) -> {
			if (FMLEnvironment.dist == Dist.CLIENT) {
				OldPlace.recall(place.biome(), place.light());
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
		.addMain(Refused.class, StreamCodec.<RegistryFriendlyByteBuf, Refused>of(
			(buffer, refused) -> buffer.writeLongArray(refused.positions()), buffer -> new Refused(buffer.readLongArray())
		), (refused, context) -> Protection.receive(refused.positions()))
		.addMain(Shake.class, ByteBufCodecs.FLOAT.<RegistryFriendlyByteBuf>cast().map(Shake::new, Shake::strength), (shake, context) -> {
			if (FMLEnvironment.dist == Dist.CLIENT) {
				GiantClient.shake(shake.strength());
			}
		})
		.addMain(GiantWorld.class, StreamCodec.composite(
			ByteBufCodecs.BOOL, GiantWorld::sunGone, ByteBufCodecs.BOOL, GiantWorld::moonGone, ByteBufCodecs.BOOL, GiantWorld::stomping, ByteBufCodecs.BOOL, GiantWorld::frozen,
			GiantWorld::new
		).<RegistryFriendlyByteBuf>cast(), (world, context) -> SkyBodies.receive(world.sunGone(), world.moonGone(), world.stomping(), world.frozen()))
		.addMain(Settings.class, Settings.STREAM_CODEC, (settings, context) -> Settings.setOnClient(settings))
		.addMain(Globe.class, ByteBufCodecs.BYTE_ARRAY.<RegistryFriendlyByteBuf>cast().map(Globe::new, Globe::picture), (globe, context) -> {
			if (FMLEnvironment.dist == Dist.CLIENT) {
				OrbitView.paint(globe.picture());
			}
		})
		.addMain(FarLand.class, StreamCodec.composite(
			ByteBufCodecs.DOUBLE, FarLand::x, ByteBufCodecs.DOUBLE, FarLand::z, ByteBufCodecs.BYTE_ARRAY, FarLand::picture, FarLand::new
		).<RegistryFriendlyByteBuf>cast(), (land, context) -> {
			if (FMLEnvironment.dist == Dist.CLIENT) {
				OrbitView.farLand(land);
			}
		})
		.addMain(Space.class, StreamCodec.composite(
			ByteBufCodecs.DOUBLE, Space::x, ByteBufCodecs.DOUBLE, Space::z, ByteBufCodecs.FLOAT, Space::radius, ByteBufCodecs.FLOAT, Space::yaw,
			ByteBufCodecs.VAR_INT, Space::mode, ByteBufCodecs.BOOL, Space::arriving, Space::new
		).<RegistryFriendlyByteBuf>cast(), (space, context) -> {
			if (FMLEnvironment.dist == Dist.CLIENT) {
				OrbitView.update(space);
			}
		})
		.addMain(Titan.class, StreamCodec.<RegistryFriendlyByteBuf, Titan>of(
			(buffer, titan) -> buffer.writeUUID(titan.id()).writeDouble(titan.x()).writeDouble(titan.y()).writeDouble(titan.z())
				.writeFloat(titan.yaw()).writeFloat(titan.scale()).writeByte(titan.state()),
			buffer -> new Titan(buffer.readUUID(), buffer.readDouble(), buffer.readDouble(), buffer.readDouble(), buffer.readFloat(), buffer.readFloat(), buffer.readByte())
		), (titan, context) -> {
			if (FMLEnvironment.dist == Dist.CLIENT) {
				Titans.update(titan);
			}
		})
		.addMain(Hole.class, StreamCodec.composite(
			ByteBufCodecs.DOUBLE, Hole::x, ByteBufCodecs.DOUBLE, Hole::y, ByteBufCodecs.DOUBLE, Hole::z, ByteBufCodecs.BOOL, Hole::pulling, Hole::new
		).<RegistryFriendlyByteBuf>cast(), (hole, context) -> {
			if (FMLEnvironment.dist == Dist.CLIENT) {
				OrbitView.blackHole(hole);
			}
		})
		.addMain(Arrows.class, StreamCodec.<RegistryFriendlyByteBuf, Arrows>of(Network::writeArrows, Network::readArrows), (arrows, context) -> {
			if (FMLEnvironment.dist == Dist.CLIENT) {
				GiantArrows.update(arrows.entity(), arrows.spots());
			}
		})
		.build();

	private Network() {
	}

	/** The game only lets a player ask for a whole block, so this is how what they pick from little ones gets into their hand. */
	private static void pick(ServerPlayer player, int slot) {
		Inventory inventory = player.getInventory();
		if (slot >= Inventory.getSelectionSize() && slot < inventory.getNonEquipmentItems().size()) {
			inventory.pickSlot(slot);
			player.connection.send(new ClientboundSetHeldSlotPacket(inventory.getSelectedSlot()));
			player.inventoryMenu.broadcastChanges();
		}
	}

	/** A little sign is there for this player to write on. */
	public record EditSign(PixelRegion region, boolean front) {
	}

	/** What they wrote on it. */
	public record WriteSign(PixelRegion region, boolean front, List<String> lines) {
	}

	public record Dig(PixelRegion region) {
	}

	/** How many pixels wide a player wants to dig and build. */
	public record BrushSize(int size) {
	}

	public record Undo() {
	}

	/** A player wants what lies in this slot of their inventory in their hand. */
	public record PickSlot(int slot) {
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

	/** What the place a player in the gap got too small for was like, for a game that has no pictures of it. */
	public record PlaceAbove(Identifier biome, float light) {
	}

	/** What lives right now in the place a player got too small for. */
	public record Creatures(List<Creature> creatures) {
	}

	/** Where the holes in the block at this spot are now. None means they are all gone. */
	public record HoleChange(BlockPos pos, int block, long[] pixels) {
	}

	/** Someone floating in space hit the sun, or else the moon. */
	/** Blocks this player may not break, so that they stay solid to them. */
	public record Refused(long[] positions) {
	}

	public record Punch(boolean sun) {
	}

	/** What the land around one of the biggest giants looks like, further than they can see it block by block. */
	public record FarLand(double x, double z, byte[] picture) {
	}

	/** What the planet this player left looks like, packed. */
	public record Globe(byte[] picture) {
	}

	/**
	 * What a giant who outgrew the world needs to know: where the top of the planet is, its radius in blocks of the real
	 * world, which way they faced when they got there, what they are doing, and whether they only just arrived.
	 */
	public record Space(double x, double z, float radius, float yaw, int mode, boolean arriving) {
		public static final int STANDING = 0;
		public static final int DRIFTING = 1;
		public static final int LANDING = 2;
	}

	/** One of the biggest giants, for everyone who cannot see them the usual way: far away, or too big for the world. */
	public record Titan(UUID id, double x, double y, double z, float yaw, float scale, int state) {
		public static final int STANDING = 0;
		public static final int JUMPED = 1;
		public static final int GONE = 2;
	}

	/** A black hole near a drifting giant: which way it is from them, and whether it is pulling them in yet. */
	public record Hole(double x, double y, double z, boolean pulling) {
	}

	/** Where the arrows in a giant hit, in the order they came. Null for those nobody knows about. */
	public record Arrows(int entity, List<StuckArrows.Spot> spots) {
	}

	private static void writeArrows(RegistryFriendlyByteBuf buffer, Arrows arrows) {
		buffer.writeVarInt(arrows.entity());
		buffer.writeVarInt(arrows.spots().size());
		for (StuckArrows.Spot spot : arrows.spots()) {
			buffer.writeBoolean(spot != null);
			if (spot != null) {
				Vec3.STREAM_CODEC.encode(buffer, spot.at());
				Vec3.STREAM_CODEC.encode(buffer, spot.way());
			}
		}
	}

	private static Arrows readArrows(RegistryFriendlyByteBuf buffer) {
		int entity = buffer.readVarInt();
		int count = buffer.readVarInt();
		List<StuckArrows.Spot> spots = new ArrayList<>(count);
		for (int i = 0; i < count; i++) {
			spots.add(buffer.readBoolean() ? new StuckArrows.Spot(Vec3.STREAM_CODEC.decode(buffer), Vec3.STREAM_CODEC.decode(buffer)) : null);
		}
		return new Arrows(entity, spots);
	}

	/** Someone let go of the sun, or else the moon, here, and it is on its way home. */
	public record SkyRising(double x, double y, double z, boolean sun) {
	}

	/** The server will not let this player eat what they started on. */
	public record StopEating() {
	}

	/** A giant is walking into something, and which way they are pushing. */
	public record Shove(float x, float z) {
	}

	/** A giant stepped or landed nearby. */
	public record Shake(float strength) {
	}

	/** What the player's own game needs to know about the world to show it to giants. */
	public record GiantWorld(boolean sunGone, boolean moonGone, boolean stomping, boolean frozen) {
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

	/** To a player and everyone who can see them. */
	public static void sendToWatching(ServerPlayer player, Object message) {
		CHANNEL.send(message, PacketDistributor.TRACKING_ENTITY_AND_SELF.with(player));
	}

	public static void sendToAll(Object message) {
		CHANNEL.send(message, PacketDistributor.ALL.noArg());
	}
}
