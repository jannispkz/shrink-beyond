package shrinkbeyond.car;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import shrinkbeyond.ShrinkBeyond;

public final class ToyCars {
	private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, ShrinkBeyond.ID);
	private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, ShrinkBeyond.ID);

	/** As big as a real car to a tiny driver. */
	public static final RegistryObject<EntityType<ToyCar>> TYPE = TYPES.register("toy_car", () -> EntityType.Builder.of(ToyCar::new, MobCategory.MISC)
		.sized(2.0F, 1.4F).passengerAttachments(new Vec3(0.0, 0.75, 0.0), new Vec3(0.0, 0.75, -0.8)).clientTrackingRange(5).updateInterval(1).build(TYPES.key("toy_car")));
	public static final RegistryObject<Item> ITEM = ITEMS.register("toy_car", () -> new ToyCarItem(new Item.Properties().setId(ITEMS.key("toy_car")).stacksTo(1)));

	private ToyCars() {
	}

	public static void register(BusGroup group) {
		TYPES.register(group);
		ITEMS.register(group);
		EntityAttributeCreationEvent.BUS.addListener(event -> event.put(TYPE.get(), ToyCar.attributes().build()));
	}
}
