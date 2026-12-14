package shrinkbeyond.giant;

import net.minecraft.world.level.block.sounds.BlockSoundSets;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import shrinkbeyond.ShrinkBeyond;

/** The things that come with being a giant. */
public final class GiantContent {
	private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, ShrinkBeyond.ID);
	private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, ShrinkBeyond.ID);
	private static final DeferredRegister<MapCodec<? extends ChunkGenerator>> GENERATORS = DeferredRegister.create(Registries.CHUNK_GENERATOR, ShrinkBeyond.ID);


	public static final ResourceKey<DamageType> STOMP = ResourceKey.create(Registries.DAMAGE_TYPE, ShrinkBeyond.id("stomp"));

	public static final RegistryObject<Block> SUN = BLOCKS.register("stolen_sun", () -> new SkyBlock(skyBlock("stolen_sun", 15, MapColor.GOLD)));
	public static final RegistryObject<Block> MOON = BLOCKS.register("stolen_moon", () -> new SkyBlock(skyBlock("stolen_moon", 12, MapColor.QUARTZ)));
	public static final RegistryObject<Item> SUN_ITEM = ITEMS.register("stolen_sun", () -> new SkyItem(SUN.get(), true, skyItem("stolen_sun")));
	public static final RegistryObject<Item> MOON_ITEM = ITEMS.register("stolen_moon", () -> new SkyItem(MOON.get(), false, skyItem("stolen_moon")));

	/** What the biggest of all walk on, up in space. */
	public static final RegistryObject<Block> FLOOR = BLOCKS.register("orbit_floor", () -> new OrbitFloorBlock(
		BlockBehaviour.Properties.of().setId(BLOCKS.key("orbit_floor"))
			.strength(-1.0F, 3600000.0F)
			.sound(BlockSoundSets.GRASS)
			.noLootTable()
			.noOcclusion()
			.noTerrainParticles()
			.pushReaction(PushReaction.IMMOVEABLE)
			.isValidSpawn((state, level, pos, type) -> false)
			.isSuffocating((state, level, pos) -> false)
			.isViewBlocking((state, level, pos, box) -> false)
	));

	static {
		GENERATORS.register("orbit", () -> OrbitGenerator.CODEC);
	}

	private GiantContent() {
	}

	public static void register(BusGroup group) {
		BLOCKS.register(group);
		ITEMS.register(group);
		GENERATORS.register(group);
	}

	private static BlockBehaviour.Properties skyBlock(String name, int light, MapColor color) {
		return BlockBehaviour.Properties.of().setId(BLOCKS.key(name))
			.mapColor(color)
			.strength(0.5F, 3600000.0F)
			.sound(BlockSoundSets.GLASS)
			.lightLevel(state -> light)
			.emissiveRendering(state -> true)
			.pushReaction(PushReaction.IMMOVEABLE)
			.isValidSpawn((state, level, pos, type) -> false);
	}

	private static Item.Properties skyItem(String name) {
		return new Item.Properties().setId(ITEMS.key(name)).useBlockDescriptionPrefix().stacksTo(1).fireResistant().rarity(Rarity.EPIC);
	}
}
