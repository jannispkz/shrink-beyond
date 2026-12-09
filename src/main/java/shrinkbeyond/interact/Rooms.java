package shrinkbeyond.interact;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.eventbus.api.IEventBus;

/** Blocks with a hole to walk or climb into. */
public final class Rooms {
	/** The holes of a carved face as seen from the front, top row first. Everything below the mouth is floor. */
	private static final String[] FACE = {
		"................",
		"................",
		"....##....#.....",
		"....###..###....",
		"...####..####...",
		"...####..####...",
		"...####..#####..",
		"....##....####..",
		"................",
		"...#.#..#..#.#..",
		"..############..",
		"..#############.",
	};

	private Rooms() {
	}

	public static void register(IEventBus bus) {
		TinyShapes.room(state -> state.is(Blocks.CARVED_PUMPKIN), Rooms::pumpkin, state -> Blocks.PUMPKIN.defaultBlockState());
		// The inside of a lantern glows.
		TinyShapes.room(state -> state.is(Blocks.JACK_O_LANTERN), Rooms::pumpkin, state -> Blocks.OCHRE_FROGLIGHT.defaultBlockState());
	}

	private static VoxelShape pumpkin(BlockState state) {
		List<VoxelShape> holes = new ArrayList<>();
		holes.add(TinyShapes.box(2, 4, 2, 14, 14, 14));
		for (int row = 0; row < FACE.length; row++) {
			for (int column = 0; column < FACE[row].length(); column++) {
				if (FACE[row].charAt(column) == '#') {
					// Seen from the front, the left side is the east.
					holes.add(TinyShapes.box(15 - column, 15 - row, 0, 16 - column, 16 - row, 2));
				}
			}
		}
		return TinyShapes.turn(TinyShapes.carve(holes.toArray(VoxelShape[]::new)), state.getValue(HorizontalDirectionalBlock.FACING));
	}
}
