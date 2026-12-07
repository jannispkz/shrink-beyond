package tinymod;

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
import tinymod.car.ToyCars;
import tinymod.client.TinyModClient;
import tinymod.depth.Depths;
import tinymod.net.Network;
import tinymod.pixel.Pixels;
import tinymod.play.PixelActions;
import tinymod.play.TinyItem;
import tinymod.size.Mushrooms;
import tinymod.size.TinySize;

@Mod(TinyMod.ID)
public class TinyMod {
	public static final String ID = "tinymod";

	private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);

	static {
		TABS.register("main", () -> CreativeModeTab.builder()
			.title(Component.translatable("itemGroup.tinymod"))
			.icon(() -> new ItemStack(ToyCars.ITEM.get()))
			.displayItems((parameters, output) -> BuiltInRegistries.ITEM.entrySet().stream()
				.filter(entry -> entry.getKey().location().getNamespace().equals(ID) && !(entry.getValue() instanceof TinyItem))
				.forEach(entry -> output.accept(entry.getValue())))
			.build());
	}

	public TinyMod(FMLJavaModLoadingContext context) {
		TABS.register(context.getModEventBus());
		Pixels.register(context.getModEventBus());
		Depths.register(context.getModEventBus());
		ToyCars.register(context.getModEventBus());
		Network.register();
		TinyItem.register(context.getModEventBus());
		TinySize.register();
		Mushrooms.register();
		PixelActions.register();
		if (FMLEnvironment.dist == Dist.CLIENT) {
			TinyModClient.register(context.getModEventBus());
		}
	}

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(ID, path);
	}
}
