package shrinkbeyond.little;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.PaintingVariantTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.decoration.painting.PaintingVariant;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.giant.Protection;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinyVoices;

/** Item frames and paintings a sixteenth of the size, which hang on single pixels. */
public final class Hangings {
	private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, ShrinkBeyond.ID);

	public static final RegistryObject<EntityType<LittleFrame>> FRAME = TYPES.register("little_frame", () -> EntityType.Builder
		.<LittleFrame>of(LittleFrame::new, MobCategory.MISC)
		.sized(0.05F, 0.05F).clientTrackingRange(4).updateInterval(Integer.MAX_VALUE)
		.build(TYPES.key("little_frame")));
	public static final RegistryObject<EntityType<LittlePainting>> PAINTING = TYPES.register("little_painting", () -> EntityType.Builder
		.<LittlePainting>of(LittlePainting::new, MobCategory.MISC)
		.sized(0.05F, 0.05F).clientTrackingRange(4).updateInterval(Integer.MAX_VALUE)
		.build(TYPES.key("little_painting")));

	private Hangings() {
	}

	public static void register(BusGroup group) {
		TYPES.register(group);
	}

	public static boolean isOne(ItemStack held) {
		if (!TinyItem.isTiny(held)) {
			return false;
		}
		ItemStack normal = TinyItem.grow(held);
		return normal.is(Items.ITEM_FRAME) || normal.is(Items.GLOW_ITEM_FRAME) || normal.is(Items.PAINTING);
	}

	/** Hangs it on the face a tiny player clicked. */
	public static boolean hang(Player player, ItemStack held, BlockHitResult hit) {
		Level level = player.level();
		Direction face = hit.getDirection();
		BlockPos pixel = PixelRegion.inFrontOf(hit, 1).first();
		boolean painting = TinyItem.grow(held).is(Items.PAINTING);
		if (painting && face.getAxis().isVertical() || !player.mayBuild() || !Protection.letsChange(player, PixelLevel.blockOf(pixel))) {
			return false;
		}
		HangingEntity made = painting ? painting(level, pixel, face) : frame(level, pixel, face, TinyItem.grow(held).is(Items.GLOW_ITEM_FRAME));
		if (made == null) {
			return false;
		}
		if (!level.isClientSide()) {
			made.playPlacementSound();
			level.addFreshEntity(made);
			made.gameEvent(GameEvent.ENTITY_PLACE, player);
		}
		held.consume(1, player);
		return true;
	}

	private static LittleFrame frame(Level level, BlockPos pixel, Direction face, boolean glowing) {
		LittleFrame frame = new LittleFrame(FRAME.get(), level);
		frame.hangAt(pixel, face);
		frame.setGlowing(glowing);
		return frame.survives() ? frame : null;
	}

	/** One of the biggest pictures that fits there, as the game picks them. */
	private static LittlePainting painting(Level level, BlockPos pixel, Direction face) {
		LittlePainting painting = new LittlePainting(PAINTING.get(), level);
		painting.hangAt(pixel, face);
		List<Holder<PaintingVariant>> fitting = new ArrayList<>();
		level.registryAccess().lookupOrThrow(Registries.PAINTING_VARIANT).getTagOrEmpty(PaintingVariantTags.PLACEABLE).forEach(fitting::add);
		fitting.removeIf(variant -> {
			painting.show(variant);
			return !painting.survives();
		});
		int biggest = fitting.stream().mapToInt(variant -> variant.value().area()).max().orElse(0);
		fitting.removeIf(variant -> variant.value().area() < biggest);
		return Util.getRandomSafe(fitting, level.getRandom()).map(variant -> {
			painting.show(variant);
			return painting;
		}).orElse(null);
	}

	/** Moves what falls out of it as close as it belongs, or it would end up behind the wall across from it. */
	static ItemEntity inFront(HangingEntity hanging, ItemEntity item) {
		Vec3 out = Vec3.atLowerCornerOf(hanging.getDirection().getUnitVec3i()).multiply(1.0, 0.0, 1.0).scale(0.15 / PixelGrid.SIZE);
		item.setPos(hanging.getX() + out.x, item.getY(), hanging.getZ() + out.z);
		return item;
	}

	/** Whether every pixel behind it holds it, and nothing else hangs there. */
	static boolean holds(HangingEntity hanging) {
		Level level = hanging.level();
		Direction face = hanging.getDirection();
		if (!level.noCollision(hanging)) {
			return false;
		}
		PixelLevel pixels = new PixelLevel(level);
		AABB behind = hanging.getBoundingBox().move(face.step().mul(-0.5F / PixelGrid.SIZE)).deflate(1.0E-5);
		for (BlockPos pixel : BlockPos.betweenClosed(pixelOf(behind.minX, behind.minY, behind.minZ), pixelOf(behind.maxX, behind.maxY, behind.maxZ))) {
			BlockState state = pixels.getBlockState(pixel);
			if (!state.isSolid() && !(face.getAxis().isHorizontal() && DiodeBlock.isDiode(state))) {
				return false;
			}
		}
		return level.getEntitiesOfClass(HangingEntity.class, hanging.getBoundingBox(), other -> other != hanging).isEmpty();
	}

	private static BlockPos pixelOf(double x, double y, double z) {
		return BlockPos.containing(x * PixelGrid.SIZE, y * PixelGrid.SIZE, z * PixelGrid.SIZE);
	}

	static void sound(HangingEntity hanging, SoundEvent sound) {
		TinyVoices.little(hanging.level(), null, hanging.position(), sound, hanging.getSoundSource(), 1.0F, 1.0F);
	}
}
