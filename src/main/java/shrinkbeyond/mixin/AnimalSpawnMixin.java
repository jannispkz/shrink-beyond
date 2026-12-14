package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.fox.Fox;
import net.minecraft.world.entity.animal.cow.MushroomCow;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.animal.polarbear.PolarBear;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.animal.armadillo.Armadillo;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.Pixels;

/** Animals ask what kind of ground it is, and a bit of digging does not change that. */
@Mixin({
	Animal.class, Armadillo.class, Fox.class, Frog.class, Goat.class, MushroomCow.class, Parrot.class, PolarBear.class,
	Rabbit.class, Wolf.class
})
abstract class AnimalSpawnMixin {
	@Redirect(
		method = {
			"checkAnimalSpawnRules", "checkArmadilloSpawnRules", "checkFoxSpawnRules", "checkFrogSpawnRules",
			"checkGoatSpawnRules", "checkMushroomSpawnRules", "checkParrotSpawnRules", "checkPolarBearSpawnRules",
			"checkRabbitSpawnRules", "checkWolfSpawnRules"
		},
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/LevelAccessor;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;")
	)
	private static BlockState shrinkbeyond$dugGround(LevelAccessor level, BlockPos ground, EntityType<?> animal) {
		BlockState state = level.getBlockState(ground);
		return state.getBlock() instanceof PixelBlock && Pixels.canSpawnOn(level, ground, animal) ? Pixels.material(level, ground) : state;
	}
}
