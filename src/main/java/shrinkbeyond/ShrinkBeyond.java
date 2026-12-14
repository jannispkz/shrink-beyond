package shrinkbeyond;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.DeferredRegister;
import shrinkbeyond.car.ToyCars;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.client.ShrinkBeyondClient;
import shrinkbeyond.config.ServerConfig;
import shrinkbeyond.depth.Depths;
import shrinkbeyond.giant.Beds;
import shrinkbeyond.giant.Company;
import shrinkbeyond.giant.FarSight;
import shrinkbeyond.giant.GiantContent;
import shrinkbeyond.giant.GiantHand;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.giant.Orbit;
import shrinkbeyond.giant.SkyBodies;
import shrinkbeyond.giant.Stomping;
import shrinkbeyond.giant.StuckArrows;
import shrinkbeyond.giant.Weightless;
import shrinkbeyond.home.LittleHomes;
import shrinkbeyond.interact.Bodies;
import shrinkbeyond.interact.Hideouts;
import shrinkbeyond.interact.Holes;
import shrinkbeyond.interact.Machines;
import shrinkbeyond.interact.Openings;
import shrinkbeyond.interact.Rooms;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.little.Hangings;
import shrinkbeyond.little.Littles;
import shrinkbeyond.net.Network;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.DugBlock;
import shrinkbeyond.play.LittleContainer;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.LittleStations;
import shrinkbeyond.play.TinyFurnace;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.play.TinyTab;
import shrinkbeyond.size.Mushrooms;
import shrinkbeyond.size.TinySize;
import shrinkbeyond.wild.Rides;
import shrinkbeyond.wild.TinyMonsters;

@Mod(ShrinkBeyond.ID)
public class ShrinkBeyond {
	public static final String ID = "shrinkbeyond";

	private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);

	static {
		TABS.register("main", () -> CreativeModeTab.builder()
			.title(Component.translatable("itemGroup.shrinkbeyond"))
			.icon(() -> new ItemStack(ToyCars.ITEM.get()))
			.displayItems((parameters, output) -> BuiltInRegistries.ITEM.entrySet().stream()
				.filter(entry -> entry.getKey().identifier().getNamespace().equals(ID) && !(entry.getValue() instanceof TinyItem) && !(entry.getValue() instanceof DugBlock))
				.forEach(entry -> output.accept(entry.getValue())))
			.build());
		TABS.register("tiny", () -> CreativeModeTab.builder()
			.title(Component.translatable("itemGroup.shrinkbeyond.tiny"))
			.icon(() -> TinyItem.shrink(new ItemStack(Items.CRAFTING_TABLE)))
			.withTabsBefore(ShrinkBeyond.id("main"))
			.displayItems(TinyTab::fill)
			.build());
	}

	public ShrinkBeyond(FMLJavaModLoadingContext context) {
		TABS.register(context.getModBusGroup());
		Rules.register(context.getModBusGroup());
		Saving.register(context.getModBusGroup());
		Pixels.register(context.getModBusGroup());
		Circuits.register(context.getModBusGroup());
		Depths.register(context.getModBusGroup());
		ToyCars.register(context.getModBusGroup());
		Network.register();
		ServerConfig.register(context);
		TinyItem.register(context.getModBusGroup());
		DugBlock.register(context.getModBusGroup());
		TinyFurnace.register(context.getModBusGroup());
		LittleStations.register(context.getModBusGroup());
		LittleContainer.register(context.getModBusGroup());
		Littles.register(context.getModBusGroup());
		Hangings.register(context.getModBusGroup());
		TinySize.register();
		Mushrooms.register();
		PixelActions.register();
		TinyShapes.register();
		Rooms.register();
		Machines.register(context.getModBusGroup());
		Openings.register(context.getModBusGroup());
		Holes.register();
		Hideouts.register(context.getModBusGroup());
		Bodies.register(context.getModBusGroup());
		GiantContent.register(context.getModBusGroup());
		GiantSize.register();
		GiantHand.register();
		Stomping.register();
		Beds.register();
		Company.register();
		Orbit.register();
		FarSight.register();
		StuckArrows.register();
		SkyBodies.register();
		Weightless.register();
		TinyMonsters.register();
		Rides.register();
		LittleHomes.register();
		if (FMLEnvironment.dist == Dist.CLIENT) {
			ShrinkBeyondClient.register(context.getModBusGroup());
		}
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(ID, path);
	}
}
