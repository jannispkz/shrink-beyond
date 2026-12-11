package shrinkbeyond.interact;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.loading.FMLEnvironment;
import shrinkbeyond.client.BodiesClient;

/** What happens to a tiny body: being carried, getting stuck, bouncing and being flung. */
public final class Bodies {
	private Bodies() {
	}

	public static void register(IEventBus bus) {
		Carrying.register();
		Webs.register();
		Touching.register();
		PixelContact.register();
		Solids.register();
		Predators.register();
		Stepping.register();
		TinyFood.register();
		TinyFrost.register();
		if (FMLEnvironment.dist == Dist.CLIENT) {
			BodiesClient.register();
		}
	}
}
