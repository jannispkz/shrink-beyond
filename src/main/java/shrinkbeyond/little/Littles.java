package shrinkbeyond.little;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import shrinkbeyond.ShrinkBeyond;

/** Minecarts and arrows the size of tiny players. */
public final class Littles {
	private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, ShrinkBeyond.ID);

	public static final RegistryObject<EntityType<LittleCart>> CART = TYPES.register("little_cart", () -> EntityType.Builder
		.<LittleCart>of(LittleCart::new, MobCategory.MISC)
		.sized(0.98F / 16, 0.7F / 16).passengerAttachments(0.1875F / 16).clientTrackingRange(5).updateInterval(1).build("little_cart"));
	public static final RegistryObject<EntityType<LittleArrow>> ARROW = TYPES.register("little_arrow", () -> EntityType.Builder
		.<LittleArrow>of(LittleArrow::new, MobCategory.MISC)
		.sized(0.5F / 16, 0.5F / 16).eyeHeight(0.13F / 16).clientTrackingRange(4).updateInterval(2).build("little_arrow"));

	private Littles() {
	}

	public static void register(IEventBus bus) {
		TYPES.register(bus);
	}
}
