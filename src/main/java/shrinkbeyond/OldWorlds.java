package shrinkbeyond;

import com.mojang.datafixers.DSL.TypeReference;
import com.mojang.datafixers.DataFixer;
import com.mojang.datafixers.schemas.Schema;
import com.mojang.serialization.Dynamic;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import org.jetbrains.annotations.Nullable;

/**
 * Brings what the mod saved over from older versions of Minecraft. The game does that for its own things, but leaves alone
 * what it does not know, and everything that lies in there, such as the blocks of a tiny house.
 */
public final class OldWorlds {
	/** The version of Minecraft that the mod began with. What says nothing about its version is from then. */
	private static final int FIRST = 3955;

	private static final String OURS = ShrinkBeyond.ID + ":";
	private static final String PIXELS = OURS + "pixels";
	private static final String TINY = OURS + "tiny";
	private static final String DUG = OURS + "dug";

	/** On tiny items from back then, which were made out of what their normal versions were like at the time. */
	public static final String AGED = "aged";

	/** What something is really called while it goes by the name of something of the game. */
	private static final String REAL = OURS + "real";

	/**
	 * Entities are saved just like one of the game that they are made from, and have to change just like it. The game would
	 * also leave everything else in a chunk alone in which there is a single entity that it does not know.
	 */
	private static final Map<String, String> STAND_INS = Map.of(
		"little_frame", "item_frame", "little_painting", "painting", "little_boat", "boat", "little_cart", "minecart",
		"little_arrow", "arrow", "little_thrown", "snowball", "little_trident", "trident", "little_tnt", "tnt", "pixels", "bell"
	);
	private static final String ANY_ENTITY = "giant";

	/** Where in their own things blocks and items are kept that the game does not see. */
	private static final Set<String> KEPT = Set.of("Inside", "GloveCompartment", "block");

	/** The names that blocks have in there, which were called by their name at first and later by their id, like items. */
	private static final Set<String> STATES = Set.of("materials", "before", "block");

	/** These have nothing of the mod, and are by far the biggest part of a chunk. */
	private static final Set<String> SKIPPED = Set.of("sections", "Heightmaps", "structures", "PostProcessing");

	private static final Map<String, String> RULES = Map.of("giantStomping", OURS + "giant_stomping", "tinyMonsters", OURS + "tiny_monsters");

	private OldWorlds() {
	}

	/** What the game updates everything with, but it knows the things of the mod as well. */
	public record Fixer(DataFixer game) implements DataFixer {
		@Override
		@SuppressWarnings("unchecked")
		public <T> Dynamic<T> update(TypeReference type, Dynamic<T> input, int from, int to) {
			if (from >= to || !(input.getValue() instanceof CompoundTag tag)) {
				return this.game.update(type, input, from, to);
			}
			if (type == References.LEVEL) {
				// Who plays alone is kept in here too, but the game updates that on its own afterwards.
				return this.game.update(type, new Dynamic<>(input.getOps(), (T) each(tag, OldWorlds::level)), from, to);
			}
			Dynamic<T> updated = this.game.update(type, new Dynamic<>(input.getOps(), (T) disguise(tag)), from, to);
			return new Dynamic<>(updated.getOps(), (T) new Way(this, from, to).finish((Tag) updated.getValue()));
		}

		@Override
		public Schema getSchema(int version) {
			return this.game.getSchema(version);
		}
	}

	/** Something of the mod's own that the game never updates. */
	static CompoundTag update(CompoundTag saved) {
		int now = SharedConstants.getCurrentVersion().dataVersion().version();
		int from = saved.getIntOr("version", FIRST);
		return from < now ? new Way(DataFixers.getDataFixer(), from, now).inside(saved) : saved;
	}

	static void sign(CompoundTag saved) {
		saved.putInt("version", SharedConstants.getCurrentVersion().dataVersion().version());
	}

	/** Entities, also in saved structures, and blocks of pixels. Items and much else have names like these too. */
	private static boolean isDisguised(String id, CompoundTag tag) {
		return id.equals(PIXELS) || id.startsWith(OURS) && tag.contains("Pos");
	}

	private static Tag disguise(Tag tag) {
		if (tag instanceof ListTag list) {
			return each(list, OldWorlds::disguise);
		}
		if (!(tag instanceof CompoundTag compound)) {
			return tag;
		}
		CompoundTag disguised = each(compound, (key, value) -> key.equals(DUG) ? value : disguise(value));
		String id = compound.getStringOr("id", "");
		if (!isDisguised(id, compound)) {
			return disguised;
		}
		disguised = disguised == compound ? copy(compound) : disguised;
		disguised.putString(REAL, id);
		disguised.putString("id", "minecraft:" + STAND_INS.getOrDefault(id.substring(OURS.length()), ANY_ENTITY));
		return disguised;
	}

	@Nullable
	private static Tag level(String key, Tag value) {
		if (!(value instanceof CompoundTag tag)) {
			return value;
		}
		return switch (key) {
			case "GameRules" -> rules(tag);
			case "WorldGenSettings", "dimensions" -> each(tag, OldWorlds::level);
			// There used to be another small world. The game does not open saves that still mention it.
			case OURS + "crumbs" -> null;
			default -> value;
		};
	}

	private static CompoundTag rules(CompoundTag saved) {
		CompoundTag rules = copy(saved);
		RULES.forEach((before, now) -> {
			if (rules.contains(before)) {
				rules.put(now, ByteTag.valueOf(!rules.getStringOr(before, "").equals("false")));
				rules.remove(before);
			}
		});
		return rules;
	}

	private record Way(DataFixer fixer, int from, int to) {
		/** Gives everything of the mod its own name back, and updates what is in there. */
		Tag finish(Tag tag) {
			if (tag instanceof ListTag list) {
				return each(list, this::finish);
			}
			if (!(tag instanceof CompoundTag compound)) {
				return tag;
			}
			String real = compound.getString(REAL).orElse(null);
			if (real != null) {
				CompoundTag own = copy(compound);
				own.remove(REAL);
				own.putString("id", real);
				return real.equals(PIXELS) ? this.inside(own) : each(own, (key, value) -> KEPT.contains(key) ? this.inside(key, value) : this.finish(value));
			}
			CompoundTag finished = each(compound, (key, value) -> key.equals(DUG) ? this.inside(key, value) : this.finish(value));
			String content = compound.getString(TINY).orElse(null);
			if (content != null) {
				finished = finished == compound ? copy(compound) : finished;
				finished.put(TINY, this.update(References.ITEM_NAME, StringTag.valueOf(content)));
				finished.put(OURS + AGED, new CompoundTag());
			}
			return finished;
		}

		CompoundTag inside(CompoundTag tag) {
			return each(tag, this::inside);
		}

		private Tag inside(String key, Tag tag) {
			return switch (tag) {
				case ListTag list -> each(list, value -> this.inside(key, value));
				case CompoundTag named when named.contains("Name") || named.contains("id") -> this.update(STATES.contains(key) ? References.BLOCK_STATE : References.ITEM_STACK, named);
				case CompoundTag compound -> this.inside(compound);
				case StringTag name -> {
					TypeReference type = typeOf(key);
					yield type == null ? tag : this.update(type, tag);
				}
				default -> tag;
			};
		}

		@Nullable
		private static TypeReference typeOf(String key) {
			return switch (key) {
				case "block" -> References.BLOCK_NAME;
				case "into" -> References.ITEM_NAME;
				case "name", "messages", "filtered_messages" -> References.TEXT_COMPONENT;
				default -> null;
			};
		}

		private Tag update(TypeReference type, Tag tag) {
			return this.fixer.update(type, new Dynamic<>(NbtOps.INSTANCE, tag), this.from, this.to).getValue();
		}
	}

	private interface Change {
		/** Null for what has to go. */
		@Nullable
		Tag of(String key, Tag value);
	}

	/** The same tag when nothing in it changes, as most of a world has nothing of the mod. */
	private static CompoundTag each(CompoundTag tag, Change change) {
		CompoundTag changed = tag;
		for (String key : List.copyOf(tag.keySet())) {
			Tag before = tag.get(key);
			Tag after = SKIPPED.contains(key) ? before : change.of(key, before);
			if (after != before) {
				changed = changed == tag ? copy(tag) : changed;
				if (after == null) {
					changed.remove(key);
				} else {
					changed.put(key, after);
				}
			}
		}
		return changed;
	}

	private static ListTag each(ListTag list, UnaryOperator<Tag> change) {
		ListTag changed = list;
		for (int i = 0; i < list.size(); i++) {
			Tag before = list.get(i);
			Tag after = change.apply(before);
			if (after != before) {
				if (changed == list) {
					changed = new ListTag();
					changed.addAll(list);
				}
				changed.set(i, after);
			}
		}
		return changed;
	}

	private static CompoundTag copy(CompoundTag tag) {
		CompoundTag copy = new CompoundTag();
		tag.forEach(copy::put);
		return copy;
	}
}
