package shrinkbeyond.mixin.client;

import net.minecraft.client.entity.ClientAvatarState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Where the cape of a player trails behind to. */
@Mixin(ClientAvatarState.class)
public interface ClientAvatarStateAccessor {
	@Accessor("xCloak")
	void shrinkbeyond$setX(double x);

	@Accessor("xCloakO")
	void shrinkbeyond$setOldX(double x);

	@Accessor("yCloak")
	void shrinkbeyond$setY(double y);

	@Accessor("yCloakO")
	void shrinkbeyond$setOldY(double y);

	@Accessor("zCloak")
	void shrinkbeyond$setZ(double z);

	@Accessor("zCloakO")
	void shrinkbeyond$setOldZ(double z);
}
