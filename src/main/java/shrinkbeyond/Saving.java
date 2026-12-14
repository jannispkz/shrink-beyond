package shrinkbeyond;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;

/** What the mod keeps is written down as plain tags. This is the way from there to what the game reads and writes, and back. */
public final class Saving {
	@SuppressWarnings("deprecation")
	private static final MapCodec<CompoundTag> WHOLE = MapCodec.assumeMapUnsafe(CompoundTag.CODEC);
	private static final DeferredRegister<EntityDataSerializer<?>> SERIALIZERS = DeferredRegister.create(ForgeRegistries.Keys.ENTITY_DATA_SERIALIZERS, ShrinkBeyond.ID);

	/** For an entity that tells everyone's game a whole tag. */
	public static final EntityDataSerializer<CompoundTag> SYNCED = EntityDataSerializer.forValueType(ByteBufCodecs.TRUSTED_COMPOUND_TAG);

	static {
		SERIALIZERS.register("tag", () -> SYNCED);
	}

	private Saving() {
	}

	static void register(BusGroup group) {
		SERIALIZERS.register(group);
	}

	/** Everything that was saved there. */
	@SuppressWarnings("deprecation")
	public static CompoundTag all(ValueInput input) {
		return input.read(WHOLE).orElseGet(CompoundTag::new);
	}

	/** Saves all of this along with what is there already. */
	@SuppressWarnings("deprecation")
	public static void add(ValueOutput output, CompoundTag tag) {
		output.store(WHOLE, tag);
	}

	public static ValueInput reader(HolderGetter.Provider registries, CompoundTag tag) {
		return TagValueInput.create(ProblemReporter.DISCARDING, registries, tag);
	}

	public static TagValueOutput writer(HolderGetter.Provider registries) {
		return TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
	}

	/** Makes one entity all that another one is, where it is and what it carries included. */
	public static void copy(Entity from, Entity to) {
		TagValueOutput all = writer(from.registryAccess());
		from.saveWithoutId(all);
		to.load(reader(from.registryAccess(), all.buildResult()));
	}

	/** What a block that is saved knows about the world it is in, also before it is in one. */
	public static HolderGetter.Provider registries(BlockEntity entity) {
		if (entity.getLevel() != null) {
			return entity.getLevel().registryAccess();
		}
		return ServerLifecycleHooks.getCurrentServer() != null ? ServerLifecycleHooks.getCurrentServer().registryAccess()
			: RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
	}

	/** An item, or nothing, as an empty tag. */
	public static CompoundTag item(HolderGetter.Provider registries, ItemStack stack) {
		return ItemStack.OPTIONAL_CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), stack).result()
			.map(CompoundTag.class::cast).orElseGet(CompoundTag::new);
	}

	/** The item that was saved there, or an empty one where it no longer exists. */
	public static ItemStack item(HolderGetter.Provider registries, CompoundTag tag) {
		return ItemStack.OPTIONAL_CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), tag).result().orElse(ItemStack.EMPTY);
	}

	public static CompoundTag items(HolderGetter.Provider registries, NonNullList<ItemStack> items) {
		TagValueOutput output = writer(registries);
		ContainerHelper.saveAllItems(output, items);
		return output.buildResult();
	}

	public static void items(HolderGetter.Provider registries, CompoundTag tag, NonNullList<ItemStack> into) {
		ContainerHelper.loadAllItems(reader(registries, tag), into);
	}

	public static void text(HolderGetter.Provider registries, CompoundTag tag, String key, Component text) {
		tag.store(key, ComponentSerialization.CODEC, registries.createSerializationContext(NbtOps.INSTANCE), text);
	}

	@Nullable
	public static Component text(HolderGetter.Provider registries, CompoundTag tag, String key) {
		return tag.read(key, ComponentSerialization.CODEC, registries.createSerializationContext(NbtOps.INSTANCE)).orElse(null);
	}
}
