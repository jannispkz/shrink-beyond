package shrinkbeyond.giant;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Leashable;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import shrinkbeyond.net.Network;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.size.TinySize;

/**
 * What happens around a giant: every step thuds, and landing from a jump hits like a bomb and leaves prints. The further
 * they fall, the harder they hit. Walking leaves the ground alone, or the world would be full of dents.
 */
public final class Stomping {
	/**
	 * One step every this many blocks, times the size: the same steps the game itself counts for footsteps. The bigger
	 * someone is, the longer each step takes.
	 */
	private static final double STRIDE = 1.0 / 0.6;
	/** Dropping further than this, times the size, shakes the ground. A jump is enough, a step down off a ledge is not. */
	private static final double HARD_LANDING = 0.3;
	/** However far the fall, a crater gets no wider and no deeper than this, or the game would stall on it. */
	private static final double WIDEST_CRATER = 48.0;
	private static final int DEEPEST_CRATER = 10;
	/** The very biggest step off hills all the time. A drop this far, times their size, is no step. */
	private static final double LONG_DROP = 0.5;
	/** Ores and deep stone go with the rest of the ground. Only things like obsidian stay. */
	private static final float TOO_HARD_TO_DIG = 30.0F;
	/** How big a giant the world feels land when one of the very biggest jumps. All of them would leave nothing standing for miles. */
	private static final double COLOSSAL_STOMP = 40.0;
	private static final int MOST_THROWN_FROM_CRATERS = 40;

	private static final Map<UUID, Walk> WALKS = new HashMap<>();

	private static final class Walk {
		private Vec3 last;
		private double walked;
		private double highest;
		/** Where they last stood. Whoever got higher than that jumped, whoever only fell stepped off something. */
		private double stood;
		private boolean airborne;
		private boolean left;
		/** How deep the crater was that has just opened under them, and how long they have to sink into it. */
		private int dug;
		private int sinking;

		private Walk(Vec3 start) {
			this.last = start;
			this.highest = start.y;
			this.stood = start.y;
		}

		private void rest(Vec3 position) {
			this.airborne = false;
			this.highest = position.y;
			this.stood = position.y;
		}
	}

	private Stomping() {
	}

	public static void register() {
		MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent.Post event) -> {
			event.getServer().getPlayerList().getPlayers().forEach(Stomping::tick);
			event.getServer().getPlayerList().getPlayers().forEach(Protection::tick);
			Collapse.tick();
			Earthworks.tick();
			if (event.getServer().getTickCount() % 20 == 0) {
				event.getServer().getAllLevels().forEach(Footprints::heal);
			}
		});
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
			WALKS.remove(event.getEntity().getUUID());
			Protection.forget(event.getEntity());
		});
		MinecraftForge.EVENT_BUS.addListener((LivingEvent.LivingJumpEvent event) -> {
			Walk walk = WALKS.get(event.getEntity().getUUID());
			if (walk != null && event.getEntity() instanceof ServerPlayer player && GiantSize.isGiant(player)) {
				// Whoever keeps hopping can land and take off again between two looks at them. That landing counts too.
				if (walk.airborne) {
					touchDown(player, walk);
				}
				walk.rest(player.position());
				walk.airborne = true;
			}
		});
		// Before the world is saved, or what is on its way down would be lost with what it held.
		MinecraftForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> finishWork());
		MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
			WALKS.clear();
			Collapse.forgetAll();
			Earthworks.forgetAll();
			Protection.forgetAll();
		});
	}

	/** Brings down what is still falling, and leaves what was dug but not yet given. */
	public static void finishWork() {
		Collapse.finishAll();
		Earthworks.finishAll();
	}

	/** Whoever is moved somewhere else did not walk or fall there. */
	static void forget(ServerPlayer player) {
		WALKS.remove(player.getUUID());
	}

	public static void tick(ServerPlayer player) {
		if (!GiantSize.isGiant(player) || player.isSpectator() || !player.isAlive()) {
			WALKS.remove(player.getUUID());
			return;
		}
		double scale = GiantSize.scaleOf(player);
		boolean careful = Company.isCareful(player);
		if (isBreaking(player) && (!careful || GiantSize.isChanging(player))) {
			if (GiantSize.isBursting(player)) {
				Crushing.crushAround(player);
			} else if (!GiantSize.isChanging(player) && !GiantSize.isColossal(player)) {
				Crushing.tearLeaves(player);
			}
		}

		Vec3 position = player.position();
		Walk walk = WALKS.computeIfAbsent(player.getUUID(), id -> new Walk(position));
		Vec3 way = position.subtract(walk.last);
		double moved = way.horizontalDistance();
		walk.last = position;
		walk.sinking = Math.max(0, walk.sinking - 1);
		// Those who walk through walls must not end up inside one that is protected.
		if (isBreaking(player) && GiantSize.isHuge(player) && !GiantSize.isColossal(player) && !GiantSize.isChanging(player)
			&& moved <= scale * 4.0 + 8.0) {
			Protection.watch(player, way);
		}
		// Past halfway to the second size, they are too heavy for ice. Falling through it is no stomp.
		if (scale > GiantSize.BIG * 1.5 && isBreaking(player) && !careful && !player.getAbilities().flying && ThinIce.crack(player, way)) {
			walk.sinking = 100;
			walk.dug = 32;
		}
		// Teleported, growing, flying and swimming are not walking.
		if (moved > scale * 4.0 + 8.0
			|| GiantSize.isChanging(player)
			|| player.getAbilities().flying
			|| player.isFallFlying()
			|| player.getFluidHeight(FluidTags.WATER) > scale * 0.5) {
			walk.rest(position);
			return;
		}
		if (!player.onGround()) {
			walk.highest = Math.max(walk.highest, position.y);
			walk.airborne = true;
			return;
		}

		if (!walk.airborne || !touchDown(player, walk)) {
			walk.walked += moved;
			if (walk.walked >= scale * STRIDE) {
				walk.walked = 0.0;
				walk.left = !walk.left;
				step(player, walk.left);
			}
		}
		walk.rest(position);
	}

	/** The giant is back on the ground after being in the air. Returns whether they came down hard. */
	private static boolean touchDown(ServerPlayer player, Walk walk) {
		double fall = walk.highest - player.getY();
		boolean rose = walk.highest - walk.stood > 1.0;
		// Sinking into what they have just dug out from under themselves is not another fall.
		if (walk.sinking > 0 && !rose && fall <= walk.dug + 1.5) {
			walk.sinking = 0;
			return false;
		}
		// The biggest never jump high for their size, but what comes down is all of them.
		// The server does not notice every take-off, so what counts is that they rose.
		double scale = GiantSize.scaleOf(player);
		boolean stomp = GiantSize.isColossal(player) && fall > 1.0 && (rose || fall >= scale * LONG_DROP);
		if (!stomp && fall < scale * HARD_LANDING) {
			return false;
		}
		// Crouching down off a ledge is a careful step, not a jump.
		if (Company.isCareful(player) && !rose && fall <= player.maxUpStep() + 0.5) {
			return false;
		}
		walk.dug = land(player, fall, stomp);
		walk.sinking = 40;
		return true;
	}

	static boolean isBreaking(ServerPlayer giant) {
		return giant.mayBuild() && Crushing.isAllowed(giant.level());
	}

	public static void step(ServerPlayer giant, boolean left) {
		ServerLevel level = giant.serverLevel();
		double scale = GiantSize.scaleOf(giant);
		Vec3 foot = foot(giant, left, scale);
		boolean huge = scale > GiantSize.BIG;
		level.playSound(null, foot.x, foot.y, foot.z, SoundEvents.RAVAGER_STEP, SoundSource.PLAYERS, (float) (scale / 4.0), huge ? 0.5F : 0.7F);
		if (huge) {
			level.playSound(null, foot.x, foot.y, foot.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.0F, 0.5F);
		}
		shake(level, giant, foot, (float) (0.5 * scale / GiantSize.HUGE), scale * 3.0 + 8.0);
		dust(level, foot, (int) (scale * 3.0), scale * 0.12);

		// To the very biggest, everyone and their house is a crumb that fits inside a foot. Nothing happens to them.
		// Nor to anything under someone who crouches and watches where they put their feet.
		if (GiantSize.isColossal(giant) || Company.isCareful(giant)) {
			return;
		}
		AABB under = new AABB(foot, foot).inflate(scale * 0.18, 0.0, scale * 0.18).expandTowards(0.0, scale * 0.3, 0.0).expandTowards(0.0, -1.0, 0.0);
		for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, under, victim -> canSquish(giant, victim))) {
			hurt(giant, victim, 1.0F, scale);
		}
		if (isBreaking(giant) && GiantSize.isHuge(giant)) {
			Crushing.stepOn(giant, under);
		}
	}

	/** Where the left or right foot is. */
	private static Vec3 foot(ServerPlayer giant, boolean left, double scale) {
		float yaw = giant.getYRot() * Mth.DEG_TO_RAD;
		Vec3 right = new Vec3(-Mth.cos(yaw), 0.0, -Mth.sin(yaw));
		return giant.position().add(right.scale((left ? -0.12 : 0.12) * scale));
	}

	private static int depth(double scale) {
		return Math.max(3, (int) Math.round(scale * 0.375));
	}

	public static void land(ServerPlayer giant, double fall) {
		land(giant, fall, false);
	}

	/**
	 * @param stomp whether one of the biggest giants jumped or fell far, which the world gets to feel in full
	 * @return how deep the crater is that opened
	 */
	public static int land(ServerPlayer giant, double fall, boolean stomp) {
		ServerLevel level = giant.serverLevel();
		// Otherwise what comes down is the part of the giant that bumps into the world.
		double scale = stomp ? COLOSSAL_STOMP : GiantSize.bodyScale(giant);
		if (!stomp) {
			fall *= scale / GiantSize.scaleOf(giant);
		}
		// How far they fell, measured against their own size.
		double drop = fall / scale;
		double radius = Math.min(WIDEST_CRATER, scale * (0.15 + 0.5 * Math.sqrt(drop)));
		Vec3 middle = giant.position();
		if (GiantSize.scaleOf(giant) > GiantSize.BIG * 1.01) {
			level.playSound(null, middle.x, middle.y, middle.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, (float) (GiantSize.scaleOf(giant) / 4.0), 0.6F);
		} else {
			// The first size is heavy, but nothing blows up under it.
			level.playSound(null, middle.x, middle.y, middle.z, SoundEvents.RAVAGER_STEP, SoundSource.PLAYERS, 1.5F, 0.6F);
		}
		shake(level, giant, middle, (float) (1.5 * scale / GiantSize.HUGE), radius * 4.0 + 8.0);
		for (int i = 0; i < 24; i++) {
			double angle = i * Math.PI / 12.0;
			Vec3 spot = middle.add(Math.cos(angle) * radius * 0.8, 0.2, Math.sin(angle) * radius * 0.8);
			particles(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, spot, 2, 0.3, 0.02);
		}
		dust(level, middle, (int) (radius * 30.0), radius * 0.5);
		// The very biggest come down every time they step off a hill. The world would not survive a walk.
		if (GiantSize.isColossal(giant) && !stomp) {
			return 0;
		}

		double reach = radius * 2.0;
		AABB around = new AABB(middle, middle).inflate(reach, scale * 0.5, reach);
		for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, around, victim -> canSquish(giant, victim))) {
			Vec3 away = victim.position().subtract(middle).multiply(1.0, 0.0, 1.0);
			float strength = (float) (1.0 - away.length() / reach);
			if (strength <= 0.0F) {
				continue;
			}
			hurt(giant, victim, strength, scale);
			Vec3 push = away.normalize().scale(1.2 * strength);
			victim.push(push.x, 0.3 + 0.5 * strength, push.z);
			victim.hurtMarked = true;
		}

		int depth = 0;
		if (isBreaking(giant)) {
			trample(giant, (float) fall, scale);
			if (GiantSize.isHuge(giant)) {
				Crushing.smash(giant, radius, scale);
				depth = crater(giant, radius, drop);
			}
			// Feet that big leave no prints. The crater is the print.
			for (boolean left : stomp ? new boolean[0] : new boolean[] {true, false}) {
				Footprints.stamp(giant, foot(giant, left, scale), giant.getYRot(), scale, depth(scale) + 2);
			}
		}
		return depth;
	}

	/** A jump onto a field turns it back into dirt, as wide as the giant's feet. */
	private static void trample(ServerPlayer giant, float fall, double scale) {
		ServerLevel level = giant.serverLevel();
		int reach = Math.max(1, (int) (scale * 0.3));
		BlockPos middle = BlockPos.containing(giant.getX(), giant.getY() - 0.2, giant.getZ());
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-reach, -1, -reach), middle.offset(reach, 0, reach))) {
			BlockState state = level.getBlockState(pos);
			if (state.is(Blocks.FARMLAND)
				&& Crushing.mayBreak(giant, pos)
				// The game only tramples small drops some of the time, which would leave a patchwork.
				&& ForgeHooks.onFarmlandTrample(level, pos, Blocks.DIRT.defaultBlockState(), Math.max(fall, 1.5F), giant)) {
				FarmBlock.turnToDirt(giant, state, level, pos);
			}
		}
	}

	/** Digs a bowl into the ground and throws some of it out around the edge. */
	private static int crater(ServerPlayer giant, double radius, double drop) {
		// A jump leaves a shallow bowl. A long fall punches further into the ground.
		int bowl = (int) Math.min(3L, Math.round(radius / 5.0));
		int deepest = Math.min(DEEPEST_CRATER, bowl + (int) Math.round(2.5 * Math.max(0.0, Math.sqrt(drop) - 1.0)));
		if (deepest < 1) {
			return 0;
		}
		ServerLevel level = giant.serverLevel();
		RandomSource random = level.random;
		Vec3 from = giant.position();
		BlockPos middle = BlockPos.containing(from.x, from.y - 0.5, from.z);
		int reach = Mth.ceil(radius);
		List<int[]> within = new ArrayList<>();
		for (int x = -reach; x <= reach; x++) {
			for (int z = -reach; z <= reach; z++) {
				if (x * x + z * z <= radius * radius) {
					within.add(new int[] {x, z});
				}
			}
		}
		// From the middle out, so that the ground goes from under them first.
		within.sort(Comparator.comparingInt(column -> column[0] * column[0] + column[1] * column[1]));
		int[] thrown = {0};
		List<IntSupplier> columns = new ArrayList<>(within.size());
		for (int[] column : within) {
			double distance = (column[0] * column[0] + column[1] * column[1]) / (radius * radius);
			int depth = (int) Math.round(deepest * (1.0 - distance) + random.nextDouble() * 0.6 - 0.3);
			if (depth > 0) {
				int x = middle.getX() + column[0];
				int z = middle.getZ() + column[1];
				columns.add(() -> digColumn(giant, new BlockPos(x, middle.getY(), z), depth, reach, from, thrown));
			}
		}
		Earthworks.start(giant, false, columns);
		return deepest;
	}

	/**
	 * @param at where the column is, at the height of the ground under the giant
	 * @return how much work that was
	 */
	private static int digColumn(ServerPlayer giant, BlockPos at, int depth, int reach, Vec3 from, int[] thrown) {
		ServerLevel level = giant.serverLevel();
		if (!level.isLoaded(at)) {
			return 1;
		}
		RandomSource random = level.random;
		int work = 6;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(at.getX(), at.getY() + 3, at.getZ());
		if (isOpen(level, pos)) {
			while (pos.getY() > at.getY() - 3 && isOpen(level, pos)) {
				pos.setY(pos.getY() - 1);
			}
		} else {
			// The rim of an older crater is higher than the giant who stands in it. The top of it is what goes.
			int highest = pos.getY() + reach;
			while (pos.getY() < highest && !isOpen(level, pos)) {
				pos.move(0, 1, 0);
				work++;
			}
			// A hill with no top in sight is no rim, and digging into the middle of it would leave a hollow inside.
			if (!isOpen(level, pos)) {
				return work;
			}
			pos.move(0, -1, 0);
		}
		for (int i = 0; i < depth; i++) {
			BlockState state = level.getBlockState(pos);
			if (!isDiggable(level, pos, state) || !Crushing.mayBreak(giant, pos)) {
				break;
			}
			work += Earthworks.TAKEN;
			BlockState material = Pixels.mainMaterial(level, pos, state);
			if (material.is(Tags.Blocks.ORES)) {
				// Nobody loses what was in the ground. It lies in the crater afterwards.
				level.destroyBlock(pos, true, giant);
			} else if (i == 0 && thrown[0] < MOST_THROWN_FROM_CRATERS && random.nextInt(6) == 0 && !state.hasBlockEntity() && state.isCollisionShapeFullBlock(level, pos)) {
				thrown[0]++;
				Collapse.throwAway(level, pos.immutable(), state, from);
			} else {
				if (random.nextInt(12) == 0) {
					level.levelEvent(2001, pos, Block.getId(material));
				}
				level.setBlock(pos, state.getFluidState().createLegacyBlock(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
			}
			pos.setY(pos.getY() - 1);
		}
		return work;
	}

	private static boolean isOpen(ServerLevel level, BlockPos pos) {
		return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
	}

	private static boolean isDiggable(ServerLevel level, BlockPos pos, BlockState state) {
		float hardness = state.getDestroySpeed(level, pos);
		if (hardness < 0.0F || hardness >= TOO_HARD_TO_DIG) {
			return false;
		}
		// Dug ground has its pixels to keep track of, but is ground all the same.
		if (state.getBlock() instanceof PixelBlock) {
			return Crushing.isGround(state, level, pos);
		}
		return !state.hasBlockEntity() && (Crushing.isGround(state, level, pos) || Crushing.isCrushable(state, level, pos));
	}

	/** Giants only squash what is a lot smaller than they are, and never their own pets or what they have on a lead. */
	private static boolean canSquish(ServerPlayer giant, LivingEntity victim) {
		if (!Crushing.isAllowed(giant.level()) || victim == giant || !victim.isAlive() || victim.isSpectator() || victim instanceof Player player && player.isCreative()) {
			return false;
		}
		if (victim instanceof ArmorStand || giant.hasIndirectPassenger(victim)) {
			return false;
		}
		// Friends nobody can hurt are not thrown around either.
		if (victim instanceof Player friend && (!giant.canHarmPlayer(friend) || !giant.server.isPvpAllowed())) {
			return false;
		}
		if (victim instanceof OwnableEntity pet && giant.getUUID().equals(pet.getOwnerUUID())) {
			return false;
		}
		// Following on its lead, an animal walks right between their feet.
		if (victim instanceof Leashable led && led.getLeashHolder() == giant) {
			return false;
		}
		return GiantSize.height(victim) < GiantSize.height(giant) * 0.3;
	}

	private static void hurt(ServerPlayer giant, LivingEntity victim, float strength, double scale) {
		// Nobody who is tiny gets up from that.
		double damage = TinySize.isTiny(victim) ? 1000.0 : scale * (victim instanceof Player ? 0.75 : 1.2);
		Holder<DamageType> stomp = giant.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(GiantContent.STOMP);
		victim.hurt(new DamageSource(stomp, giant), (float) damage * strength);
	}

	/** Shakes the view of everyone nearby, and a little of the giant's own. */
	static void shake(ServerLevel level, ServerPlayer giant, Vec3 from, float strength, double range) {
		for (ServerPlayer player : level.players()) {
			double distance = player.position().distanceTo(from);
			// Their own steps reach the biggest giants from a long way down.
			float felt = player == giant ? Math.min(0.3F, strength * 0.4F) : (float) (strength * (1.0 - distance / range) * 2.0);
			if (felt > 0.02F) {
				Network.sendTo(player, new Network.Shake(felt));
			}
		}
	}

	private static void dust(ServerLevel level, Vec3 at, int count, double spread) {
		BlockPos below = BlockPos.containing(at.x, at.y - 0.5, at.z);
		BlockState state = level.getBlockState(below);
		if (!state.isAir()) {
			particles(level, new BlockParticleOption(ParticleTypes.BLOCK, state), at.add(0.0, 0.1, 0.0), count, spread, 0.15);
		}
	}

	/** Seen from further away than usual, because giants stand a long way from their own feet. */
	static void particles(ServerLevel level, ParticleOptions particle, Vec3 at, int count, double spread, double speed) {
		for (ServerPlayer player : level.players()) {
			level.sendParticles(player, particle, true, at.x, at.y, at.z, count, spread, spread * 0.3, spread, speed);
		}
	}
}
