package shrinkbeyond.giant;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import shrinkbeyond.Rules;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.config.Settings;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.PixelBlockEntity;

/**
 * What a giant breaks. For the biggest ones, and for anyone growing, everything that is not natural ground goes down when
 * they touch it. Chests and furnaces survive, and so does anything as hard as obsidian. Leaves give way to every giant.
 */
public final class Crushing {
	private static final TagKey<Block> GROUND = TagKey.create(Registries.BLOCK, ShrinkBeyond.id("giant_ground"));
	private static final float TOO_HARD = 30.0F;

	/** What the server last said about the game rule. The player's own game needs it to move the same way. */
	private static volatile boolean allowedOnClient = true;

	private Crushing() {
	}

	/** Whether giants break blocks here. */
	public static boolean isAllowed(Level level) {
		return isRuleOn(level) && Settings.of(level).breakBlocks();
	}

	/** Whether giants hurt someone like this here without aiming at them. */
	static boolean isHurting(LivingEntity victim) {
		return isRuleOn(victim.level()) && switch (Settings.of(victim.level()).hurtOthers()) {
			case EVERYONE -> true;
			case CREATURES -> !(victim instanceof Player);
			case NOBODY -> false;
		};
	}

	private static boolean isRuleOn(Level level) {
		return level instanceof ServerLevel server ? server.getGameRules().get(Rules.GIANT_STOMPING.get()) : allowedOnClient;
	}

	static void setAllowedOnClient(boolean allowed) {
		allowedOnClient = allowed;
	}

	public static boolean isGround(BlockState state) {
		return state.is(GROUND);
	}

	/** The same for a block at a spot: terracotta is the land itself in the badlands, and a wall anywhere else. */
	public static boolean isGround(BlockState state, BlockGetter level, BlockPos pos) {
		// Dug into or trodden down, it is still the same ground.
		if (state.getBlock() instanceof PixelBlock) {
			return level.getBlockEntity(pos) instanceof PixelBlockEntity pixels && !pixels.grid().hasBuildings()
				&& isGround(pixels.grid().mainMaterial(), level, pos);
		}
		if (state.is(BlockTags.TERRACOTTA)) {
			return level instanceof LevelReader world && world.getBiome(pos).is(BiomeTags.IS_BADLANDS);
		}
		return isGround(state);
	}

	public static boolean isCrushable(BlockState state, BlockGetter level, BlockPos pos) {
		if (state.isAir() || state.getBlock() instanceof LiquidBlock) {
			return false;
		}
		float hardness = state.getDestroySpeed(level, pos);
		if (hardness < 0.0F || hardness >= TOO_HARD) {
			return false;
		}
		if (state.getBlock() instanceof PixelBlock) {
			return level.getBlockEntity(pos) instanceof PixelBlockEntity pixels
				&& (pixels.grid().hasBuildings() || !isGround(pixels.grid().mainMaterial(), level, pos));
		}
		return !isGround(state, level, pos) && (!state.hasBlockEntity() || isFlimsy(state));
	}

	/** Things like chests are not broken, they end up in the rubble. */
	static boolean isContainer(BlockState state, BlockGetter level, BlockPos pos) {
		if (!state.hasBlockEntity() || state.getBlock() instanceof PixelBlock || isFlimsy(state)) {
			return false;
		}
		float hardness = state.getDestroySpeed(level, pos);
		return hardness >= 0.0F && hardness < TOO_HARD;
	}

	private static boolean isFlimsy(BlockState state) {
		return state.is(BlockTags.ALL_SIGNS) || state.is(BlockTags.BANNERS) || state.is(BlockTags.BEDS) || state.getBlock() instanceof AbstractSkullBlock;
	}

	/** Whether a giant walks right through this. */
	public static boolean isPassable(BlockState state, BlockGetter level, BlockPos pos) {
		return isCrushable(state, level, pos) || isContainer(state, level, pos);
	}

	/** Leaves that grew there. The ones somebody placed are part of what they built. */
	private static boolean isGrownLeaves(BlockState state) {
		return state.is(BlockTags.LEAVES) && state.hasProperty(LeavesBlock.PERSISTENT) && !state.getValue(LeavesBlock.PERSISTENT);
	}

	/** Asked for every block a giant could bump into, on the server and in the player's own game. */
	public static boolean walksThrough(EntityCollisionContext context, BlockState state, BlockGetter level, BlockPos pos, VoxelShape shape) {
		if (!(context.getEntity() instanceof Player player) || shape.isEmpty() || !player.mayBuild() || !isAllowed(player.level())) {
			return false;
		}
		// Grown leaves neither hold a giant of any size back, nor up.
		if (isGrownLeaves(state)) {
			return GiantSize.isGiant(player) && isOpenTo(player, pos);
		}
		return GiantSize.breaksWalls(player)
			// Crouching, they stop at a wall. The very biggest leave it whole either way, so they still step through.
			&& (!Company.isCareful(player) || GiantSize.isColossal(player))
			// What is under their feet still holds them up.
			&& !context.isAbove(shape, pos, false)
			&& isPassable(state, level, pos)
			&& isOpenTo(player, pos);
	}

	/** What is protected stays solid. The very biggest break nothing by walking, whosever it is. */
	private static boolean isOpenTo(Player player, BlockPos pos) {
		return GiantSize.isColossal(player) || !Protection.isRefused(player, pos);
	}

	/** Whether a giant gets through the block here: it is something that breaks, and theirs to break. */
	static boolean givesWay(Player giant, BlockState state, BlockGetter level, BlockPos pos) {
		return isPassable(state, level, pos) && Protection.lets(giant, pos);
	}

	/** Walls are what carries a building. Plants and leaves just get squashed on their own. */
	static boolean isPartOfBuilding(BlockState state, BlockGetter level, BlockPos pos) {
		return !state.is(BlockTags.LEAVES) && !state.getCollisionShape(level, pos).isEmpty();
	}

	static boolean mayBreak(ServerPlayer giant, BlockPos pos) {
		return giant.mayBuild() && Protection.allows(giant, pos);
	}

	/** Whether a giant fits in the box. */
	static boolean hasRoom(Player player, AABB box, boolean breaking) {
		Level level = player.level();
		VoxelShape space = Shapes.create(box);
		for (BlockPos pos : inside(box)) {
			BlockState state = level.getBlockState(pos);
			if (state.isAir() || breaking && givesWay(player, state, level, pos)) {
				continue;
			}
			VoxelShape shape = state.getCollisionShape(level, pos);
			if (!shape.isEmpty() && Shapes.joinIsNotEmpty(shape.move(pos.getX(), pos.getY(), pos.getZ()), space, BooleanOp.AND)) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Whether nothing solid reaches into the box, leaves of a tree aside: those give way to every giant.
	 *
	 * @param builtOnly whether the land itself does not count either, only what a giant would walk through
	 */
	static boolean isClear(Level level, AABB box, boolean builtOnly) {
		VoxelShape space = Shapes.create(box);
		for (BlockPos pos : inside(box)) {
			BlockState state = level.getBlockState(pos);
			VoxelShape shape = state.getCollisionShape(level, pos);
			if (!shape.isEmpty() && !isGrownLeaves(state) && (!builtOnly || isPassable(state, level, pos)) && Shapes.joinIsNotEmpty(shape.move(pos.getX(), pos.getY(), pos.getZ()), space, BooleanOp.AND)) {
				return false;
			}
		}
		return true;
	}

	/** Whether there is nothing solid in between, so that growing never moves someone through the ground. */
	static boolean isWayClear(Player player, Vec3 from, Vec3 to, boolean breaking) {
		Level level = player.level();
		int steps = Mth.ceil(from.distanceTo(to) * 2.0);
		for (int i = 1; i <= steps; i++) {
			BlockPos pos = BlockPos.containing(from.lerp(to, (double) i / steps));
			BlockState state = level.getBlockState(pos);
			if (!(breaking && givesWay(player, state, level, pos)) && !state.getCollisionShape(level, pos).isEmpty()) {
				return false;
			}
		}
		return true;
	}

	/** Breaks what a giant is touching, apart from what they stand on. */
	static void crushAround(ServerPlayer giant) {
		ServerLevel level = giant.level();
		double feet = giant.getY();
		int lowest = Mth.floor(feet + 0.01);
		for (BlockPos pos : inside(giant.getBoundingBox().inflate(0.3, 0.0, 0.3).expandTowards(0.0, 0.3, 0.0))) {
			BlockState state = level.getBlockState(pos);
			if (!state.isAir() && isCrushable(state, level, pos) && top(state, level, pos) > feet + 0.01 && mayBreak(giant, pos)) {
				crush(giant, pos.immutable(), state, lowest);
			}
		}
	}

	/** Tears off the leaves a giant is pushing through, with what they would drop by hand. */
	static void tearLeaves(ServerPlayer giant) {
		ServerLevel level = giant.level();
		boolean heard = false;
		for (BlockPos pos : inside(giant.getBoundingBox().inflate(0.3, 0.0, 0.3).expandTowards(0.0, 0.3, 0.0))) {
			BlockState state = level.getBlockState(pos);
			if (isGrownLeaves(state) && mayBreak(giant, pos)) {
				Block.dropResources(state, level, pos);
				// A whole crown at once would be deafening.
				if (!heard || level.getRandom().nextInt(6) == 0) {
					level.levelEvent(2001, pos, Block.getId(state));
					heard = true;
				}
				level.setBlock(pos, state.getFluidState().createLegacyBlock(), Block.UPDATE_ALL);
			}
		}
	}

	/** A step breaks floors and roofs that have nothing solid underneath. */
	static void stepOn(ServerPlayer giant, AABB foot) {
		ServerLevel level = giant.level();
		int lowest = Mth.floor(giant.getY() - GiantSize.scaleOf(giant) * 0.5);
		int y = Mth.floor(giant.getY() - 0.05);
		for (BlockPos pos : BlockPos.betweenClosed(Mth.floor(foot.minX), y, Mth.floor(foot.minZ), Mth.floor(foot.maxX), y, Mth.floor(foot.maxZ))) {
			BlockState state = level.getBlockState(pos);
			if (isCrushable(state, level, pos)
				&& isPartOfBuilding(state, level, pos)
				&& level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()
				&& mayBreak(giant, pos)) {
				Collapse.start(giant, pos.immutable(), lowest);
			}
		}
	}

	/** Landing brings down everything around that is not under the ground. */
	static void smash(ServerPlayer giant, double radius, double scale) {
		ServerLevel level = giant.level();
		int lowest = Mth.floor(giant.getY() - scale * 0.75);
		int highest = Mth.floor(giant.getY() + scale);
		int reach = Mth.ceil(radius);
		BlockPos middle = giant.blockPosition();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = -reach; x <= reach; x++) {
			for (int z = -reach; z <= reach; z++) {
				if (x * x + z * z > radius * radius) {
					continue;
				}
				// From the top down, until the ground. What lies under that is left alone.
				for (int y = highest; y >= lowest; y--) {
					pos.set(middle.getX() + x, y, middle.getZ() + z);
					BlockState state = level.getBlockState(pos);
					if (state.isAir()) {
						continue;
					}
					if (isGround(state, level, pos) || isNaturalSandstone(state, level, pos)) {
						break;
					}
					if (isCrushable(state, level, pos) && mayBreak(giant, pos)) {
						crush(giant, pos.immutable(), state, lowest);
					}
				}
			}
		}
	}

	private static boolean isNaturalSandstone(BlockState state, BlockGetter level, BlockPos pos) {
		return (state.is(Blocks.SANDSTONE) || state.is(Blocks.RED_SANDSTONE)) && !level.getBlockState(pos.below()).isAir();
	}

	private static void crush(ServerPlayer giant, BlockPos pos, BlockState state, int lowest) {
		if (isPartOfBuilding(state, giant.level(), pos)) {
			Collapse.start(giant, pos, lowest);
		} else {
			Collapse.breakNow(giant, pos, state);
		}
	}

	/** How high up this block goes. */
	private static double top(BlockState state, BlockGetter level, BlockPos pos) {
		VoxelShape shape = state.getCollisionShape(level, pos);
		return pos.getY() + (shape.isEmpty() ? 1.0 : shape.max(Direction.Axis.Y));
	}

	private static Iterable<BlockPos> inside(AABB box) {
		return BlockPos.betweenClosed(
			Mth.floor(box.minX), Mth.floor(box.minY), Mth.floor(box.minZ), Mth.floor(box.maxX), Mth.floor(box.maxY), Mth.floor(box.maxZ)
		);
	}
}
