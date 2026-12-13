package shrinkbeyond.little;

import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.world.phys.EntityHitResult;
import javax.annotation.Nullable;
import java.util.function.Predicate;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Position;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DefaultDispenseItemBehavior;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.play.BigDispensers;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/** Minecarts and things in the air, the size of tiny players. */
public final class Littles {
	private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, ShrinkBeyond.ID);

	private static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, ShrinkBeyond.ID);
	/** Smoke as small as what it comes from. The game's own smoke stays big, as it mostly comes from big things. */
	public static final RegistryObject<SimpleParticleType> SMOKE = PARTICLES.register("little_smoke", () -> new SimpleParticleType(false));

	public static final RegistryObject<EntityType<LittleCart>> CART = TYPES.register("little_cart", () -> EntityType.Builder
		.<LittleCart>of(LittleCart::new, MobCategory.MISC)
		.sized(0.98F / 16, 0.7F / 16).passengerAttachments(0.1875F / 16).clientTrackingRange(5).updateInterval(1).build("little_cart"));
	public static final RegistryObject<EntityType<LittleArrow>> ARROW = TYPES.register("little_arrow", () -> EntityType.Builder
		.<LittleArrow>of(LittleArrow::new, MobCategory.MISC)
		.sized(0.5F / 16, 0.5F / 16).eyeHeight(0.13F / 16).clientTrackingRange(4).updateInterval(2).build("little_arrow"));
	public static final RegistryObject<EntityType<LittleThrown>> THROWN = TYPES.register("little_thrown", () -> EntityType.Builder
		.<LittleThrown>of(LittleThrown::new, MobCategory.MISC)
		.sized(0.25F / 16, 0.25F / 16).clientTrackingRange(4).updateInterval(10).build("little_thrown"));
	public static final RegistryObject<EntityType<LittleTrident>> TRIDENT = TYPES.register("little_trident", () -> EntityType.Builder
		.<LittleTrident>of(LittleTrident::new, MobCategory.MISC)
		.sized(0.5F / 16, 0.5F / 16).eyeHeight(0.13F / 16).clientTrackingRange(4).updateInterval(2).build("little_trident"));
	public static final RegistryObject<EntityType<LittleHook>> HOOK = TYPES.register("little_hook", () -> EntityType.Builder
		.<LittleHook>of(LittleHook::new, MobCategory.MISC)
		.noSave().noSummon().sized(0.25F / 16, 0.25F / 16).clientTrackingRange(4).updateInterval(1).build("little_hook"));
	public static final RegistryObject<EntityType<LittleTnt>> TNT = TYPES.register("little_tnt", () -> EntityType.Builder
		.<LittleTnt>of(LittleTnt::new, MobCategory.MISC)
		.noSave().noSummon().sized(0.98F / 16, 0.98F / 16).eyeHeight(0.15F / 16).clientTrackingRange(5).updateInterval(1).build("little_tnt"));
	public static final RegistryObject<EntityType<LittleBoat>> BOAT = TYPES.register("little_boat", () -> EntityType.Builder
		.<LittleBoat>of(LittleBoat::new, MobCategory.MISC)
		.sized(1.375F / 16, 0.5625F / 16).eyeHeight(0.5625F / 16).clientTrackingRange(5).build("little_boat"));

	private Littles() {
	}

	public static void register(IEventBus bus) {
		TYPES.register(bus);
		PARTICLES.register(bus);
		TinyHands.register();
		bus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(Littles::teachDispensers));
	}

	/** A tiny thing that flies still does so out of a big dispenser, and stays tiny. The rest does its tiny job. */
	private static void teachDispensers() {
		DispenserBlock.registerBehavior(TinyItem.shrink(new ItemStack(Items.SNOWBALL)).getItem(), new DefaultDispenseItemBehavior() {
			@Override
			protected ItemStack execute(BlockSource source, ItemStack stack) {
				if (!LittleThrown.flies(TinyItem.grow(stack).getItem())) {
					ItemStack done = BigDispensers.dispense(source, stack);
					return done != null ? done : super.execute(source, stack);
				}
				Direction facing = source.state().getValue(DispenserBlock.FACING);
				Position mouth = DispenserBlock.getDispensePosition(source);
				Vec3 from = new Vec3(mouth.x(), mouth.y(), mouth.z());
				ItemStack one = stack.split(1);
				if (TinyItem.grow(one).getItem() instanceof ArrowItem) {
					LittleArrow.shoot(source.level(), from, facing, one, true);
				} else {
					LittleThrown.shoot(source.level(), from, Vec3.atLowerCornerOf(facing.getNormal()), TinyItem.grow(one), true);
				}
				return stack;
			}
		});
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
		Vec3 inside = hit.getLocation().subtract(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(1.0E-4));
		return BlockPos.containing(inside.scale(PixelGrid.SIZE));
	}
}
