package shrinkbeyond.depth;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.ShrinkBeyond;

/** The worlds you reach by shrinking further once you are a speck, from big to small. */
public enum Depth {
	/** The gap between two pixels, finally big enough to jump into. */
	GAP,
	MICROBES,
	/** Floating spongy balls. */
	ATOMS,
	/** Inside one of those balls. */
	INSIDE,
	/** The core of the atom, a pile of glowing marbles. */
	MARBLES,
	/** Everything is made of these, and they never stand still. */
	STRINGS,
	/** Space itself, which turns out to be full of bubbles. */
	FOAM,
	/** And the bubbles are only ones and zeros. */
	NUMBERS,
	/** Nothing is smaller than this. There is nothing here but a way home. */
	WHITE;

	public final ResourceKey<Level> level = ResourceKey.create(Registries.DIMENSION, ShrinkBeyond.id(this.name().toLowerCase()));

	/** Null in all the normal worlds. */
	@Nullable
	public static Depth of(Level level) {
		return of(level.dimension());
	}

	@Nullable
	public static Depth of(ResourceKey<Level> level) {
		if (!level.identifier().getNamespace().equals(ShrinkBeyond.ID)) {
			return null;
		}
		for (Depth depth : values()) {
			if (depth.level == level) {
				return depth;
			}
		}
		return null;
	}

	public ServerLevel get(MinecraftServer server) {
		return server.getLevel(this.level);
	}

	@Nullable
	public Depth smaller() {
		return this == WHITE ? null : values()[this.ordinal() + 1];
	}

	/** Null when the next bigger world is the real one. */
	@Nullable
	public Depth bigger() {
		return this == GAP ? null : values()[this.ordinal() - 1];
	}
}
