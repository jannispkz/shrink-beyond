package shrinkbeyond.little;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.core.Position;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DispenseBehavior;
import net.minecraft.core.dispenser.DropItemDispenseBehavior;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.registries.DeferredRegister;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.play.BigDispensers;
import shrinkbeyond.play.TinyItem;

/** A tiny thing that flies still does so out of a big dispenser, and stays tiny. The rest does its tiny job. */
public final class OutOfDispensers implements DispenseBehavior {
	private static final DeferredRegister<MapCodec<? extends DispenseBehavior>> TYPES = DeferredRegister.create(Registries.DISPENSE_BEHAVIOR_TYPE, ShrinkBeyond.ID);
	private static final MapCodec<OutOfDispensers> CODEC = MapCodec.unit(new OutOfDispensers());

	/** What every tiny thing says a dispenser should do with it. */
	public static final ResourceKey<List<DispenseBehavior>> TINY = ResourceKey.create(Registries.DISPENSE_BEHAVIOR, ShrinkBeyond.id("tiny"));

	static {
		TYPES.register("tiny", () -> CODEC);
	}

	private OutOfDispensers() {
	}

	static void register(BusGroup group) {
		TYPES.register(group);
	}

	@Override
	public DispenseResult execute(BlockSource source, ItemStack stack) {
		if (!LittleThrown.flies(TinyItem.grow(stack).getItem())) {
			ItemStack done = BigDispensers.dispense(source, stack);
			return done != null ? DispenseResult.success(done) : DropItemDispenseBehavior.INSTANCE.execute(source, stack);
		}
		Direction facing = source.state().getValue(DispenserBlock.FACING);
		Position mouth = DispenserBlock.getDispensePosition(source);
		Vec3 from = new Vec3(mouth.x(), mouth.y(), mouth.z());
		ItemStack one = stack.split(1);
		if (TinyItem.grow(one).getItem() instanceof ArrowItem) {
			LittleArrow.shoot(source.level(), from, facing, one, true);
		} else {
			LittleThrown.shoot(source.level(), from, Vec3.atLowerCornerOf(facing.getUnitVec3i()), TinyItem.grow(one), true);
		}
		return DispenseResult.success(stack);
	}

	@Override
	public MapCodec<OutOfDispensers> codec() {
		return CODEC;
	}
}
