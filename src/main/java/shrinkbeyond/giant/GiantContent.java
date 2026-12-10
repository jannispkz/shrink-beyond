package shrinkbeyond.giant;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import shrinkbeyond.ShrinkBeyond;

/** The things that come with being a giant. */
public final class GiantContent {
	private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, ShrinkBeyond.ID);
	private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, ShrinkBeyond.ID);
	private static final DeferredRegister<MapCodec<? extends ChunkGenerator>> GENERATORS = DeferredRegister.create(Registries.CHUNK_GENERATOR, ShrinkBeyond.ID);

	/** Turn this off and giants stay big, but break and hurt nothing by walking around. */
	public static final GameRules.Key<GameRules.BooleanValue> STOMPING = GameRules.register(
		"giantStomping", GameRules.Category.PLAYER, GameRules.BooleanValue.create(true, (server, value) -> SkyBodies.tellEveryone(server))
	);
	public static final ResourceKey<DamageType> STOMP = ResourceKey.create(Registries.DAMAGE_TYPE, ShrinkBeyond.id("stomp"));

	public static final RegistryObject<Block> SUN = BLOCKS.register("stolen_sun", () -> new SkyBlock(true, skyBlock(15, MapColor.GOLD)));
	public static final RegistryObject<Block> MOON = BLOCKS.register("stolen_moon", () -> new SkyBlock(false, skyBlock(12, MapColor.QUARTZ)));
	public static final RegistryObject<Item> SUN_ITEM = ITEMS.register("stolen_sun", () -> new SkyItem(SUN.get(), true, skyItem()));
	public static final RegistryObject<Item> MOON_ITEM = ITEMS.register("stolen_moon", () -> new SkyItem(MOON.get(), false, skyItem()));

	/** What the biggest of all walk on, up in space. */
	public static final RegistryObject<Block> FLOOR = BLOCKS.register("orbit_floor", () -> new OrbitFloorBlock(
		BlockBehaviour.Properties.of()
			.strength(-1.0F, 3600000.0F)
			.sound(SoundType.GRASS)
			.noLootTable()
			.noOcclusion()
			.noTerrainParticles()
			.pushReaction(PushReaction.BLOCK)
			.isValidSpawn((state, level, pos, type) -> false)
			.isSuffocating((state, level, pos) -> false)
			.isViewBlocking((state, level, pos) -> false)
	));

	static {
		GENERATORS.register("orbit", () -> OrbitGenerator.CODEC);
	}

	private GiantContent() {
	}

	public static void register(IEventBus bus) {
		BLOCKS.register(bus);
		ITEMS.register(bus);
		GENERATORS.register(bus);
	}

	private static BlockBehaviour.Properties skyBlock(int light, MapColor color) {
		return BlockBehaviour.Properties.of()
			.mapColor(color)
			.strength(0.5F, 3600000.0F)
			.sound(SoundType.GLASS)
			.lightLevel(state -> light)
			.emissiveRendering((state, level, pos) -> true)
			.pushReaction(PushReaction.BLOCK)
			.isValidSpawn((state, level, pos, type) -> false);
	}

	private static Item.Properties skyItem() {
		return new Item.Properties().stacksTo(1).fireResistant().rarity(Rarity.EPIC);
	}
}
