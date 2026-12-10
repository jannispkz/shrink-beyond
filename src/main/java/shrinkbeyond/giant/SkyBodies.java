package shrinkbeyond.giant;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import shrinkbeyond.net.Network;

/**
 * Whoever floats off into space can punch the sun and the moon loose and carry them off. Without the sun it is night
 * everywhere, as it would be: the day sky is only sunlight in the air. The moon goes dark with it, and after a while it
 * gets so cold that it snows. Whoever puts the sun back, or lets go of it anywhere, or falls into a black hole, ends all
 * of that. With giant stomping turned off, neither comes loose.
 */
public final class SkyBodies {
	private static final int PUNCHES = 3;
	/** How long the sun or the moon takes to get home after someone has let go of it. */
	public static final int RISE_TICKS = 100;
	/** How long it takes without the sun until it is cold enough to snow. */
	public static final int FREEZE_AFTER = 20 * 60;
	/** Snow keeps falling for at least this long at a time while it is cold. */
	private static final int SNOWFALL = 20 * 60 * 10;
	/** How long a crack lasts before it has healed again. */
	private static final int PUNCH_WINDOW = 80;

	private static final SavedData.Factory<Gone> FACTORY = new SavedData.Factory<>(Gone::new, Gone::load, null);
	private static final String NAME = "shrinkbeyond_sky";

	/** The same on the server and in the player's own game, which is told by the server. */
	private static volatile boolean sunGone;
	private static volatile boolean moonGone;
	private static volatile boolean frozen;

	/** The sun and the moon on their way up: how long until they arrive, and who let go of them. */
	private static final Homeward SUN_HOMEWARD = new Homeward(true);
	private static final Homeward MOON_HOMEWARD = new Homeward(false);

	private static final Map<UUID, Punching> PUNCHING = new HashMap<>();

	private record Punching(boolean sun, int punches, long until) {
	}

	private static final class Homeward {
		private final boolean sun;
		private int left;
		private Component releasedBy = Component.empty();

		private Homeward(boolean sun) {
			this.sun = sun;
		}

		private void tick(MinecraftServer server) {
			if (this.left == 1) {
				this.arrive(server);
			} else if (this.left > 1) {
				this.left--;
			}
		}

		private void arrive(MinecraftServer server) {
			if (this.left == 0) {
				return;
			}
			this.left = 0;
			if (isGone(this.sun)) {
				setGone(server, this.sun, false);
				announce(server, Component.translatable("message.shrinkbeyond." + (this.sun ? "sun" : "moon") + "_back", this.releasedBy));
			}
		}
	}

	private SkyBodies() {
	}

	public static void register() {
		MinecraftForge.EVENT_BUS.addListener((ServerStartedEvent event) -> {
			Gone gone = gone(event.getServer());
			sunGone = gone.sun;
			moonGone = gone.moon;
		});
		// Neither gets lost because the world was closed while it was on its way.
		MinecraftForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
			SUN_HOMEWARD.arrive(event.getServer());
			MOON_HOMEWARD.arrive(event.getServer());
		});
		MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
			sunGone = false;
			moonGone = false;
			frozen = false;
			PUNCHING.clear();
		});
		MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent.Post event) -> tick(event.getServer()));
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
			if (event.getEntity() instanceof ServerPlayer player) {
				tell(player);
			}
		});
	}

	public static boolean isGone(boolean sun) {
		return sun ? sunGone : moonGone;
	}

	/** Whether it snows here because the sun is gone. Only the overworld has weather to speak of, space has none. */
	public static boolean isSnowing(Level level) {
		return frozen && level.dimension() == Level.OVERWORLD;
	}

	private static void tick(MinecraftServer server) {
		ServerLevel overworld = server.overworld();
		SUN_HOMEWARD.tick(server);
		MOON_HOMEWARD.tick(server);
		Frost.thaw(overworld);
		if (server.getTickCount() % 20 != 0) {
			return;
		}
		boolean cold = sunGone && overworld.getGameTime() - gone(server).sunSince >= FREEZE_AFTER;
		if (cold != frozen) {
			frozen = cold;
			tellEveryone(server);
			if (!cold) {
				overworld.setWeatherParameters(SNOWFALL, 0, false, false);
			}
		}
		if (cold && !overworld.getLevelData().isRaining()) {
			overworld.setWeatherParameters(0, SNOWFALL, true, false);
		}
	}

	/** What the server said, in the player's own game. */
	public static void receive(boolean sun, boolean moon, boolean stomping, boolean cold) {
		sunGone = sun;
		moonGone = moon;
		frozen = cold;
		Crushing.setAllowedOnClient(stomping);
	}

	public static void forgetOnClient() {
		receive(false, false, true, false);
	}

	static void tellEveryone(MinecraftServer server) {
		server.getPlayerList().getPlayers().forEach(SkyBodies::tell);
	}

	private static void tell(ServerPlayer player) {
		Network.sendTo(player, new Network.GiantWorld(sunGone, moonGone, player.level().getGameRules().getBoolean(GiantContent.STOMPING), frozen));
	}

	public static boolean hasSky(Level level) {
		return level.dimensionType().hasSkyLight() && !level.dimensionType().hasFixedTime();
	}

	static boolean isOpen(Level level, Vec3 from, Vec3 direction) {
		for (double distance = 1.0; distance < 160.0; distance += 0.5) {
			BlockPos pos = BlockPos.containing(from.add(direction.scale(distance)));
			if (pos.getY() >= level.getMaxBuildHeight() || !level.isLoaded(pos)) {
				return true;
			}
			if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
				return false;
			}
		}
		return true;
	}

	public static void punch(ServerPlayer player, boolean sun) {
		if (!player.isSpectator() && !isGone(sun)) {
			Orbit.punchable(player, sun).ifPresent(spot -> loosen(player, sun, spot));
		}
	}

	/** One punch that landed. The third one knocks it loose. */
	public static void loosen(ServerPlayer player, boolean sun, Vec3 spot) {
		ServerLevel level = player.serverLevel();
		long now = level.getGameTime();
		Punching before = PUNCHING.get(player.getUUID());
		int punches = before != null && before.sun == sun && now < before.until ? before.punches + 1 : 1;
		String name = sun ? "sun" : "moon";

		// On the side that was hit.
		Vec3 near = spot.add(player.getEyePosition().subtract(spot).normalize().scale(Orbit.bodyWidth(sun) * 0.6));
		Stomping.particles(level, sun ? ParticleTypes.FLAME : ParticleTypes.END_ROD, near, 15 * punches, 1.0, 0.15);
		level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 3.0F, 0.5F);
		level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 3.0F, 0.5F);
		// Where friends have asked giants to leave things alone, it holds.
		if (punches < PUNCHES || !Crushing.isAllowed(level)) {
			PUNCHING.put(player.getUUID(), new Punching(sun, punches, now + PUNCH_WINDOW));
			return;
		}

		PUNCHING.remove(player.getUUID());
		setGone(player.server, sun, true);
		ItemStack taken = new ItemStack(sun ? GiantContent.SUN_ITEM.get() : GiantContent.MOON_ITEM.get());
		if (!player.getInventory().add(taken)) {
			player.drop(taken, false);
		}
		announce(player.server, Component.translatable("message.shrinkbeyond." + name + "_taken", player.getDisplayName()));
	}

	static void putBack(ServerPlayer player, boolean sun, ItemStack stack) {
		String name = sun ? "sun" : "moon";
		if (!isGone(sun)) {
			return;
		}
		stack.consume(1, player);
		setGone(player.server, sun, false);
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 3.0F, 0.8F);
		announce(player.server, Component.translatable("message.shrinkbeyond." + name + "_back", player.getDisplayName()));
	}

	/** Someone let go of the sun or the moon here. It goes home by itself, which takes a moment. */
	static boolean release(ServerPlayer player, Vec3 spot, boolean sun) {
		Homeward homeward = sun ? SUN_HOMEWARD : MOON_HOMEWARD;
		if (homeward.left > 0) {
			return false;
		}
		homeward.left = RISE_TICKS;
		homeward.releasedBy = player.getDisplayName();
		ServerLevel level = player.serverLevel();
		for (ServerPlayer watching : level.players()) {
			Network.sendTo(watching, new Network.SkyRising(spot.x, spot.y, spot.z, sun));
		}
		level.playSound(null, spot.x, spot.y, spot.z, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 8.0F, sun ? 0.5F : 0.8F);
		level.playSound(null, spot.x, spot.y, spot.z, sun ? SoundEvents.FIRECHARGE_USE : SoundEvents.TRIDENT_RIPTIDE_1.value(), SoundSource.BLOCKS, 8.0F, 0.5F);
		return true;
	}

	/** Whatever is thrown out of the world finds its own way home. */
	static void fellOut(MinecraftServer server, boolean sun) {
		if (isGone(sun)) {
			setGone(server, sun, false);
			announce(server, Component.translatable("message.shrinkbeyond." + (sun ? "sun" : "moon") + "_returned"));
		}
	}

	/**
	 * A black hole puts the sun and the moon back where they belong, whoever had them. What anyone still carries of them
	 * goes too, or there would be two.
	 */
	public static void bringBack(MinecraftServer server) {
		fellOut(server, true);
		fellOut(server, false);
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			Inventory inventory = player.getInventory();
			for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
				ItemStack stack = inventory.getItem(slot);
				if (stack.is(GiantContent.SUN_ITEM.get()) || stack.is(GiantContent.MOON_ITEM.get())) {
					inventory.setItem(slot, ItemStack.EMPTY);
				}
			}
		}
	}

	private static void announce(MinecraftServer server, Component message) {
		server.getPlayerList().broadcastSystemMessage(message, false);
	}

	private static void setGone(MinecraftServer server, boolean sun, boolean value) {
		Gone gone = gone(server);
		if (sun) {
			sunGone = value;
			gone.sun = value;
			gone.sunSince = server.overworld().getGameTime();
		} else {
			moonGone = value;
			gone.moon = value;
		}
		gone.setDirty();
		tellEveryone(server);
	}

	private static Gone gone(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
	}

	private static final class Gone extends SavedData {
		private boolean sun;
		private boolean moon;
		private long sunSince;

		private static Gone load(CompoundTag tag, HolderLookup.Provider registries) {
			Gone gone = new Gone();
			gone.sun = tag.getBoolean("sun");
			gone.moon = tag.getBoolean("moon");
			gone.sunSince = tag.getLong("sun_since");
			return gone;
		}

		@Override
		public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
			tag.putBoolean("sun", this.sun);
			tag.putBoolean("moon", this.moon);
			tag.putLong("sun_since", this.sunSince);
			return tag;
		}
	}
}
