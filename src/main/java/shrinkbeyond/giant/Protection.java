package shrinkbeyond.giant;

import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.BlockEvent;
import shrinkbeyond.net.Network;

/**
 * Land claims and other protection stop players with Forge's break event, so giants ask the same way before they take
 * anything, and tiny players before they dig or build. What giants are refused stays solid to them, in their own game
 * too, or they would end up standing inside it.
 */
public final class Protection {
	/** How long an answer counts, in ticks. A refusal lasts longer, so nobody gets told off over and over. */
	private static final int ALLOWED_FOR = 20;
	private static final int REFUSED_FOR = 600;
	private static final int MOST_REMEMBERED = 30000;
	/** The furthest anyone is put back out of something they should not be in. */
	private static final double PUT_BACK = 8.0;

	private static final class Answers {
		private final Long2LongOpenHashMap allowed = new Long2LongOpenHashMap();
		private final Long2LongOpenHashMap refused = new Long2LongOpenHashMap();
		/** Refusals their own game has not heard about yet. */
		private final LongList news = new LongArrayList();
		private ResourceKey<Level> dimension;
		/** The last spot where they were not inside anything refused. */
		private Vec3 clear;

		private void allow(long at, long now) {
			if (this.allowed.size() >= MOST_REMEMBERED) {
				this.allowed.clear();
			}
			this.allowed.put(at, now + ALLOWED_FOR);
		}
	}

	private static final Map<UUID, Answers> ANSWERS = new HashMap<>();
	/** What the server said no to, as the player's own game knows it, with the time it is forgotten. */
	private static final Long2LongMap TOLD = new Long2LongOpenHashMap();

	private Protection() {
	}

	/** Whether this giant may take the block here, the way a player breaking it may. */
	public static boolean allows(ServerPlayer giant, BlockPos pos) {
		Answers answers = answers(giant);
		long now = giant.serverLevel().getGameTime();
		long at = pos.asLong();
		if (answers.refused.get(at) > now) {
			return false;
		}
		return answers.allowed.get(at) > now || ask(giant, pos) >= 0;
	}

	/** Asks afresh. Returns the experience breaking it gives, or -1 when they may not. */
	static int ask(ServerPlayer giant, BlockPos pos) {
		ServerLevel level = giant.serverLevel();
		Answers answers = answers(giant);
		long now = level.getGameTime();
		BlockPos spot = pos.immutable();
		long at = spot.asLong();
		if (level.mayInteract(giant, spot)) {
			BlockEvent.BreakEvent event = new BlockEvent.BreakEvent(level, spot, level.getBlockState(spot), giant);
			MinecraftForge.EVENT_BUS.post(event);
			if (!event.isCanceled() && mayTakeOtherHalf(giant, level, spot)) {
				answers.allow(at, now);
				return event.getExpToDrop();
			}
		}
		answers.allowed.remove(at);
		answers.refused.put(at, now + REFUSED_FOR);
		answers.news.add(at);
		return -1;
	}

	/** A bed, door, tall plant or extended piston goes as one, also when the other half is on somebody else's land. */
	private static boolean mayTakeOtherHalf(ServerPlayer giant, ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		BlockPos other;
		if (state.getBlock() instanceof BedBlock) {
			other = pos.relative(BedBlock.getConnectedDirection(state));
		} else if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
			other = state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER ? pos.above() : pos.below();
		} else if (state.getBlock() instanceof PistonHeadBlock) {
			other = pos.relative(state.getValue(PistonHeadBlock.FACING).getOpposite());
		} else if (state.getBlock() instanceof PistonBaseBlock && state.getValue(PistonBaseBlock.EXTENDED)) {
			other = pos.relative(state.getValue(PistonBaseBlock.FACING));
		} else {
			return true;
		}
		if (!level.mayInteract(giant, other)) {
			return false;
		}
		BlockEvent.BreakEvent event = new BlockEvent.BreakEvent(level, other, level.getBlockState(other), giant);
		MinecraftForge.EVENT_BUS.post(event);
		return !event.isCanceled();
	}

	/** Whether someone tiny may dig or build in the block here. Their own game does not know, and finds out when it is put right. */
	public static boolean letsChange(Player player, BlockPos pos) {
		if (!player.level().mayInteract(player, pos)) {
			return false;
		}
		if (!(player instanceof ServerPlayer tiny)) {
			return true;
		}
		Answers answers = answers(tiny);
		long now = tiny.serverLevel().getGameTime();
		long at = pos.asLong();
		if (answers.allowed.get(at) > now) {
			return true;
		}
		// The block itself stays, so nothing that fells whole trees or mines whole veins may think it broke.
		BlockEvent.BreakEvent event = new BlockEvent.BreakEvent(tiny.serverLevel(), pos.immutable(), Blocks.AIR.defaultBlockState(), tiny);
		MinecraftForge.EVENT_BUS.post(event);
		if (event.isCanceled()) {
			return false;
		}
		answers.allow(at, now);
		return true;
	}

	/** The same for what someone tiny does without meaning to, with every step. A no is remembered, so they are not told off each time. */
	public static boolean letsHappen(ServerPlayer tiny, BlockPos pos) {
		Answers answers = answers(tiny);
		long now = tiny.serverLevel().getGameTime();
		if (answers.refused.get(pos.asLong()) > now) {
			return false;
		}
		boolean may = letsChange(tiny, pos);
		if (!may) {
			answers.refused.put(pos.asLong(), now + REFUSED_FOR);
		}
		return may;
	}

	/** Whether this player was told no here. Asks nobody, so it is cheap enough for every bump into a block. */
	static boolean isRefused(Player player, BlockPos pos) {
		if (player instanceof ServerPlayer) {
			Answers answers = ANSWERS.get(player.getUUID());
			return answers != null && !answers.refused.isEmpty() && player.level().dimension() == answers.dimension
				&& answers.refused.get(pos.asLong()) > player.level().getGameTime();
		}
		synchronized (TOLD) {
			return !TOLD.isEmpty() && TOLD.get(pos.asLong()) > System.currentTimeMillis();
		}
	}

	/** Whether the block here is theirs to get through, as far as their side of the game knows. */
	static boolean lets(Player player, BlockPos pos) {
		return player instanceof ServerPlayer giant ? allows(giant, pos) : !isRefused(player, pos);
	}

	/** In the player's own game, hearing what is not theirs to break. */
	public static void receive(long[] refused) {
		// A little longer than the server remembers, which asks again and says so if it is still no.
		long until = System.currentTimeMillis() + (REFUSED_FOR + 40) * 50L;
		synchronized (TOLD) {
			if (TOLD.size() >= MOST_REMEMBERED) {
				TOLD.clear();
			}
			for (long at : refused) {
				TOLD.put(at, until);
			}
		}
	}

	/**
	 * For a giant who walks through walls: asks about what is just ahead, so their own game hears of a refusal before they
	 * get there, and puts them back if they got inside it anyway.
	 *
	 * @param way how far they have just moved
	 */
	static void watch(ServerPlayer giant, Vec3 way) {
		ServerLevel level = giant.serverLevel();
		AABB body = giant.getBoundingBox();
		AABB reach = body.inflate(0.3, 0.0, 0.3)
			.expandTowards(Mth.clamp(way.x * 3.0, -4.0, 4.0), Mth.clamp(way.y * 3.0, -4.0, 4.0), Mth.clamp(way.z * 3.0, -4.0, 4.0));
		// The floor under them is only theirs to ask about while they are coming down on it.
		int lowest = Mth.floor(way.y < -0.1 ? reach.minY : giant.getY() + 0.01);
		for (BlockPos pos : BlockPos.betweenClosed(
			Mth.floor(reach.minX), lowest, Mth.floor(reach.minZ),
			Mth.floor(reach.maxX), Mth.floor(reach.maxY), Mth.floor(reach.maxZ))) {
			BlockState state = level.getBlockState(pos);
			if (!state.isAir() && Crushing.isPassable(state, level, pos)) {
				allows(giant, pos);
			}
		}

		Answers answers = answers(giant);
		if (answers.refused.isEmpty() || !isInside(giant, body.deflate(0.05))) {
			answers.clear = giant.position();
		} else if (answers.clear != null && answers.clear.distanceTo(giant.position()) <= PUT_BACK) {
			giant.connection.teleport(answers.clear.x, answers.clear.y, answers.clear.z, giant.getYRot(), giant.getXRot());
		}
	}

	private static boolean isInside(ServerPlayer giant, AABB body) {
		ServerLevel level = giant.serverLevel();
		VoxelShape space = Shapes.create(body);
		for (BlockPos pos : BlockPos.betweenClosed(
			Mth.floor(body.minX), Mth.floor(body.minY), Mth.floor(body.minZ), Mth.floor(body.maxX), Mth.floor(body.maxY), Mth.floor(body.maxZ))) {
			if (!isRefused(giant, pos)) {
				continue;
			}
			BlockState state = level.getBlockState(pos);
			VoxelShape shape = state.getCollisionShape(level, pos);
			if (!shape.isEmpty() && Crushing.isPassable(state, level, pos)
				&& Shapes.joinIsNotEmpty(shape.move(pos.getX(), pos.getY(), pos.getZ()), space, BooleanOp.AND)) {
				return true;
			}
		}
		return false;
	}

	/** Tells each player's own game about new refusals, once a tick. */
	static void tick(ServerPlayer player) {
		Answers answers = ANSWERS.get(player.getUUID());
		if (answers != null && !answers.news.isEmpty()) {
			Network.sendTo(player, new Network.Refused(answers.news.toLongArray()));
			answers.news.clear();
		}
	}

	static void forget(Player player) {
		ANSWERS.remove(player.getUUID());
	}

	static void forgetAll() {
		ANSWERS.clear();
	}

	private static Answers answers(ServerPlayer giant) {
		Answers answers = ANSWERS.computeIfAbsent(giant.getUUID(), id -> new Answers());
		if (answers.dimension != giant.level().dimension()) {
			answers.dimension = giant.level().dimension();
			answers.allowed.clear();
			answers.refused.clear();
			answers.news.clear();
			answers.clear = null;
		}
		return answers;
	}
}
