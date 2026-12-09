package shrinkbeyond.interact;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.SleepingLocationCheckEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.size.TinySize;

/**
 * Every empty slot of a chiseled bookshelf is a bunk to crawl into. At night a tiny player in one can sleep by using
 * the shelf, like a bed, but it never becomes their home to respawn at.
 */
public final class Bunks {
	private static final int SLOTS = 6;

	private Bunks() {
	}

	static void register() {
		// Before building, which would otherwise get the click when holding a little block.
		MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGH, (PlayerInteractEvent.RightClickBlock event) -> {
			if (onUse(event.getEntity(), event.getHand(), event.getPos())) {
				event.setCanceled(true);
				event.setCancellationResult(InteractionResult.SUCCESS);
			}
		});
		MinecraftForge.EVENT_BUS.addListener((SleepingLocationCheckEvent event) -> {
			if (event.getEntity() instanceof Player player && isBunk(player, event.getSleepingLocation())) {
				int slot = slotOf(player, event.getSleepingLocation());
				if (slot >= 0 && isEmpty(player.level().getBlockState(event.getSleepingLocation()), slot)) {
					event.setResult(Event.Result.ALLOW);
				}
			}
		});
	}

	/** Whether someone tiny sleeping here lies in a bunk and not in a bed. */
	public static boolean isBunk(LivingEntity sleeper, BlockPos pos) {
		return TinySize.isTiny(sleeper) && sleeper.level().getBlockState(pos).getBlock() instanceof ChiseledBookShelfBlock;
	}

	static boolean hasBunks(BlockState state) {
		if (!(state.getBlock() instanceof ChiseledBookShelfBlock)) {
			return false;
		}
		for (int slot = 0; slot < SLOTS; slot++) {
			if (isEmpty(state, slot)) {
				return true;
			}
		}
		return false;
	}

	private static boolean isEmpty(BlockState state, int slot) {
		return !state.getValue(ChiseledBookShelfBlock.SLOT_OCCUPIED_PROPERTIES.get(slot));
	}

	/** A bunk is as wide and high as the book that goes there, and goes all the way to the back board. */
	private static VoxelShape space(int slot) {
		// Slots count from the left seen from the front, which is the east.
		int x = 11 - slot % 3 * 5;
		int y = slot < 3 ? 9 : 1;
		return TinyShapes.box(x, y, 0, x + 4, y + 6, 15);
	}

	static VoxelShape shape(BlockState state) {
		List<VoxelShape> bunks = new ArrayList<>();
		for (int slot = 0; slot < SLOTS; slot++) {
			if (isEmpty(state, slot)) {
				bunks.add(space(slot));
			}
		}
		return TinyShapes.turn(TinyShapes.carve(bunks.toArray(VoxelShape[]::new)), state.getValue(HorizontalDirectionalBlock.FACING));
	}

	/** The slot whose space someone is in, whether or not there is a book there, or -1. */
	private static int slotOf(Player player, BlockPos pos) {
		BlockState state = player.level().getBlockState(pos);
		// A little above the feet, which rest right on the edge of the space.
		Vec3 at = player.position().subtract(Vec3.atLowerCornerOf(pos)).add(0.0, 0.5 / 16, 0.0);
		for (int slot = 0; slot < SLOTS; slot++) {
			if (TinyShapes.turn(space(slot), state.getValue(HorizontalDirectionalBlock.FACING)).bounds().contains(at)) {
				return slot;
			}
		}
		return -1;
	}

	/** A spot in a slot: in the middle of its width, so many pixels in from the front and above its floor. */
	private static Vec3 spot(BlockState state, BlockPos pos, int slot, double in, double up) {
		AABB space = space(slot).bounds();
		double x = (space.minX + space.maxX) * 8;
		double y = space.minY * 16 + up;
		VoxelShape around = TinyShapes.box(x - 0.5, y, in - 0.5, x + 0.5, y + 1, in + 0.5);
		AABB turned = TinyShapes.turn(around, state.getValue(HorizontalDirectionalBlock.FACING)).bounds();
		return new Vec3(turned.getCenter().x, turned.minY, turned.getCenter().z).add(Vec3.atLowerCornerOf(pos));
	}

	/** Using a shelf from inside one of its bunks goes to sleep. Books still go into the shelf as usual. */
	private static boolean onUse(Player player, InteractionHand hand, BlockPos pos) {
		if (hand != InteractionHand.MAIN_HAND || player.isSpectator() || player.isSleeping() || !isBunk(player, pos)
			|| player.getMainHandItem().is(ItemTags.BOOKSHELF_BOOKS)
			|| player.isSecondaryUseActive() && !(player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty())) {
			return false;
		}
		int slot = slotOf(player, pos);
		if (slot < 0 || !isEmpty(player.level().getBlockState(pos), slot)) {
			return false;
		}
		if (player instanceof ServerPlayer serverPlayer) {
			sleep(serverPlayer, pos, slot);
		}
		return true;
	}

	/** The same rules as for a bed, without setting the respawn point. */
	private static void sleep(ServerPlayer player, BlockPos pos, int slot) {
		Player.BedSleepingProblem problem = problem(player, pos);
		if (problem != null) {
			if (problem.getMessage() != null) {
				player.displayClientMessage(problem.getMessage(), true);
			}
			return;
		}
		boolean taken = player.level().players().stream().anyMatch(other -> other != player
			&& other.getSleepingPos().filter(pos::equals).isPresent()
			&& slotOf(other, pos) == slot);
		if (taken) {
			player.displayClientMessage(Component.translatable("block.minecraft.bed.occupied"), true);
			return;
		}
		// Feet towards the way in, so waking eyes look out.
		Vec3 spot = spot(player.level().getBlockState(pos), pos, slot, 4.0, 0.125);
		player.teleportTo(spot.x, spot.y, spot.z);
		player.startSleeping(pos);
		player.awardStat(Stats.SLEEP_IN_BED);
		CriteriaTriggers.SLEPT_IN_BED.trigger(player);
		if (!player.serverLevel().canSleepThroughNights()) {
			player.displayClientMessage(Component.translatable("sleep.not_possible"), true);
		}
		player.serverLevel().updateSleepingPlayerList();
	}

	/** Why this player cannot sleep now, or null when they can. */
	@Nullable
	private static Player.BedSleepingProblem problem(ServerPlayer player, BlockPos pos) {
		Player.BedSleepingProblem problem = ForgeEventFactory.onPlayerSleepInBed(player, Optional.of(pos));
		if (problem != null) {
			return problem;
		}
		if (!player.level().dimensionType().natural()) {
			return Player.BedSleepingProblem.NOT_POSSIBLE_HERE;
		}
		if (!ForgeEventFactory.onSleepingTimeCheck(player, Optional.of(pos))) {
			return Player.BedSleepingProblem.NOT_POSSIBLE_NOW;
		}
		boolean monsters = !player.isCreative() && !player.level().getEntitiesOfClass(
			Monster.class, new AABB(pos).inflate(7.5, 4.5, 7.5), monster -> monster.isPreventingPlayerRest(player)
		).isEmpty();
		return monsters ? Player.BedSleepingProblem.NOT_SAFE : null;
	}

	/** A book that is pushed into a slot pushes out whoever was in there. */
	public static void putOut(Level level, BlockPos pos, int slot) {
		BlockState state = level.getBlockState(pos);
		if (!(state.getBlock() instanceof ChiseledBookShelfBlock)) {
			return;
		}
		for (Player player : List.copyOf(level.players())) {
			if (!(player instanceof ServerPlayer) || !TinySize.isTiny(player) || player.isSpectator() || slotOf(player, pos) != slot) {
				continue;
			}
			if (player.isSleeping()) {
				player.stopSleepInBed(true, true);
			}
			// Out in front, or on top of the shelf when something stands right against it.
			Vec3 out = spot(state, pos, slot, -1.0, 0.0);
			if (!level.noCollision(player, player.getDimensions(player.getPose()).makeBoundingBox(out).deflate(1.0E-6))) {
				out = Vec3.atBottomCenterOf(pos.above()).relative(state.getValue(HorizontalDirectionalBlock.FACING), 0.25);
			}
			player.teleportTo(out.x, out.y, out.z);
		}
	}

	/** Where the head of someone sleeping in a bunk points. */
	public static Direction headTowards(Level level, BlockPos pos) {
		return level.getBlockState(pos).getValue(HorizontalDirectionalBlock.FACING).getOpposite();
	}
}
