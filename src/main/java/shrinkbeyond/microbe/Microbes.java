package shrinkbeyond.microbe;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.component.TypedEntityData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.depth.Depth;

/** Everything alive in the world of microbes, and how much of it there is. */
public final class Microbes {
	private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, ShrinkBeyond.ID);
	private static final DeferredRegister<Item> EGGS = DeferredRegister.create(Registries.ITEM, ShrinkBeyond.ID);

	public static final RegistryObject<EntityType<RodBacterium>> ROD = register("rod_bacterium", RodBacterium::new, 1.5F, 1.2F);
	public static final RegistryObject<EntityType<BallBacteria>> BALLS = register("ball_bacteria", BallBacteria::new, 1.4F, 1.4F);
	public static final RegistryObject<EntityType<SpiralBacterium>> SPIRAL = register("spiral_bacterium", SpiralBacterium::new, 0.9F, 0.9F);
	public static final RegistryObject<EntityType<Phage>> PHAGE = register("phage", Phage::new, 0.9F, 2.0F);

	private static final int MOST_AROUND_PLAYER = 22;
	private static final double NEAREST = 14.0;
	private static final double FURTHEST = 44.0;

	private Microbes() {
	}

	private static <T extends Microbe> RegistryObject<EntityType<T>> register(String name, EntityType.EntityFactory<T> factory, float width, float height) {
		RegistryObject<EntityType<T>> type = TYPES.register(name, () -> EntityType.Builder.of(factory, MobCategory.WATER_CREATURE)
			.sized(width, height).clientTrackingRange(6).updateInterval(2).build(TYPES.key(name)));
		EGGS.register(name + "_spawn_egg", () -> new SpawnEggItem(new Item.Properties().setId(EGGS.key(name + "_spawn_egg"))
			// What lives is registered after the items.
			.delayedComponent(DataComponents.ENTITY_DATA, context -> TypedEntityData.of(type.get(), new CompoundTag()))));
		return type;
	}

	public static void register(BusGroup group) {
		TYPES.register(group);
		EGGS.register(group);
		EntityAttributeCreationEvent.BUS.addListener(event -> {
			event.put(ROD.get(), Microbe.attributes(12.0, 0.1).build());
			event.put(BALLS.get(), Microbe.attributes(10.0, 0.03).build());
			event.put(SPIRAL.get(), Microbe.attributes(8.0, 0.11).build());
			event.put(PHAGE.get(), Microbe.attributes(6.0, 0.09).build());
		});
		TickEvent.LevelTickEvent.Post.BUS.addListener(event -> {
			if (event.level() instanceof ServerLevel level && Depth.of(level) == Depth.MICROBES && level.getGameTime() % 10 == 0) {
				for (ServerPlayer player : level.players()) {
					populate(level, player);
				}
			}
		});
	}

	private static void populate(ServerLevel level, ServerPlayer player) {
		if (player.isSpectator() || level.getEntitiesOfClass(Microbe.class, player.getBoundingBox().inflate(FURTHEST + 8.0)).size() >= MOST_AROUND_PLAYER) {
			return;
		}
		RandomSource random = level.getRandom();
		Vec3 direction = new Vec3(random.nextGaussian(), random.nextGaussian() * 0.6, random.nextGaussian()).normalize();
		BlockPos spot = BlockPos.containing(player.position().add(direction.scale(Mth.nextDouble(random, NEAREST, FURTHEST))));
		Supplier<? extends EntityType<? extends Microbe>> type = pick(random);
		if (level.isLoaded(spot) && BlockPos.betweenClosedStream(spot.offset(-1, -1, -1), spot.offset(1, 1, 1)).allMatch(pos -> level.getBlockState(pos).is(Blocks.WATER))) {
			Microbe microbe = type.get().create(level, EntitySpawnReason.NATURAL);
			if (microbe != null) {
				microbe.snapTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, random.nextFloat() * 360.0F, 0.0F);
				level.addFreshEntity(microbe);
			}
		}
	}

	private static Supplier<? extends EntityType<? extends Microbe>> pick(RandomSource random) {
		List<Supplier<? extends EntityType<? extends Microbe>>> types = List.of(ROD, ROD, ROD, ROD, BALLS, BALLS, BALLS, BALLS, SPIRAL, SPIRAL, PHAGE);
		return types.get(random.nextInt(types.size()));
	}
}
