package shrinkbeyond.client;

import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import shrinkbeyond.ShrinkBeyond;

/** How our creatures, blocks, particles and menus look. The game keeps that apart from the things themselves, under the same names. */
final class ClientObjects {
	private static final DeferredRegister<EntityRendererProvider<?>> ENTITIES = in(ClientRegistries.ENTITY_RENDERER);
	private static final DeferredRegister<BlockEntityRendererProvider<?, ?>> BLOCKS = in(ClientRegistries.BLOCK_ENTITY_RENDERER);
	private static final DeferredRegister<ParticleProvider<?>> PARTICLES = in(ClientRegistries.PARTICLE_PROVIDER);
	private static final DeferredRegister<MenuScreens.ScreenConstructor<?, ?>> SCREENS = in(ClientRegistries.MENU_SCREEN);

	private ClientObjects() {
	}

	private static <T> DeferredRegister<T> in(ResourceKey<Registry<T>> registry) {
		return DeferredRegister.create(registry, ShrinkBeyond.ID);
	}

	static void register(BusGroup group) {
		ENTITIES.register(group);
		BLOCKS.register(group);
		PARTICLES.register(group);
		SCREENS.register(group);
	}

	static <T extends Entity> void entity(RegistryObject<? extends EntityType<? extends T>> type, EntityRendererProvider<T> renderer) {
		ENTITIES.register(type.getId().getPath(), () -> renderer);
	}

	static <T extends BlockEntity, S extends BlockEntityRenderState> void block(
		RegistryObject<? extends BlockEntityType<? extends T>> type, BlockEntityRendererProvider<T, S> renderer
	) {
		BLOCKS.register(type.getId().getPath(), () -> renderer);
	}

	static <T extends ParticleOptions> void particle(RegistryObject<? extends ParticleType<T>> type, ParticleProvider<T> provider) {
		PARTICLES.register(type.getId().getPath(), () -> provider);
	}

	static <M extends AbstractContainerMenu, U extends Screen & MenuAccess<M>> void screen(
		RegistryObject<? extends MenuType<? extends M>> menu, MenuScreens.ScreenConstructor<M, U> screen
	) {
		SCREENS.register(menu.getId().getPath(), () -> screen);
	}
}
