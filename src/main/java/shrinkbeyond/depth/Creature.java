package shrinkbeyond.depth;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.mixin.SynchedEntityDataAccessor;

/** Everything needed to draw something that moves in a world the player is not in. */
public record Creature(
	UUID id, EntityType<?> type, String playerName, Vec3 position, float bodyYaw, float headYaw, float pitch, float scale,
	boolean inWater, @Nullable UUID vehicle, List<SynchedEntityData.DataValue<?>> data, List<ItemStack> equipment
) {
	private static final double RANGE = 48.0;
	private static final int MOST = 40;

	public static final StreamCodec<RegistryFriendlyByteBuf, Creature> STREAM_CODEC = StreamCodec.of(Creature::write, Creature::read);

	/** Whether something would look strange if it never moved. Paintings and armor stands are fine. */
	public static boolean moves(Entity entity) {
		return entity instanceof LivingEntity && !(entity instanceof ArmorStand) || entity instanceof ItemEntity || entity instanceof VehicleEntity;
	}

	/** The closest ones, which are the ones that can be seen from this spot. */
	public static List<Entity> around(Level level, Vec3 spot, @Nullable Entity except) {
		return level.getEntities(except, AABB.ofSize(spot, RANGE * 2.0, RANGE * 2.0, RANGE * 2.0), entity -> moves(entity) && !entity.isSpectator())
			.stream()
			.filter(entity -> entity.distanceToSqr(spot) < RANGE * RANGE)
			.sorted(Comparator.comparingDouble(entity -> entity.distanceToSqr(spot)))
			.limit(MOST)
			.toList();
	}

	public static Creature of(Entity entity) {
		LivingEntity living = entity instanceof LivingEntity found ? found : null;
		List<SynchedEntityData.DataValue<?>> data = new ArrayList<>();
		for (SynchedEntityData.DataItem<?> item : ((SynchedEntityDataAccessor) entity.getEntityData()).shrinkbeyond$items()) {
			data.add(item.value());
		}
		return new Creature(
			entity.getUUID(),
			entity.getType(),
			entity instanceof Player player ? player.getGameProfile().name() : "",
			entity.position(),
			living == null ? entity.getYRot() : living.yBodyRot,
			living == null ? entity.getYRot() : living.yHeadRot,
			entity.getXRot(),
			living == null ? 1.0F : living.getScale(),
			entity.isInWater(),
			entity.getVehicle() == null ? null : entity.getVehicle().getUUID(),
			data,
			living == null ? List.of() : Arrays.stream(EquipmentSlot.values()).map(slot -> living.getItemBySlot(slot).copy()).toList()
		);
	}

	private static void write(RegistryFriendlyByteBuf buffer, Creature creature) {
		buffer.writeUUID(creature.id);
		ByteBufCodecs.registry(Registries.ENTITY_TYPE).encode(buffer, creature.type);
		buffer.writeUtf(creature.playerName);
		Vec3.STREAM_CODEC.encode(buffer, creature.position);
		buffer.writeFloat(creature.bodyYaw);
		buffer.writeFloat(creature.headYaw);
		buffer.writeFloat(creature.pitch);
		buffer.writeFloat(creature.scale);
		buffer.writeBoolean(creature.inWater);
		buffer.writeNullable(creature.vehicle, UUIDUtil.STREAM_CODEC);
		buffer.writeVarInt(creature.data.size());
		creature.data.forEach(value -> value.write(buffer));
		ItemStack.OPTIONAL_LIST_STREAM_CODEC.encode(buffer, creature.equipment);
	}

	private static Creature read(RegistryFriendlyByteBuf buffer) {
		UUID id = buffer.readUUID();
		EntityType<?> type = ByteBufCodecs.registry(Registries.ENTITY_TYPE).decode(buffer);
		String playerName = buffer.readUtf();
		Vec3 position = Vec3.STREAM_CODEC.decode(buffer);
		float bodyYaw = buffer.readFloat();
		float headYaw = buffer.readFloat();
		float pitch = buffer.readFloat();
		float scale = buffer.readFloat();
		boolean inWater = buffer.readBoolean();
		UUID vehicle = buffer.readNullable(UUIDUtil.STREAM_CODEC);
		int values = buffer.readVarInt();
		List<SynchedEntityData.DataValue<?>> data = new ArrayList<>();
		for (int i = 0; i < values; i++) {
			data.add(SynchedEntityData.DataValue.read(buffer, buffer.readUnsignedByte()));
		}
		List<ItemStack> equipment = ItemStack.OPTIONAL_LIST_STREAM_CODEC.decode(buffer);
		return new Creature(id, type, playerName, position, bodyYaw, headYaw, pitch, scale, inWater, vehicle, data, equipment);
	}
}
