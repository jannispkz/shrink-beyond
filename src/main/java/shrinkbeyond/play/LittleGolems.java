package shrinkbeyond.play;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.animal.golem.SnowGolem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarvedPumpkinBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.pattern.BlockPattern;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.little.LittleThrown;
import shrinkbeyond.mixin.LittleGolemPumpkinAccessor;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.size.TinyAnimals;

/** Little snow and iron golems, which come to life from little blocks as big ones do from big ones. */
public final class LittleGolems {
	private LittleGolems() {
	}

	/**
	 * Wakes the golem that the little pumpkin at this pixel completes, when it completes one.
	 *
	 * @param builder who put the pumpkin there, or null when a dispenser did
	 */
	public static void build(ServerLevel level, BlockPos pumpkin, @Nullable Player builder) {
		PixelLevel pixels = new PixelLevel(level);
		BlockState head = pixels.getBlockState(pumpkin);
		if (!(head.getBlock() instanceof CarvedPumpkinBlock)) {
			return;
		}
		LittleGolemPumpkinAccessor shapes = (LittleGolemPumpkinAccessor) head.getBlock();
		BlockPattern.BlockPatternMatch match = shapes.shrinkbeyond$snowGolem().find(pixels, pumpkin);
		Mob golem;
		int middle;
		if (match != null) {
			golem = EntityTypes.SNOW_GOLEM.create(level, EntitySpawnReason.TRIGGERED);
			middle = 0;
		} else {
			match = shapes.shrinkbeyond$ironGolem().find(pixels, pumpkin);
			if (match == null) {
				return;
			}
			IronGolem iron = EntityTypes.IRON_GOLEM.create(level, EntitySpawnReason.TRIGGERED);
			if (iron != null) {
				iron.setPlayerCreated(true);
			}
			golem = iron;
			middle = 1;
		}
		BlockPos feet = match.getBlock(middle, 2, 0).getPos();
		for (int across = 0; across < match.getWidth(); across++) {
			for (int down = 0; down < match.getHeight(); down++) {
				if (!match.getBlock(across, down, 0).getState().isAir()) {
					pixels.set(match.getBlock(across, down, 0).getPos(), Pixel.AIR);
				}
			}
		}
		// An arm of it may be on somebody else's land, or a torch that hangs on it.
		if (golem == null || !Support.settle(level, pixels, builder)) {
			return;
		}
		Vec3 at = new Vec3(feet.getX() + 0.5, feet.getY() + 0.05, feet.getZ() + 0.5).scale(1.0 / PixelGrid.SIZE);
		golem.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
		TinyAnimals.shrink(golem);
		level.addFreshEntity(golem);
	}

	/** The thin snow a snow golem leaves where it walks, a pixel high. */
	public static void snow(ServerLevel level, Entity golem) {
		PixelLevel pixels = new PixelLevel(level);
		BlockState snow = Blocks.SNOW.defaultBlockState();
		for (int i = 0; i < 4; i++) {
			BlockPos at = BlockPos.containing(
				golem.getX() * PixelGrid.SIZE + (i % 2 * 2 - 1) * 0.25, golem.getY() * PixelGrid.SIZE,
				golem.getZ() * PixelGrid.SIZE + (i / 2 % 2 * 2 - 1) * 0.25
			);
			BlockState there = level.getBlockState(PixelLevel.blockOf(at));
			// It does not go into big grass, flowers and the like, which would be cut up for it.
			if ((there.isAir() || there.getBlock() instanceof PixelBlock) && pixels.canChange(at) && pixels.pixel(at).isAir()
				&& snow.canSurvive(pixels, at)) {
				pixels.set(at, Pixel.built(snow));
			}
		}
		if (!pixels.after().isEmpty()) {
			pixels.write();
		}
	}

	public static void throwSnowball(SnowGolem golem, LivingEntity target) {
		ServerLevel level = (ServerLevel) golem.level();
		Vec3 from = golem.getEyePosition();
		LittleThrown.shoot(level, from, target.getEyePosition().subtract(from).normalize(), new ItemStack(Items.SNOWBALL), false);
		golem.playSound(SoundEvents.SNOW_GOLEM_SHOOT, 1.0F, 0.4F / (golem.getRandom().nextFloat() * 0.4F + 0.8F));
	}
}
