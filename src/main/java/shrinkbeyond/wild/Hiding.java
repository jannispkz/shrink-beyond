package shrinkbeyond.wild;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.GrowingPlantBlock;
import net.minecraft.world.level.block.HangingRootsBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import shrinkbeyond.interact.Foliage;
import shrinkbeyond.size.TinyAnimals;
import shrinkbeyond.size.TinySize;

/**
 * Nobody finds someone tiny in the grass, unless they run and rustle or are right in front of them. Holes need no help:
 * nothing sees through the ground.
 */
public final class Hiding {
	/** How close something has to come to see who is in there, for big ones and for tiny ones. */
	private static final double CLOSE = 1.25;
	private static final double CLOSE_TO_TINY = 0.3;
	/** How long someone tiny who is out of sight is looked for, instead of the usual 60 ticks. */
	public static final int SEARCH_TICKS = 20;
	/** How much of the usual distance someone tiny is chased over. */
	public static final double CHASE = 0.4;

	private Hiding() {
	}

	/** Whether this one cannot make out who is right there between the plants. */
	public static boolean isLost(Mob seeker, Entity hidden) {
		if (!TinySize.isTiny(hidden) || hidden.isSprinting() || !isCovered((LivingEntity) hidden)) {
			return false;
		}
		return !seeker.closerThan(hidden, TinyAnimals.is(seeker) ? CLOSE_TO_TINY : CLOSE);
	}

	/** Whether there are leaves or stalks all around. */
	public static boolean isCovered(LivingEntity hidden) {
		return isPlant(hidden.getInBlockState()) && isPlant(hidden.level().getBlockState(BlockPos.containing(hidden.getEyePosition())))
			|| Foliage.isInside(hidden);
	}

	private static boolean isPlant(BlockState state) {
		return state.getBlock() instanceof VegetationBlock
			|| state.getBlock() instanceof GrowingPlantBlock
			|| state.getBlock() instanceof VineBlock
			|| state.getBlock() instanceof SugarCaneBlock
			|| state.getBlock() instanceof HangingRootsBlock;
	}

	/** Whether this chase is after someone tiny, by someone who is not. */
	public static boolean isHardToFollow(Mob seeker, Entity target) {
		return TinySize.isTiny(target) && !TinyAnimals.is(seeker);
	}
}
