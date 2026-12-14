package shrinkbeyond.depth;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.registries.DeferredRegister;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.microbe.Microbes;

/** Registers everything the small worlds are made of. */
public final class Depths {
	private static final DeferredRegister<MapCodec<? extends ChunkGenerator>> GENERATORS = DeferredRegister.create(Registries.CHUNK_GENERATOR, ShrinkBeyond.ID);

	static {
		GENERATORS.register("gap", () -> GapGenerator.CODEC);
		GENERATORS.register("microbes", () -> MicrobeGenerator.CODEC);
		GENERATORS.register("atoms", () -> AtomGenerator.CODEC);
		GENERATORS.register("empty", () -> EmptyGenerator.CODEC);
		GENERATORS.register("marbles", () -> PileGenerator.Kind.MARBLES.codec);
		GENERATORS.register("strings", () -> StringGenerator.CODEC);
		GENERATORS.register("foam", () -> PileGenerator.Kind.FOAM.codec);
		GENERATORS.register("numbers", () -> NumberGenerator.CODEC);
		GENERATORS.register("white", () -> WhiteGenerator.CODEC);
	}

	private Depths() {
	}

	public static void register(BusGroup group) {
		GENERATORS.register(group);
		DepthBlocks.register(group);
		Microbes.register(group);
		Journey.register();
		Homecoming.register();
		Watching.register(group);
	}
}
