package shrinkbeyond;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.DeferredRegister;
import shrinkbeyond.car.ToyCars;
import shrinkbeyond.client.ShrinkBeyondClient;
import shrinkbeyond.depth.Depths;
import shrinkbeyond.giant.Beds;
import shrinkbeyond.giant.FarSight;
import shrinkbeyond.giant.GiantContent;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.giant.Orbit;
import shrinkbeyond.giant.SkyBodies;
import shrinkbeyond.giant.Stomping;
import shrinkbeyond.giant.StuckArrows;
import shrinkbeyond.giant.Weightless;
import shrinkbeyond.net.Network;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.Mushrooms;
import shrinkbeyond.size.TinySize;

@Mod(ShrinkBeyond.ID)
public class ShrinkBeyond {
	public static final String ID = "shrinkbeyond";

	private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);

	static {
		TABS.register("main", () -> CreativeModeTab.builder()
			.title(Component.translatable("itemGroup.shrinkbeyond"))
			.icon(() -> new ItemStack(ToyCars.ITEM.get()))
			.displayItems((parameters, output) -> BuiltInRegistries.ITEM.entrySet().stream()
				.filter(entry -> entry.getKey().location().getNamespace().equals(ID) && !(entry.getValue() instanceof TinyItem))
				.forEach(entry -> output.accept(entry.getValue())))
			.build());
	}

	public ShrinkBeyond(FMLJavaModLoadingContext context) {
		TABS.register(context.getModEventBus());
		Pixels.register(context.getModEventBus());
		Depths.register(context.getModEventBus());
		ToyCars.register(context.getModEventBus());
		Network.register();
		TinyItem.register(context.getModEventBus());
		TinySize.register();
		Mushrooms.register();
		PixelActions.register();
		GiantContent.register(context.getModEventBus());
		GiantSize.register();
		Stomping.register();
		Beds.register();
		Orbit.register();
		FarSight.register();
		StuckArrows.register();
		SkyBodies.register();
		Weightless.register();
		if (FMLEnvironment.dist == Dist.CLIENT) {
			ShrinkBeyondClient.register(context.getModEventBus());
		}
	}

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(ID, path);
	}
}
