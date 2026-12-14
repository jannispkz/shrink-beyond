package shrinkbeyond.little;

import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.world.phys.EntityHitResult;
import javax.annotation.Nullable;
import java.util.function.Predicate;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.size.TinySize;

/** Minecarts and things in the air, the size of tiny players. */
public final class Littles {
	private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, ShrinkBeyond.ID);

	private static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, ShrinkBeyond.ID);
	/** Smoke as small as what it comes from. The game's own smoke stays big, as it mostly comes from big things. */
	public static final RegistryObject<SimpleParticleType> SMOKE = PARTICLES.register("little_smoke", () -> new SimpleParticleType(false));

	public static final RegistryObject<EntityType<LittleCart>> CART = TYPES.register("little_cart", () -> EntityType.Builder
		.<LittleCart>of(LittleCart::new, MobCategory.MISC)
		.sized(0.98F / 16, 0.7F / 16).passengerAttachments(0.1875F / 16).clientTrackingRange(5).updateInterval(1).build(TYPES.key("little_cart")));
	public static final RegistryObject<EntityType<LittleArrow>> ARROW = TYPES.register("little_arrow", () -> EntityType.Builder
		.<LittleArrow>of(LittleArrow::new, MobCategory.MISC)
		.sized(0.5F / 16, 0.5F / 16).eyeHeight(0.13F / 16).clientTrackingRange(4).updateInterval(2).build(TYPES.key("little_arrow")));
	public static final RegistryObject<EntityType<LittleThrown>> THROWN = TYPES.register("little_thrown", () -> EntityType.Builder
		.<LittleThrown>of(LittleThrown::new, MobCategory.MISC)
		.sized(0.25F / 16, 0.25F / 16).clientTrackingRange(4).updateInterval(10).build(TYPES.key("little_thrown")));
	public static final RegistryObject<EntityType<LittleTrident>> TRIDENT = TYPES.register("little_trident", () -> EntityType.Builder
		.<LittleTrident>of(LittleTrident::new, MobCategory.MISC)
		.sized(0.5F / 16, 0.5F / 16).eyeHeight(0.13F / 16).clientTrackingRange(4).updateInterval(2).build(TYPES.key("little_trident")));
	public static final RegistryObject<EntityType<LittleHook>> HOOK = TYPES.register("little_hook", () -> EntityType.Builder
		.<LittleHook>of(LittleHook::new, MobCategory.MISC)
		.noSave().noSummon().sized(0.25F / 16, 0.25F / 16).clientTrackingRange(4).updateInterval(1).build(TYPES.key("little_hook")));
	public static final RegistryObject<EntityType<LittleTnt>> TNT = TYPES.register("little_tnt", () -> EntityType.Builder
		.<LittleTnt>of(LittleTnt::new, MobCategory.MISC)
		.noSave().noSummon().sized(0.98F / 16, 0.98F / 16).eyeHeight(0.15F / 16).clientTrackingRange(5).updateInterval(1).build(TYPES.key("little_tnt")));
	public static final RegistryObject<EntityType<LittleBoat>> BOAT = TYPES.register("little_boat", () -> EntityType.Builder
		.<LittleBoat>of(LittleBoat::new, MobCategory.MISC)
		.sized(1.375F / 16, 0.5625F / 16).eyeHeight(0.5625F / 16).clientTrackingRange(5).build(TYPES.key("little_boat")));
	public static final RegistryObject<EntityType<LittleCushion>> CUSHION = TYPES.register("little_cushion", () -> EntityType.Builder
		.<LittleCushion>of(LittleCushion::new, MobCategory.MISC)
		.noLootTable().sized(1.0F / 16, 0.25F / 16).clientTrackingRange(5).updateInterval(Integer.MAX_VALUE).dontTrackDeltas().build(TYPES.key("little_cushion")));

	private Littles() {
	}

	public static void register(BusGroup group) {
		TYPES.register(group);
		PARTICLES.register(group);
		TinyHands.register();
		OutOfDispensers.register(group);
	}

	/**
	 * What something this small runs into first on its way. The game's own search gives everything a third of a block of
	 * room, and then misses whatever it starts that close to.
	 */
	@Nullable
	static EntityHitResult entityInPath(Entity shot, Vec3 from, Vec3 to, Predicate<Entity> canHit) {
		EntityHitResult first = null;
		double nearest = Double.MAX_VALUE;
		for (Entity target : shot.level().getEntities(shot, shot.getBoundingBox().expandTowards(to.subtract(from)).inflate(1.0), canHit)) {
			AABB box = target.getBoundingBox().inflate(0.3 * TinySize.TINY_SCALE);
			Optional<Vec3> at = box.contains(from) ? Optional.of(from) : box.clip(from, to);
			if (at.isPresent() && from.distanceToSqr(at.get()) < nearest) {
				nearest = from.distanceToSqr(at.get());
				first = new EntityHitResult(target, at.get());
			}
		}
		return first;
	}

	/** The pixel a shot ran into, counting in pixels. */
	public static BlockPos pixelHit(BlockHitResult hit) {
		Vec3 inside = hit.getLocation().subtract(Vec3.atLowerCornerOf(hit.getDirection().getUnitVec3i()).scale(1.0E-4));
		return BlockPos.containing(inside.scale(PixelGrid.SIZE));
	}
}
