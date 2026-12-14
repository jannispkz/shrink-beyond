package shrinkbeyond.play;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.advancements.triggers.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.attribute.BedRule;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StrawBedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.SleepingLocationCheckEvent;
import net.minecraftforge.common.util.Result;
import net.minecraftforge.eventbus.api.listener.Priority;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.circuit.Hidden;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.giant.Protection;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.size.TinySize;
import shrinkbeyond.size.TinyVoices;

/**
 * A bed made of two pixels. Someone tiny sleeps in it and wakes up by it again, by the rules of a big one. Where one
 * sleeps is the block the head of the bed is in. Whoever dies with such a home wakes up tiny beside it, as nobody
 * bigger fits into a house that has one.
 */
public final class LittleBeds {
	/** How high above the bed a sleeper lies, in pixels, as high as on a big bed in blocks. */
	private static final double LYING = 0.125;
	/** The power of the blast where beds do not work, in the hidden world where a pixel is a block. */
	private static final float BLAST = 5.0F;
	/** The pixels around a bed where someone can wake up, the sides first. */
	private static final int[][] AROUND = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}, {-1, -1}, {1, -1}, {-1, 1}, {1, 1}};
	private static final String HOME = "shrinkbeyond:home";
	/** Who is coming back by a little home right now, and is made tiny once they are there. */
	private static final Set<UUID> WAKING = new HashSet<>();

	private LittleBeds() {
	}

	static void register() {
		// Before tiny armour comes off anyone who is not tiny, see TinyGear.
		PlayerEvent.PlayerRespawnEvent.BUS.addListener(Priority.HIGH, event -> {
			if (event.getEntity() instanceof ServerPlayer player && WAKING.remove(player.getUUID())) {
				wakeTiny(player);
			}
		});
		SleepingLocationCheckEvent.BUS.addListener(event -> {
			if (bedUnder(event.getEntity(), event.getSleepingLocation()) != null) {
				event.setResult(Result.ALLOW);
			}
		});
	}

	private static boolean isHead(Pixel pixel) {
		return pixel.isBuilt() && pixel.state().getBlock() instanceof AbstractBedBlock && pixel.state().getValue(AbstractBedBlock.PART) == BedPart.HEAD;
	}

	/** Whether the head of a little bed is in this block. */
	public static boolean hasBed(BlockGetter level, BlockPos pos) {
		return head(level, pos, Vec3.atCenterOf(pos)) != null;
	}

	/** The head of the little bed in this block that is closest to a spot, or null. */
	@Nullable
	private static PixelRegion head(BlockGetter level, BlockPos pos, Vec3 near) {
		if (!(level.getBlockEntity(pos) instanceof PixelBlockEntity pixels)) {
			return null;
		}
		PixelGrid grid = pixels.grid();
		PixelRegion closest = null;
		double distance = Double.MAX_VALUE;
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			if (isHead(grid.pixel(i))) {
				PixelRegion region = new PixelRegion(pos, i, 1);
				double away = region.box().getCenter().distanceToSqr(near);
				if (away < distance) {
					closest = region;
					distance = away;
				}
			}
		}
		return closest;
	}

	/** The head of the little bed this one lies in, or null. */
	@Nullable
	private static PixelRegion bedUnder(LivingEntity sleeper, BlockPos pos) {
		if (!(sleeper.level().getBlockEntity(pos) instanceof PixelBlockEntity pixels)) {
			return null;
		}
		PixelRegion closest = null;
		// Further off than this, it is another bed than the one they went to sleep in.
		double distance = Math.pow(0.9 / PixelGrid.SIZE, 2);
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			if (isHead(pixels.grid().pixel(i))) {
				PixelRegion head = new PixelRegion(pos, i, 1);
				double away = lying(sleeper, head, pixels.grid().get(i)).distanceToSqr(sleeper.position());
				if (away < distance) {
					closest = head;
					distance = away;
				}
			}
		}
		return closest;
	}

	/**
	 * Where the game has to think someone is to draw them in this bed. It draws them from their feet towards the head of
	 * the bed. That is a little less than half the way along it, so that two beds with their feet together are not the same.
	 */
	private static Vec3 lying(LivingEntity sleeper, PixelRegion head, BlockState bed) {
		// The pillow of a straw bed is higher than what they lie on.
		double height = bed.setValue(AbstractBedBlock.PART, BedPart.FOOT).getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).max(Direction.Axis.Y);
		double back = 1.42 * TinySize.scaleOf(sleeper) - (sleeper.getEyeHeight(Pose.STANDING) - 0.1F);
		Vec3 pixel = head.box().getCenter();
		return new Vec3(pixel.x, head.box().minY + (height + LYING) / PixelGrid.SIZE, pixel.z).relative(bed.getValue(AbstractBedBlock.FACING), -back);
	}

	/** Which way the head of someone in a little bed points, or null when they are not in one. */
	@Nullable
	public static Direction headTowards(LivingEntity sleeper, BlockPos pos) {
		PixelRegion head = bedUnder(sleeper, pos);
		return head == null ? null : state(sleeper.level(), head).getValue(AbstractBedBlock.FACING);
	}

	private static BlockState state(Level level, PixelRegion region) {
		return new PixelLevel(level).pixel(region.first()).state();
	}

	// Sleeping

	/** Someone tiny uses either half of a little bed. */
	static void use(ServerPlayer player, PixelRegion region, BlockState state) {
		ServerLevel level = player.level();
		PixelRegion head = region;
		if (state.getValue(AbstractBedBlock.PART) != BedPart.HEAD) {
			head = PixelRegion.of(region.first().relative(state.getValue(AbstractBedBlock.FACING)));
			BlockState there = state(level, head);
			if (!there.is(state.getBlock()) || there.getValue(AbstractBedBlock.PART) != BedPart.HEAD) {
				return;
			}
			state = there;
		}
		BedRule rule = ((AbstractBedBlock) state.getBlock()).getBedRule(level, head.pos());
		if (rule.destroyOnUse()) {
			rule.errorMessage().ifPresent(player::sendOverlayMessage);
			// A blast takes blocks with it, so it is asked for the way digging is.
			BlockPos foot = head.first().relative(state.getValue(AbstractBedBlock.FACING).getOpposite());
			if (!Protection.letsChange(player, head.pos()) || !Protection.letsChange(player, PixelLevel.blockOf(foot))) {
				return;
			}
			if (state.getBlock() instanceof StrawBedBlock) {
				fallApart(level, head, foot);
			} else {
				blowUp(level, head, foot);
			}
			return;
		}
		if (state.getValue(AbstractBedBlock.OCCUPIED) && hasSleeper(level, head)) {
			player.sendOverlayMessage(Component.translatable("block.minecraft.bed.occupied"));
			return;
		}
		Player.BedSleepingProblem problem = problem(player, head, state, rule);
		if (problem != null) {
			if (problem.message() != null) {
				player.sendOverlayMessage(problem.message());
			}
			return;
		}

		setOccupied(level, head, true);
		Vec3 spot = lying(player, head, state);
		player.teleportTo(spot.x, spot.y, spot.z);
		player.startSleeping(head.pos());
		player.awardStat(((AbstractBedBlock) state.getBlock()).getSleptInBedStatType());
		if (rule.canSetSpawn(level)) {
			CriteriaTriggers.SLEPT_IN_BED.trigger(player);
		}
		if (!level.canSleepThroughNights()) {
			player.sendOverlayMessage(Component.translatable("sleep.not_possible"));
		}
		level.updateSleepingPlayerList();
	}

	/** Whether someone really lies in there. A bed that undoing brought back may only look like it. */
	private static boolean hasSleeper(ServerLevel level, PixelRegion head) {
		return !level.getEntitiesOfClass(
			LivingEntity.class, head.box().inflate(0.5),
			sleeper -> sleeper.getSleepingPos().filter(head.pos()::equals).isPresent() && head.equals(bedUnder(sleeper, head.pos()))
		).isEmpty();
	}

	/** Why this player cannot sleep now, or null when they can. The bed becomes their home, as the game does it. */
	@Nullable
	private static Player.BedSleepingProblem problem(ServerPlayer player, PixelRegion head, BlockState state, BedRule rule) {
		BlockPos pos = head.pos();
		Player.BedSleepingProblem problem = ForgeEventFactory.onPlayerSleepInBed(player, Optional.of(pos));
		if (problem != null) {
			return problem;
		}
		if (player.isSleeping() || !player.isAlive()) {
			return Player.BedSleepingProblem.OTHER_PROBLEM;
		}

		PixelLevel pixels = new PixelLevel(player.level());
		BlockPos foot = head.first().relative(state.getValue(AbstractBedBlock.FACING).getOpposite());
		for (BlockPos above : new BlockPos[] {head.first().above(), foot.above()}) {
			if (pixels.getBlockState(above).isSuffocating(pixels, above)) {
				return Player.BedSleepingProblem.OBSTRUCTED;
			}
		}
		if (rule.canSetSpawn(player.level())) {
			makeHome(player, head, player.getYRot());
		}
		if (!ForgeEventFactory.onSleepingTimeCheck(player, Optional.of(pos), rule)) {
			return rule.asProblem();
		}
		Vec3 at = head.box().getCenter();
		boolean monsters = !player.isCreative() && !player.level().getEntitiesOfClass(
			Monster.class, new AABB(at, at).inflate(8.0, 5.0, 8.0), monster -> monster.isPreventingPlayerRest(player.level(), player)
		).isEmpty();
		return monsters ? Player.BedSleepingProblem.NOT_SAFE : null;
	}

	/** Someone gets out of bed, however that happens. */
	public static void leave(LivingEntity sleeper, BlockPos pos) {
		PixelRegion head = bedUnder(sleeper, pos);
		if (head == null) {
			return;
		}
		Level level = sleeper.level();
		BlockState bed = state(level, head);
		if (bed.getValue(AbstractBedBlock.OCCUPIED)) {
			setOccupied(level, head, false);
		}
		// A bed of straw is only good for one night.
		if (level instanceof ServerLevel server && ((AbstractBedBlock) bed.getBlock()).getBedRule(level, pos).destroyOnLeave()) {
			fallApart(server, head, head.first().relative(bed.getValue(AbstractBedBlock.FACING).getOpposite()));
		}
	}

	/** Nothing is left of a straw bed that was slept in, or used where nobody can sleep. */
	private static void fallApart(ServerLevel level, PixelRegion head, BlockPos foot) {
		PixelLevel pixels = new PixelLevel(level);
		pixels.set(head.first(), Pixel.AIR);
		pixels.set(foot, Pixel.AIR);
		TinyVoices.little(level, null, head.box().getCenter(), SoundEvents.STRAW_BED_BREAK_LEAVE, SoundSource.BLOCKS, 1.0F, 1.0F);
		Support.settle(level, pixels, null);
	}

	private static void setOccupied(Level level, PixelRegion head, boolean occupied) {
		PixelLevel pixels = new PixelLevel(level);
		pixels.set(head.first(), Pixel.built(pixels.pixel(head.first()).state().setValue(AbstractBedBlock.OCCUPIED, occupied)));
		// The foot takes this over from the head.
		pixels.updateNeighbours();
		pixels.write();
	}

	/**
	 * Where beds or respawn anchors do not work they blow up, as small as they are.
	 *
	 * @param more the other pixels it is made of
	 */
	static void blowUp(ServerLevel level, PixelRegion region, BlockPos... more) {
		ServerLevel hidden = Circuits.ready(level, region.pos(), region.corner());
		Vec3 at = region.box().getCenter();
		List<BlockPos> gone = new ArrayList<>(List.of(more));
		gone.add(region.first());
		if (hidden == null) {
			PixelLevel pixels = new PixelLevel(level);
			gone.forEach(pixel -> pixels.set(pixel, Pixel.AIR));
			pixels.write();
			level.explode(null, at.x, at.y, at.z, 0.25F, Level.ExplosionInteraction.NONE);
			return;
		}
		// It goes first, so that nothing is left of it to drop. The copy tells the real one what is gone.
		BlockPos there = Hidden.of(level.dimension(), region.pos(), region.corner());
		for (BlockPos pixel : gone) {
			hidden.setBlock(there.offset(pixel.subtract(region.first())), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}
		hidden.explode(
			null, level.damageSources().badRespawnPointExplosion(at), null, Vec3.atCenterOf(there), BLAST, false, Level.ExplosionInteraction.BLOCK
		);
	}

	// Waking up again

	/** Many little beds and anchors fit in the one block the game remembers, so the mod remembers which of them it was. */
	static void makeHome(ServerPlayer player, PixelRegion region, float angle) {
		ResourceKey<Level> dimension = player.level().dimension();
		GlobalPos block = GlobalPos.of(dimension, region.pos());
		boolean moves = block.equals(homeBlock(player)) && !isHome(player, region);
		player.setRespawnPosition(new ServerPlayer.RespawnConfig(LevelData.RespawnData.of(dimension, region.pos(), angle, 0.0F), false), true);
		// Something may have stopped that.
		if (!block.equals(homeBlock(player))) {
			return;
		}
		CompoundTag data = player.getPersistentData();
		CompoundTag kept = data.getCompoundOrEmpty(ServerPlayer.PERSISTED_NBT_TAG);
		data.put(ServerPlayer.PERSISTED_NBT_TAG, kept);
		CompoundTag home = new CompoundTag();
		home.putString("dimension", dimension.identifier().toString());
		home.putLong("pos", region.pos().asLong());
		home.putInt("pixel", region.corner());
		kept.put(HOME, home);
		if (moves) {
			player.sendSystemMessage(Component.translatable("block.minecraft.set_spawn"));
		}
	}

	/** The block they come back to, or null when they have none. */
	@Nullable
	private static GlobalPos homeBlock(ServerPlayer player) {
		ServerPlayer.RespawnConfig home = player.getRespawnConfig();
		return home == null ? null : home.respawnData().globalPos();
	}

	static boolean isHome(ServerPlayer player, PixelRegion region) {
		return GlobalPos.of(player.level().dimension(), region.pos()).equals(homeBlock(player)) && homePixel(player) == region.corner();
	}

	/** Which pixel of the block they come back to their home is, or -1 when nobody wrote that down. */
	static int homePixel(ServerPlayer player) {
		CompoundTag home = player.getPersistentData().getCompoundOrEmpty(ServerPlayer.PERSISTED_NBT_TAG).getCompoundOrEmpty(HOME);
		GlobalPos block = homeBlock(player);
		return block != null && home.contains("pixel") && home.getLongOr("pos", 0L) == block.pos().asLong()
			&& home.getStringOr("dimension", "").equals(block.dimension().identifier().toString()) ? home.getIntOr("pixel", 0) : -1;
	}

	/**
	 * Where someone whose home is a little bed or respawn anchor comes back, or null when it is not one, or no longer
	 * there, or there is no room by it.
	 *
	 * @param keeps whether they keep their things, which the game only says of the first way out of the End
	 */
	@Nullable
	public static TeleportTransition respawn(ServerPlayer player, boolean keeps, TeleportTransition.PostTeleportTransition then) {
		boolean alive = keeps || player.isAlive();
		WAKING.remove(player.getUUID());
		GlobalPos home = homeBlock(player);
		ServerLevel level = home == null ? null : player.level().getServer().getLevel(home.dimension());
		if (level == null) {
			return null;
		}
		BlockPos pos = home.pos();
		PixelRegion head = homeBed(player, level, pos);
		if (head == null) {
			return LittleAnchors.respawn(player, level, pos, alive, then);
		}
		Direction facing = state(level, head).getValue(AbstractBedBlock.FACING);
		// Coming back from the End is not waking up, so whoever is big stays big while there is room.
		if (alive && !TinySize.isTiny(player)) {
			Optional<Vec3> room = AbstractBedBlock.findStandUpPosition(EntityTypes.PLAYER, level, pos, facing, player.getRespawnConfig().respawnData().yaw());
			if (room.isPresent()) {
				return transition(level, pos, room.get(), then);
			}
		}
		return wakeBy(player, level, pos, List.of(head.first(), head.first().relative(facing.getOpposite())), then);
	}

	/** The head of the little bed that is their home, or null when there is none, or no longer. */
	@Nullable
	private static PixelRegion homeBed(ServerPlayer player, ServerLevel level, BlockPos pos) {
		int pixel = homePixel(player);
		PixelRegion head = pixel < 0 ? head(level, pos, Vec3.atCenterOf(pos))
			: level.getBlockEntity(pos) instanceof PixelBlockEntity pixels && isHead(pixels.grid().pixel(pixel)) ? new PixelRegion(pos, pixel, 1) : null;
		// Nobody wakes up again by a bed of straw.
		return head != null && ((AbstractBedBlock) state(level, head).getBlock()).getBedRule(level, pos).canSetSpawn(level) ? head : null;
	}

	/** Comes back tiny beside the little thing in these pixels, or null when there is no room by it. */
	@Nullable
	static TeleportTransition wakeBy(
		ServerPlayer player, ServerLevel level, BlockPos pos, List<BlockPos> thing, TeleportTransition.PostTeleportTransition then
	) {
		Vec3 spot = beside(player, level, thing);
		if (spot == null) {
			return null;
		}
		WAKING.add(player.getUUID());
		// Only coming back from dying is told of as that. Out of the End, they get there like through any portal.
		return transition(level, pos, spot, then.then(entity -> {
			if (entity instanceof ServerPlayer there && WAKING.remove(there.getUUID())) {
				wakeTiny(there);
			}
		}));
	}

	/** Facing what they came back to. */
	static TeleportTransition transition(ServerLevel level, BlockPos pos, Vec3 spot, TeleportTransition.PostTeleportTransition then) {
		Vec3 to = Vec3.atBottomCenterOf(pos).subtract(spot).normalize();
		float yaw = (float) Mth.wrapDegrees(Mth.atan2(to.z, to.x) * 180.0F / (float) Math.PI - 90.0);
		return new TeleportTransition(level, spot, Vec3.ZERO, yaw, 0.0F, then);
	}

	/** Room for someone tiny to stand around these pixels, a little lower or higher if need be, or else on top. */
	@Nullable
	private static Vec3 beside(ServerPlayer player, ServerLevel level, List<BlockPos> thing) {
		EntityDimensions size = player.getDefaultDimensions(Pose.STANDING).scale((float) TinySize.TINY_SCALE);
		PixelLevel pixels = new PixelLevel(level);
		for (int up : new int[] {0, -1, 1}) {
			for (BlockPos part : thing) {
				for (int[] side : AROUND) {
					BlockPos at = part.offset(side[0], up, side[1]);
					if (!thing.contains(at) && canStand(level, pixels, size, at, 0.0)) {
						return spot(at, 0.0);
					}
				}
			}
		}
		for (BlockPos part : thing) {
			double height = pixels.pixel(part).collision().max(Direction.Axis.Y);
			if (canStand(level, pixels, size, part, height)) {
				return spot(part, height);
			}
		}
		return null;
	}

	private static Vec3 spot(BlockPos pixel, double up) {
		return new Vec3(pixel.getX() + 0.5, pixel.getY() + up, pixel.getZ() + 0.5).scale(1.0 / PixelGrid.SIZE);
	}

	/** Whether there is room, something to stand on and nothing that burns. */
	private static boolean canStand(ServerLevel level, PixelLevel pixels, EntityDimensions size, BlockPos pixel, double up) {
		Vec3 spot = spot(pixel, up);
		// What is not loaded yet would count as empty.
		level.getChunk(BlockPos.containing(spot));
		AABB body = size.makeBoundingBox(spot).deflate(1.0E-6);
		BlockState there = pixels.getBlockState(pixel);
		return level.noCollision(body) && !level.noCollision(body.move(0.0, -0.5 / PixelGrid.SIZE, 0.0))
			&& !there.is(BlockTags.FIRE) && !there.getFluidState().is(FluidTags.LAVA);
	}

	private static void wakeTiny(ServerPlayer player) {
		// Giants come home from the End like this too, and cannot be both.
		GiantSize.stopBeingOne(player);
		TinySize.setScale(player, TinySize.TINY_SCALE);
		player.refreshDimensions();
		// Their game would only hear of the size a bit later, and push someone big out of the little house.
		player.connection.send(new ClientboundUpdateAttributesPacket(player.getId(), player.getAttributes().getSyncableAttributes()));
		player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
	}
}
