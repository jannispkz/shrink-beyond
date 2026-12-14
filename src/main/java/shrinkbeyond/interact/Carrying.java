package shrinkbeyond.interact;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.car.ToyCar;
import shrinkbeyond.config.Settings;
import shrinkbeyond.depth.Depth;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.size.TinySize;

/**
 * Big players can pick tiny ones up and carry them on their shoulder, and tiny ones can hop up there by themselves with
 * an empty hand. The two bigger sizes of giant do the same with players of normal size. The small one rides along like on a horse, so sneaking hops off. The carrier sneaks and uses an empty
 * hand on a block to put them down there, which also is how to shake off someone who was not asked. A toy car is carried
 * the same way along with whoever sits in it.
 */
public final class Carrying {
	/**
	 * Where the left shoulder is: to the side, to the front, and how high compared to the carrier. As far out as the
	 * carrier's own hitbox allows, so the head does not hide the rider and a wall they brush past never reaches them.
	 */
	private static final double SIDE = 0.28;
	private static final double FRONT = 0.1;
	/** A car is wider than somebody sitting, and has to stay clear of the head. */
	private static final double CAR_SIDE = 0.34;
	private static final double HEIGHT = 1.41 / 1.8;
	/** Just past the arm, where whoever hops off comes down. */
	private static final double PAST_THE_ARM = 0.55;

	/** How many pixels of the player model the shoulder is above the ground. */
	private static final double SHOULDER_PIXELS = 24.0;
	/** Where riders look from on a giant, in pixels of the giant: that far above the shoulder, and further out than they sit. */
	private static final double VIEW_UP = 1.8;
	private static final double VIEW_OUT = 1.5;

	private static final int DRY = 0;
	private static final int WET = 1;
	private static final int HURTS = 2;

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
			if (event.getEntity() instanceof Player player && carrierOf(player) != null) {
				event.setCanceled(true);
			}
		});
		// A car on a shoulder, and the shoulder of the very biggest, stick out past the part of them that bumps into things.
		MinecraftForge.EVENT_BUS.addListener((LivingAttackEvent event) -> {
			if (event.getSource().is(DamageTypes.IN_WALL) && event.getEntity() instanceof Player rider && carrierOf(rider) instanceof Player carrier
				&& (GiantSize.isColossal(carrier) || rider.getVehicle() != carrier)) {
				event.setCanceled(true);
			}
		});
		// Before the game saves someone leaving: it would remove whoever they were sitting on along with them.
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> letGo(event.getEntity()));
		// A server that stops saves everybody before they leave, and who was saved up there would fall when they come back.
		MinecraftForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> event.getServer().getPlayerList().getPlayers().forEach(Carrying::letGo));
		MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, (LivingDeathEvent event) -> {
			if (event.getEntity() instanceof Player player) {
				letGo(player);
			}
		});
	}

	public static boolean canCarry(Player carrier, Player rider) {
		return carrier != rider && canCarryCar(carrier)
			&& rider.isAlive() && !rider.isSpectator() && isSmallNextTo(rider, carrier) && !TinySize.isSpeck(rider);
	}

	/** Whether this one is big enough for a toy car with someone in it, and up for it. */
	public static boolean canCarryCar(Player carrier) {
		return carrier.isAlive() && !carrier.isSpectator() && !carrier.isSleeping() && !TinySize.isTiny(carrier) && Depth.of(carrier.level()) == null;
	}

	/** Whose shoulder this player is on, be it that they sit on it or in a car that stands there. */
	@Nullable
	public static Player carrierOf(Player rider) {
		Entity vehicle = rider.getVehicle() instanceof ToyCar car ? car.getVehicle() : rider.getVehicle();
		return vehicle instanceof Player carrier ? carrier : null;
	}

	/** Takes a car with someone in it up on the shoulder. */
	public static boolean pickUpCar(Player carrier, ToyCar car, InteractionHand hand) {
		if (hand != InteractionHand.MAIN_HAND || !carrier.getMainHandItem().isEmpty() || !canCarryCar(carrier) || carrier.isVehicle()
			|| !Settings.of(carrier.level()).pickUpPlayers()
			|| car.isPassenger() || !car.isVehicle()) {
			return false;
		}
		if (!carrier.level().isClientSide) {
			car.startRiding(carrier, true);
			carrier.level().playSound(null, carrier, SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.5F, 1.2F);
		}
		return true;
	}

	/** Anyone tiny, and to a giant as tall as a house anyone of normal size. */
	private static boolean isSmallNextTo(Player rider, Player carrier) {
		return TinySize.isTiny(rider) || GiantSize.isHuge(carrier) && !GiantSize.isGiant(rider);
	}

	/** Whether this hand picks them up. Someone who is sneaking stays where they are. */
	private static boolean canPickUp(Player carrier, Player rider) {
		return Settings.of(carrier.level()).pickUpPlayers() && canCarry(carrier, rider) && !carrier.isVehicle() && !rider.isPassenger() && !rider.isShiftKeyDown();
	}

	/** Whether this hand takes them up to the shoulder of a friend. A friend who is sneaking will not have it. */
	private static boolean canHopOn(Player rider, Player carrier) {
		return canCarry(carrier, rider) && !carrier.isVehicle() && !carrier.isShiftKeyDown()
			&& !rider.isPassenger() && !rider.isShiftKeyDown() && !Webs.isStuck(rider);
	}

	private static void mount(ServerPlayer rider, Player carrier) {
		if (!TinySize.isChanging(rider)) {
			if (rider.isSleeping()) {
				// While they still lie in it, or their bed would stay taken.
				rider.stopSleepInBed(true, true);
			}
			rider.startRiding(carrier, true);
			carrier.level().playSound(null, carrier, SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.5F, 1.4F);
		}
	}

	private static void onUseEntity(PlayerInteractEvent.EntityInteract event) {
		Player player = event.getEntity();
		if (player.isSpectator() || !(event.getTarget() instanceof Player target)) {
			return;
		}
		// Whoever aims at a car with people in it usually hits one of them.
		if (target.getVehicle() instanceof ToyCar car && !TinySize.isTiny(player)) {
			if (pickUpCar(player, car, event.getHand())) {
				event.setCanceled(true);
				event.setCancellationResult(InteractionResult.SUCCESS);
			}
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
			|| !(player.getFirstPassenger() instanceof Player || player.getFirstPassenger() instanceof ToyCar)) {
			return;
		}
		if (!player.level().isClientSide) {
			putDown(player.getFirstPassenger(), player, event.getHitVec());
		}
		event.setCanceled(true);
		event.setCancellationResult(InteractionResult.SUCCESS);
	}

	/** Sets a rider down on the spot that was clicked, or on the floor under it. Without one they stay where they are. */
	private static void putDown(Entity rider, Player carrier, BlockHitResult hit) {
		Vec3 spot = hit.getLocation();
		if (hit.getDirection() != Direction.UP) {
			spot = spot.add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(rider.getBbWidth()));
			if (hit.getDirection() == Direction.DOWN) {
				spot = spot.add(0.0, -rider.getBbHeight(), 0.0);
			}
			// A giant reaches far up a wall, and a friend let go of up there would fall all the way.
			BlockHitResult floor = clip(rider, spot, spot.add(0.0, -2.0 - Math.max(0.0, spot.y - carrier.getY()), 0.0));
			if (floor.getType() == HitResult.Type.MISS) {
				return;
			}
			spot = floor.getLocation();
		}
		Player passenger = rider instanceof Player player ? player : rider.getFirstPassenger() instanceof Player player ? player : null;
		if (fits(rider, spot) && (passenger == null || danger(passenger, spot) < HURTS)) {
			rider.stopRiding();
			if (rider instanceof ToyCar car) {
				move(car, carrier, spot);
			} else if (rider instanceof ServerPlayer player) {
				move(player, spot);
			}
		}
	}

	/** The same for a car as {@link #climbDown} for a player: it ends up at the carrier's feet, with everyone in it. */
	public static void setDown(ToyCar car, Player carrier) {
		move(car, carrier, car.getFirstPassenger() instanceof Player passenger
			? besideCarrier(passenger, carrier).stream().filter(spot -> fits(car, spot)).findFirst().orElseGet(carrier::position) : carrier.position());
	}

	private static void move(ToyCar car, Player carrier, Vec3 spot) {
		car.moveTo(spot.x, spot.y, spot.z, car.getYRot(), car.getXRot());
		car.setDeltaMovement(Vec3.ZERO);
		car.resetFallDistance();
		for (Entity passenger : car.getPassengers()) {
			car.positionRider(passenger);
			if (passenger instanceof ServerPlayer player) {
				// The game of whoever drives moves the car, and has to hear where it stands now.
				player.connection.send(new ClientboundSetPassengersPacket(carrier));
				if (car.getControllingPassenger() == player) {
					player.connection.send(new ClientboundMoveVehiclePacket(car));
				}
			}
		}
	}

	/** Called instead of the normal way of getting off, which would drop a rider from the top of the carrier's head. */
	public static void climbDown(ServerPlayer rider, Entity vehicle, Player carrier) {
		// Their game has to know they got off before it hears where to, or it puts them back on the shoulder.
		rider.connection.send(new ClientboundSetPassengersPacket(vehicle));
		// Who hops off by themselves drops from up there like from anywhere else. Everyone else is set down gently.
		boolean hopping = rider.isShiftKeyDown() && canCarry(carrier, rider) && !TinySize.isChanging(rider);
		move(rider, (hopping ? offTheShoulder(rider, carrier) : Optional.<Vec3>empty()).orElseGet(() -> besideCarrier(rider, carrier).getFirst()));
	}

	/** Where a hop off the shoulder starts: out past the arm, or less far where a wall is in the way. */
	private static Optional<Vec3> offTheShoulder(Player rider, Player carrier) {
		Vec3 from = rider.position();
		Vec3 out = left(carrier).scale((PAST_THE_ARM - SIDE) * carrier.getScale());
		return Stream.of(1.0, 0.5, 0.0).map(far -> from.add(out.scale(far)))
			.filter(spot -> fits(rider, spot) && clip(rider, from, spot).getType() == HitResult.Type.MISS).findFirst();
	}

	/**
	 * Where a rider can get down, best first and never empty: the floor just in front of the carrier, right at their feet,
	 * or whatever it is that holds them up, as a giant can stand across a ravine or with a foot on the edge of a cliff.
	 * What is dry comes before water, and lava is only for when there is nothing else.
	 */
	public static List<Vec3> besideCarrier(Player rider, Player carrier) {
		if (carrier.getVehicle() instanceof Player below) {
			// Somebody even bigger holds both of them up, and the ground is at the feet of that one.
			return besideCarrier(rider, below);
		}
		Vec3 feet = carrier.position();
		List<Vec3> spots = new ArrayList<>();
		for (Vec3 around : List.of(feet.add(Vec3.directionFromRotation(0.0F, carrier.getYRot()).scale(0.5)), feet)) {
			BlockHitResult floor = clip(rider, around.add(0.0, 0.5, 0.0), around.add(0.0, -2.0, 0.0));
			if (floor.getType() != HitResult.Type.MISS && !floor.isInside() && canGetTo(rider, carrier, floor.getLocation())) {
				spots.add(floor.getLocation());
			}
		}
		if (spots.stream().noneMatch(spot -> danger(rider, spot) == DRY)) {
			underTheirFeet(rider, carrier).ifPresent(spots::add);
		}
		if (spots.isEmpty()) {
			spots.add(aboveOrBelow(rider, carrier));
		}
		spots.sort(Comparator.comparingInt(spot -> danger(rider, spot)));
		return spots;
	}

	/** In the middle of a leap a rider slides down as far as the carrier is tall. */
	private static Vec3 aboveOrBelow(Player rider, Player carrier) {
		Vec3 feet = carrier.position();
		if (fits(rider, feet)) {
			BlockHitResult floor = clip(rider, feet, feet.add(0.0, -carrier.getBbHeight(), 0.0));
			return floor.getType() != HitResult.Type.MISS && fits(rider, floor.getLocation()) ? floor.getLocation() : feet;
		}
		// The very biggest can stand right inside a thick wall. The top of it is out of it, and not behind it either.
		AABB column = rider.getDimensions(rider.getPose()).makeBoundingBox(feet).setMaxY(feet.y + GiantSize.height(carrier));
		List<Vec3> tops = new ArrayList<>();
		for (VoxelShape shape : rider.level().getBlockCollisions(rider, column)) {
			tops.add(new Vec3(feet.x, shape.max(Direction.Axis.Y), feet.z));
		}
		return tops.stream().filter(top -> top.y > feet.y && fits(rider, top)).min(Comparator.comparingDouble(Vec3::y)).orElse(feet);
	}

	/** The nearest spot on one of the blocks the carrier stands on. */
	private static Optional<Vec3> underTheirFeet(Player rider, Player carrier) {
		Vec3 feet = carrier.position();
		AABB body = carrier.getBoundingBox();
		List<Vec3> spots = new ArrayList<>();
		for (VoxelShape shape : rider.level().getBlockCollisions(rider, new AABB(body.minX, feet.y - 2.0, body.minZ, body.maxX, feet.y + 0.1, body.maxZ))) {
			for (AABB box : shape.toAabbs()) {
				if (box.maxY <= feet.y + 0.5) {
					spots.add(new Vec3(nearest(feet.x, box.minX, box.maxX, rider), box.maxY, nearest(feet.z, box.minZ, box.maxZ, rider)));
				}
			}
		}
		return spots.stream().filter(spot -> canGetTo(rider, carrier, spot))
			.min(Comparator.<Vec3>comparingInt(spot -> danger(rider, spot)).thenComparingDouble(feet::distanceToSqr));
	}

	/** Not on the very edge, where there is room for both feet. */
	private static double nearest(double to, double from, double until, Player rider) {
		double foot = Math.min(rider.getBbWidth(), until - from) / 2.0;
		return Mth.clamp(to, from + foot, until - foot);
	}

	/** Whether there is room to stand, and no wall on the way there. */
	private static boolean canGetTo(Player rider, Player carrier, Vec3 spot) {
		Vec3 from = carrier.position().add(0.0, 0.5, 0.0);
		Vec3 over = new Vec3(spot.x, from.y, spot.z);
		// Nor a lid, as of a shut chest, on the way down.
		return fits(rider, spot) && clip(rider, from, over).getType() == HitResult.Type.MISS
			&& clip(rider, over, spot.add(0.0, 1.0E-3, 0.0)).getType() == HitResult.Type.MISS;
	}

	/** How bad it is to be set down here: {@link #DRY}, {@link #WET}, or {@link #HURTS} as lava, fire and cactus do. */
	private static int danger(Player rider, Vec3 spot) {
		AABB body = rider.getDimensions(rider.getPose()).makeBoundingBox(spot);
		Level level = rider.level();
		BlockState under = level.getBlockState(BlockPos.containing(spot.x, spot.y - 1.0E-3, spot.z));
		int worst = EntityType.PLAYER.isBlockDangerous(under) || TinySize.isTiny(rider) && Solids.burns(under) ? HURTS : DRY;
		worst = Math.max(worst, danger(level, body.deflate(1.0E-6)));
		if (TinySize.isTiny(rider)) {
			// To them little lava is just as deep, and little magma just as hot.
			double size = PixelGrid.SIZE;
			PixelLevel pixels = new PixelLevel(level);
			if (EntityType.PLAYER.isBlockDangerous(pixels.getBlockState(BlockPos.containing(spot.x * size, spot.y * size - 0.1, spot.z * size)))) {
				return HURTS;
			}
			worst = Math.max(worst, danger(pixels, new AABB(body.getMinPosition().scale(size), body.getMaxPosition().scale(size)).deflate(1.0E-4)));
		}
		return worst;
	}

	private static int danger(BlockGetter level, AABB body) {
		int worst = DRY;
		for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(body.getMinPosition()), BlockPos.containing(body.getMaxPosition()))) {
			BlockState state = level.getBlockState(pos);
			if (EntityType.PLAYER.isBlockDangerous(state)) {
				return HURTS;
			}
			worst = state.getFluidState().isEmpty() ? worst : WET;
		}
		return worst;
	}

	private static BlockHitResult clip(Entity player, Vec3 from, Vec3 to) {
		return player.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
	}

	private static boolean fits(Entity player, Vec3 spot) {
		return player.level().noCollision(player, player.getDimensions(player.getPose()).makeBoundingBox(spot).deflate(1.0E-6));
	}

	private static void move(ServerPlayer rider, Vec3 spot) {
		rider.connection.teleport(spot.x, spot.y, spot.z, rider.getYRot(), rider.getXRot());
		rider.resetFallDistance();
	}

	/** Where a rider sits. It follows the body and not the head, so the carrier can turn their head to look. */
	public static Vec3 seat(Player carrier, Entity rider) {
		Vec3 forward = Vec3.directionFromRotation(0.0F, carrier.yBodyRot);
		// A giant's shoulder is that much further out. The biggest only bump into the world with their middle, and are
		// far taller than that.
		double size = carrier.getScale();
		return carrier.position()
			.add(left(carrier).scale((rider instanceof ToyCar ? CAR_SIDE : SIDE) * size))
			.add(forward.scale(FRONT * size))
			.add(0.0, GiantSize.height(carrier) * HEIGHT, 0.0)
			.subtract(rider.getVehicleAttachmentPoint(carrier));
	}

	/** How far the view of a rider has to move to look over the shoulder and the arm of a giant, instead of right into them. */
	public static Vec3 overTheShoulder(Player carrier, Player rider, float partialTick) {
		double pixel = HEIGHT * GiantSize.height(carrier) / SHOULDER_PIXELS;
		double eyes = rider.getEyeHeight() - rider.getVehicleAttachmentPoint(carrier).y;
		return left(Mth.rotLerp(partialTick, carrier.yBodyRotO, carrier.yBodyRot)).scale(VIEW_OUT * pixel)
			.add(0.0, Math.max(0.0, VIEW_UP * pixel - eyes), 0.0);
	}

	private static Vec3 left(Player carrier) {
		return left(carrier.yBodyRot);
	}

	private static Vec3 left(float bodyRotation) {
		Vec3 forward = Vec3.directionFromRotation(0.0F, bodyRotation);
		return new Vec3(forward.z, 0.0, -forward.x);
	}

	/** Takes a player off whoever carries them, and whoever they carry off them. */
	private static void letGo(Player player) {
		// Even with the sneak button down, this is not hopping off.
		player.setShiftKeyDown(false);
		if (player.getVehicle() instanceof Player) {
			player.stopRiding();
		} else if (carrierOf(player) != null) {
			player.getVehicle().stopRiding();
		}
		for (Entity passenger : List.copyOf(player.getPassengers())) {
			if (passenger instanceof Player || passenger instanceof ToyCar) {
				passenger.setShiftKeyDown(false);
				passenger.stopRiding();
			}
		}
	}
}
