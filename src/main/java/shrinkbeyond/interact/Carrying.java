package shrinkbeyond.interact;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import shrinkbeyond.depth.Depth;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.size.TinySize;

/**
 * Big players can pick tiny ones up and carry them on their shoulder, and tiny ones can hop up there by themselves with
 * an empty hand. The two bigger sizes of giant do the same with players of normal size. The small one rides along like on a horse, so sneaking hops off. The carrier sneaks and uses an empty
 * hand on a block to put them down there, which also is how to shake off someone who was not asked.
 */
public final class Carrying {
	/**
	 * Where the left shoulder is: to the side, to the front, and how high compared to the carrier. As far out as the
	 * carrier's own hitbox allows, so the head does not hide the rider and a wall they brush past never reaches them.
	 */
	private static final double SIDE = 0.28;
	private static final double FRONT = 0.1;
	private static final double HEIGHT = 1.41 / 1.8;

	private Carrying() {
	}

	static void register() {
		ShoulderTravel.register();
		MinecraftForge.EVENT_BUS.addListener(Carrying::onUseEntity);
		MinecraftForge.EVENT_BUS.addListener(Carrying::onUseBlock);
		MinecraftForge.EVENT_BUS.addListener((TickEvent.PlayerTickEvent.Post event) -> {
			if (event.player instanceof ServerPlayer rider && rider.getVehicle() instanceof Player carrier
				&& (!canCarry(carrier, rider) || TinySize.isChanging(rider))) {
				rider.stopRiding();
			}
		});
		// A fall is passed on to passengers, and what is a small hop for the carrier would kill someone tiny.
		MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGH, (LivingFallEvent event) -> {
			if (event.getEntity() instanceof Player && event.getEntity().getVehicle() instanceof Player) {
				event.setCanceled(true);
			}
		});
		// The shoulder of the very biggest sticks out past the part of them that bumps into things.
		MinecraftForge.EVENT_BUS.addListener((LivingAttackEvent event) -> {
			if (event.getSource().is(DamageTypes.IN_WALL) && event.getEntity().getVehicle() instanceof Player carrier && GiantSize.isColossal(carrier)) {
				event.setCanceled(true);
			}
		});
		// Before the game saves someone leaving: it would remove whoever they were sitting on along with them.
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> letGo(event.getEntity()));
		MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, (LivingDeathEvent event) -> {
			if (event.getEntity() instanceof Player player) {
				letGo(player);
			}
		});
	}

	public static boolean canCarry(Player carrier, Player rider) {
		return carrier != rider
			&& carrier.isAlive() && !carrier.isSpectator() && !carrier.isSleeping() && !TinySize.isTiny(carrier)
			&& rider.isAlive() && !rider.isSpectator() && isSmallNextTo(rider, carrier) && !TinySize.isSpeck(rider)
			&& Depth.of(carrier.level()) == null;
	}

	/** Anyone tiny, and to a giant as tall as a house anyone of normal size. */
	private static boolean isSmallNextTo(Player rider, Player carrier) {
		return TinySize.isTiny(rider) || GiantSize.isHuge(carrier) && !GiantSize.isGiant(rider);
	}

	/** Whether this hand picks them up. Someone who is sneaking stays where they are. */
	private static boolean canPickUp(Player carrier, Player rider) {
		return canCarry(carrier, rider) && !carrier.isVehicle() && !rider.isPassenger() && !rider.isShiftKeyDown();
	}

	/** Whether this hand takes them up to the shoulder of a friend. A friend who is sneaking will not have it. */
	private static boolean canHopOn(Player rider, Player carrier) {
		return canCarry(carrier, rider) && !carrier.isVehicle() && !carrier.isShiftKeyDown()
			&& !rider.isPassenger() && !rider.isShiftKeyDown() && !Webs.isStuck(rider);
	}

	private static void mount(ServerPlayer rider, Player carrier) {
		if (!TinySize.isChanging(rider)) {
			rider.startRiding(carrier, true);
			carrier.level().playSound(null, carrier, SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.5F, 1.4F);
		}
	}

	private static void onUseEntity(PlayerInteractEvent.EntityInteract event) {
		Player player = event.getEntity();
		if (player.isSpectator() || !(event.getTarget() instanceof Player target)) {
			return;
		}
		if (!isSmallNextTo(target, player)) {
			if (event.getHand() == InteractionHand.MAIN_HAND && player.getMainHandItem().isEmpty() && canHopOn(player, target)) {
				if (player instanceof ServerPlayer rider) {
					mount(rider, target);
				}
				event.setCanceled(true);
				event.setCancellationResult(InteractionResult.SUCCESS);
			}
			return;
		}
		if (Webs.isStuck(target)) {
			// Freeing someone comes first. A second click picks them up.
			if (target instanceof ServerPlayer stuck) {
				Webs.free(stuck);
			}
		} else if (event.getHand() == InteractionHand.MAIN_HAND && player.getMainHandItem().isEmpty() && canPickUp(player, target)) {
			if (target instanceof ServerPlayer rider) {
				mount(rider, player);
			}
		} else {
			return;
		}
		event.setCanceled(true);
		event.setCancellationResult(InteractionResult.SUCCESS);
	}

	private static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
		Player player = event.getEntity();
		if (event.getHand() != InteractionHand.MAIN_HAND || !player.isSecondaryUseActive() || !player.getMainHandItem().isEmpty()
			|| !(player.getFirstPassenger() instanceof Player rider)) {
			return;
		}
		if (rider instanceof ServerPlayer serverRider) {
			putDown(serverRider, event.getHitVec());
		}
		event.setCanceled(true);
		event.setCancellationResult(InteractionResult.SUCCESS);
	}

	/** Sets a rider down on the spot that was clicked, or on the floor under it. */
	private static void putDown(ServerPlayer rider, BlockHitResult hit) {
		Vec3 spot = hit.getLocation();
		if (hit.getDirection() != Direction.UP) {
			spot = spot.add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(rider.getBbWidth()));
			if (hit.getDirection() == Direction.DOWN) {
				spot = spot.add(0.0, -rider.getBbHeight(), 0.0);
			}
			BlockHitResult floor = clip(rider, spot, spot.add(0.0, -2.0, 0.0));
			if (floor.getType() != HitResult.Type.MISS) {
				spot = floor.getLocation();
			}
		}
		if (fits(rider, spot)) {
			rider.stopRiding();
			move(rider, spot);
		}
	}

	/** Called instead of the normal way of getting off, which would drop a rider from the top of the carrier's head. */
	public static void climbDown(ServerPlayer rider, Player carrier) {
		// Their game has to know they got off before it hears where to, or it puts them back on the shoulder.
		rider.connection.send(new ClientboundSetPassengersPacket(carrier));
		move(rider, besideCarrier(rider, carrier));
	}

	/** The floor just in front of the carrier, or else right at their feet. */
	private static Vec3 besideCarrier(ServerPlayer rider, Player carrier) {
		Vec3 front = carrier.position().add(Vec3.directionFromRotation(0.0F, carrier.getYRot()).scale(0.5));
		for (Vec3 around : List.of(front, carrier.position())) {
			Vec3 above = around.add(0.0, 0.5, 0.0);
			BlockHitResult floor = clip(rider, above, around.add(0.0, -2.0, 0.0));
			if (floor.getType() != HitResult.Type.MISS && !floor.isInside() && fits(rider, floor.getLocation())
				&& clip(rider, carrier.position().add(0.0, 0.5, 0.0), above).getType() == HitResult.Type.MISS) {
				return floor.getLocation();
			}
		}
		return carrier.position();
	}

	private static BlockHitResult clip(Player player, Vec3 from, Vec3 to) {
		return player.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
	}

	private static boolean fits(Player player, Vec3 spot) {
		return player.level().noCollision(player, player.getDimensions(player.getPose()).makeBoundingBox(spot).deflate(1.0E-6));
	}

	private static void move(ServerPlayer rider, Vec3 spot) {
		rider.connection.teleport(spot.x, spot.y, spot.z, rider.getYRot(), rider.getXRot());
		rider.resetFallDistance();
	}

	/** Where a rider sits. It follows the body and not the head, so the carrier can turn their head to look. */
	public static Vec3 seat(Player carrier, Entity rider) {
		Vec3 forward = Vec3.directionFromRotation(0.0F, carrier.yBodyRot);
		Vec3 left = new Vec3(forward.z, 0.0, -forward.x);
		// A giant's shoulder is that much further out. The biggest only bump into the world with their middle, and are
		// far taller than that.
		double size = carrier.getScale();
		double height = carrier.getBbHeight() * GiantSize.scaleOf(carrier) / GiantSize.bodyScale(carrier);
		return carrier.position()
			.add(left.scale(SIDE * size))
			.add(forward.scale(FRONT * size))
			.add(0.0, height * HEIGHT, 0.0)
			.subtract(rider.getVehicleAttachmentPoint(carrier));
	}

	/** Takes a player off whoever carries them, and whoever they carry off them. */
	private static void letGo(Player player) {
		if (player.getVehicle() instanceof Player) {
			player.stopRiding();
		}
		for (Entity passenger : List.copyOf(player.getPassengers())) {
			if (passenger instanceof Player) {
				passenger.stopRiding();
			}
		}
	}
}
