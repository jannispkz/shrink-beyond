package shrinkbeyond.dev;

import static shrinkbeyond.dev.Testing.EMPTY;

import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityProcessor;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinyAnimals;
import shrinkbeyond.size.TinySize;
import shrinkbeyond.size.TinyVoices;

/** Silverfish, tiny chickens, hopping onto friends, tiny voices and turtle eggs. */
@GameTestNamespace(ShrinkBeyond.ID)
public class TinyLifeTests {
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 5; x++) {
			for (int z = 0; z < 5; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	private static void join(GameTestHelper helper, ServerPlayer... players) {
		for (ServerPlayer player : players) {
			helper.getLevel().addNewPlayer(player);
		}
	}

	private static void leave(GameTestHelper helper, ServerPlayer... players) {
		for (ServerPlayer player : players) {
			helper.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
		}
	}

	private static <T extends Entity> List<T> around(GameTestHelper helper, Class<T> type) {
		return helper.getLevel().getEntitiesOfClass(type, new AABB(helper.absolutePos(BLOCK)).inflate(4.0));
	}

	// Silverfish

	/** A tiny player right next to the west face of the block, with this in their hand. */
	private static ServerPlayer miner(GameTestHelper helper, ItemStack tool) {
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, -1, 8, 8), Items.AIR);
		player.setItemInHand(InteractionHand.MAIN_HAND, tool);
		return player;
	}

	private static void dig(GameTestHelper helper, ServerPlayer player, int y) {
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(0, y, 8), 1));
	}

	/** How many silverfish are about, which are removed again. */
	private static int silverfish(GameTestHelper helper) {
		List<Silverfish> found = around(helper, Silverfish.class);
		found.forEach(Entity::discard);
		return found.size();
	}

	private static ItemStack silkTouch(GameTestHelper helper) {
		ItemStack pick = new ItemStack(Items.IRON_PICKAXE);
		pick.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), 1);
		return TinyItem.shrink(pick);
	}

	@GameTest(structure = EMPTY)
	public static void silverfishComeOutOfDugStone(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.INFESTED_STONE);
		dig(helper, miner(helper, TinyItem.shrink(new ItemStack(Items.IRON_PICKAXE))), 8);
		helper.assertBlockPresent(Blocks.AIR, BLOCK);
		helper.assertValueEqual(silverfish(helper), 1, "silverfish after digging one pixel");

		helper.setBlock(BLOCK, Blocks.INFESTED_STONE);
		ServerPlayer creative = miner(helper, ItemStack.EMPTY);
		creative.setGameMode(GameType.CREATIVE);
		dig(helper, creative, 8);
		helper.assertTrue(helper.getBlockState(BLOCK).getBlock() instanceof PixelBlock, "creative digs as before");
		helper.assertValueEqual(silverfish(helper), 0, "silverfish in creative");

		helper.setBlock(BLOCK, Blocks.INFESTED_STONE);
		dig(helper, miner(helper, silkTouch(helper)), 8);
		helper.assertTrue(helper.getBlockState(BLOCK).getBlock() instanceof PixelBlock, "silk touch takes just the pixel");
		helper.assertValueEqual(silverfish(helper), 0, "silverfish with silk touch");

		// The one with a hole in it is still infested.
		dig(helper, miner(helper, ItemStack.EMPTY), 9);
		helper.assertBlockPresent(Blocks.AIR, BLOCK);
		helper.assertValueEqual(silverfish(helper), 1, "silverfish out of a block with a hole");
		helper.succeed();
	}

	// Tiny eggs

	private static List<Chicken> chicks(GameTestHelper helper) {
		return around(helper, Chicken.class);
	}

	/** The test area may not be awake in its first ticks, and what is thrown or spat out then just hangs there. */
	private static void assertAwake(GameTestHelper helper) {
		for (int x = 0; x < 5; x += 4) {
			for (int z = 0; z < 5; z += 4) {
				helper.assertTrue(helper.getLevel().isPositionEntityTicking(helper.absolutePos(new BlockPos(x, 2, z))), "not awake yet");
			}
		}
	}

	/** Walls all around, so that nothing gets lost. */
	private static void pen(GameTestHelper helper) {
		floor(helper);
		for (int i = 0; i < 5; i++) {
			for (int y = 2; y < 4; y++) {
				helper.setBlock(new BlockPos(i, y, 0), Blocks.STONE);
				helper.setBlock(new BlockPos(i, y, 4), Blocks.STONE);
				helper.setBlock(new BlockPos(0, y, i), Blocks.STONE);
				helper.setBlock(new BlockPos(4, y, i), Blocks.STONE);
			}
		}
	}

	private static void checkTiny(GameTestHelper helper, Chicken chick, double height) {
		helper.assertTrue(TinyAnimals.is(chick), "it should be tiny");
		helper.assertTrue(Math.abs(chick.getBbHeight() - height / 16) < 1.0E-4, "a tiny chicken should be " + height / 16 + " high, not " + chick.getBbHeight());
	}

	// On its own, or a giant landing in the test next door takes the chicks with it.
	@GameTest(structure = EMPTY, environment = "quiet", maxTicks = 300)
	public static void tinyEggsThrownByHandHatchTinyChicks(GameTestHelper helper) {
		pen(helper);
		ServerLevel level = helper.getLevel();
		ServerPlayer player = Testing.tiny(helper, new Vec3(2.5, 2, 2.5), Items.AIR);
		player.setXRot(90.0F);
		helper.startSequence()
			.thenWaitUntil(() -> assertAwake(helper))
			.thenExecute(() -> {
				for (int i = 0; i < 640; i++) {
					// Each from a spot of its own, or the chicks would crush each other as too many in one place do.
					Testing.move(helper, player, new Vec3(1.15 + i % 26 * 0.1, 2, 1.15 + i / 26 * 0.1));
					Testing.hold(player, Items.EGG, 1);
					player.gameMode.useItem(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND);
				}
			})
			.thenExecuteAfter(40, () -> {
				List<Chicken> chicks = chicks(helper);
				// One egg in eight has a chick, and one of those in 32 has four: about 88 out of 640.
				helper.assertTrue(chicks.size() > 45 && chicks.size() < 140, "the game's own odds, not " + chicks.size() + " chicks");
				chicks.stream().skip(1).forEach(Entity::discard);
				Chicken chick = chicks.getFirst();
				helper.assertTrue(chick.isBaby(), "a chick");
				checkTiny(helper, chick, 0.4);
				helper.assertFalse(chick.isInWall(), "with room to be there");

				CompoundTag saved = Testing.saved(chick);
				chick.discard();
				Entity loaded = EntityType.loadEntityRecursive(EntityTypes.CHICKEN, saved, level, EntitySpawnReason.LOAD, EntityProcessor.NOP);
				level.addFreshEntity(loaded);
			})
			.thenExecuteAfter(2, () -> {
				Chicken chick = chicks(helper).getFirst();
				helper.assertTrue(chick.isBaby(), "still a chick after loading");
				checkTiny(helper, chick, 0.4);
				chick.setAge(0);
				chick.eggTime = 2;
			})
			.thenExecuteAfter(5, () -> {
				Chicken grown = chicks(helper).getFirst();
				checkTiny(helper, grown, 0.7);
				List<ItemEntity> eggs = around(helper, ItemEntity.class);
				helper.assertTrue(eggs.stream().anyMatch(item -> TinyItem.grow(item.getItem()).is(Items.EGG)), "it lays an egg");
				helper.assertTrue(eggs.stream().allMatch(item -> TinyItem.isTiny(item.getItem())), "a tiny one");
				eggs.forEach(Entity::discard);
				grown.kill(helper.getLevel());
				List<ItemEntity> left = around(helper, ItemEntity.class);
				helper.assertTrue(left.stream().anyMatch(item -> TinyItem.grow(item.getItem()).is(Items.CHICKEN)), "meat");
				helper.assertTrue(left.stream().allMatch(item -> TinyItem.isTiny(item.getItem())), "all of it tiny");
				left.forEach(Entity::discard);
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = 300)
	public static void aDispenserHatchesTinyChicksFromTinyEggs(GameTestHelper helper) {
		pen(helper);
		ServerLevel level = helper.getLevel();
		BlockPos at = new BlockPos(1, 2, 2);
		BlockState dispenser = Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.EAST);
		helper.setBlock(at, dispenser);
		DispenserBlockEntity inside = helper.getBlockEntity(at, DispenserBlockEntity.class);
		helper.startSequence()
			.thenWaitUntil(() -> assertAwake(helper))
			.thenExecute(() -> {
				// Not too many, as the chicks all land in the same place and would crush each other.
				for (int i = 0; i < 200; i++) {
					inside.setItem(0, TinyItem.shrink(new ItemStack(Items.EGG)));
					helper.getBlockState(at).tick(level, helper.absolutePos(at), level.getRandom());
				}
			})
			.thenExecuteAfter(10, () -> {
				List<Chicken> chicks = chicks(helper);
				// About 27 out of 200.
				helper.assertTrue(chicks.size() > 8 && chicks.size() < 60, "the game's own odds, not " + chicks.size() + " chicks");
				chicks.forEach(chick -> checkTiny(helper, chick, 0.4));
				chicks.forEach(Entity::discard);
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY)
	public static void onlyTwoTinyChickensHaveATinyChick(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		Chicken first = helper.spawn(EntityTypes.CHICKEN, BLOCK);
		Chicken second = helper.spawn(EntityTypes.CHICKEN, BLOCK);
		TinyAnimals.shrink(first);
		first.spawnChildFromBreeding(level, second);
		helper.assertTrue(chicks(helper).stream().noneMatch(chick -> chick.isBaby() && TinyAnimals.is(chick)), "one parent is big");
		chicks(helper).stream().filter(Chicken::isBaby).forEach(Entity::discard);
		TinyAnimals.shrink(second);
		first.spawnChildFromBreeding(level, second);
		List<Chicken> young = chicks(helper).stream().filter(Chicken::isBaby).toList();
		helper.assertValueEqual(young.size(), 1, "young ones");
		checkTiny(helper, young.getFirst(), 0.4);

		ServerPlayer holder = Testing.survivor(helper, new Vec3(2.5, 2, 2.5), Items.AIR);
		first.setLeashedTo(holder, false);
		first.dropLeash();
		List<ItemEntity> lead = around(helper, ItemEntity.class);
		helper.assertTrue(lead.stream().anyMatch(item -> item.getItem().is(Items.LEAD)), "a lead comes back the size it was");
		lead.forEach(Entity::discard);
		chicks(helper).forEach(Entity::discard);
		helper.succeed();
	}

	// Hopping onto a friend

	@GameTest(structure = EMPTY)
	public static void theTinyHopOntoAFriend(GameTestHelper helper) {
		floor(helper);
		ServerPlayer friend = Testing.survivor(helper, new Vec3(2.5, 2, 2.5), Items.AIR);
		ServerPlayer small = Testing.tiny(helper, new Vec3(2.5, 2, 2.85), Items.AIR);
		ServerPlayer other = Testing.tiny(helper, new Vec3(2.5, 2, 2.15), Items.AIR);

		friend.setShiftKeyDown(true);
		small.interactOn(friend, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertFalse(small.isPassenger(), "a friend who sneaks will not have it");
		friend.setShiftKeyDown(false);
		Testing.hold(small, Items.STICK, 1);
		small.interactOn(friend, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertFalse(small.isPassenger(), "it takes an empty hand");
		small.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		small.interactOn(friend, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(small.getVehicle() == friend, "up on the shoulder");
		other.interactOn(friend, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertFalse(other.isPassenger(), "there is room for one");
		friend.interactOn(other, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertFalse(other.isPassenger(), "picked up or not");

		// The friend shakes them off.
		friend.setShiftKeyDown(true);
		Testing.rightClick(friend, Testing.hit(helper, new BlockPos(1, 1, 1), Direction.UP, 8, 16, 8));
		helper.assertFalse(small.isPassenger(), "off again");
		friend.setShiftKeyDown(false);

		// Someone big does not climb onto anyone.
		ServerPlayer big = Testing.survivor(helper, new Vec3(1.5, 2, 2.5), Items.AIR);
		big.interactOn(friend, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertFalse(big.isPassenger(), "only the tiny");
		helper.succeed();
	}

	// Voices

	/** The sounds of one kind that reached this player since the last time, as volume and pitch. */
	private static List<ClientboundSoundPacket> heard(ServerPlayer player, String sound) {
		EmbeddedChannel channel = (EmbeddedChannel) player.connection.getConnection().channel();
		return channel.outboundMessages().stream()
			.filter(ClientboundSoundPacket.class::isInstance)
			.map(ClientboundSoundPacket.class::cast)
			.filter(packet -> packet.getSound().value().location().getPath().contains(sound))
			.toList();
	}

	private static void forget(ServerPlayer... players) {
		for (ServerPlayer player : players) {
			((EmbeddedChannel) player.connection.getConnection().channel()).outboundMessages().clear();
		}
	}

	private static void checkVoice(GameTestHelper helper, ServerPlayer big, ServerPlayer small, String sound) {
		List<ClientboundSoundPacket> toBig = heard(big, sound);
		List<ClientboundSoundPacket> toSmall = heard(small, sound);
		helper.assertTrue(!toBig.isEmpty() && toBig.size() == toSmall.size(), "both should hear " + sound + ", not " + toBig.size() + " and " + toSmall.size());
		ClientboundSoundPacket high = toBig.getFirst();
		ClientboundSoundPacket plain = toSmall.getFirst();
		helper.assertTrue(high.getVolume() < plain.getVolume() * 0.5F, sound + " should be quiet to someone big");
		helper.assertTrue(high.getPitch() > plain.getPitch() * 1.2F, sound + " should be high to someone big, " + high.getPitch() + " against " + plain.getPitch());
	}

	@GameTest(structure = EMPTY)
	public static void theTinySoundSmallToTheBig(GameTestHelper helper) {
		floor(helper);
		ServerPlayer maker = Testing.tiny(helper, new Vec3(2.5, 2, 2.5), Items.AIR);
		ServerPlayer big = Testing.survivor(helper, new Vec3(1.5, 2, 1.5), Items.AIR);
		ServerPlayer small = Testing.tiny(helper, new Vec3(2.7, 2, 2.7), Items.AIR);
		ServerPlayer far = Testing.tiny(helper, new Vec3(3.5, 2, 3.5), Items.AIR);
		join(helper, maker, big, small, far);
		// Newcomers cannot be hurt for the first three seconds.
		for (int tick = 0; tick < 80; tick++) {
			maker.tick();
		}

		forget(big, small, far);
		maker.hurt(helper.getLevel().damageSources().generic(), 1.0F);
		checkVoice(helper, big, small, "hurt");
		helper.assertTrue(heard(far, "hurt").isEmpty(), "over twenty steps away for them, nobody hears that");

		forget(big, small);
		ItemStack bread = new ItemStack(Items.BREAD);
		bread.finishUsingItem(helper.getLevel(), maker);
		checkVoice(helper, big, small, "burp");
		checkVoice(helper, big, small, "generic.eat");

		forget(big, small);
		maker.setOnGround(true);
		for (int step = 0; step < 20; step++) {
			maker.move(MoverType.PLAYER, new Vec3(step % 2 == 0 ? 0.05 : -0.05, -0.001, 0.0));
		}
		checkVoice(helper, big, small, "step");

		// Someone big sounds as ever.
		forget(big, small, maker);
		big.playSound(SoundEvents.PLAYER_HURT, 1.0F, 1.0F);
		helper.assertTrue(heard(small, "hurt").stream().allMatch(packet -> packet.getVolume() == 1.0F && packet.getPitch() == 1.0F), "unchanged");
		leave(helper, maker, big, small, far);
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void littleThingsSoundNormalToTheTiny(GameTestHelper helper) {
		floor(helper);
		ServerPlayer big = Testing.survivor(helper, new Vec3(1.5, 2, 1.5), Items.AIR);
		ServerPlayer small = Testing.tiny(helper, new Vec3(2.6, 2, 2.6), Items.AIR);
		join(helper, big, small);
		forget(big, small);
		Vec3 chest = helper.absoluteVec(new Vec3(2.53, 2.03, 2.41));
		TinyVoices.little(helper.getLevel(), null, chest, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 0.5F, 0.95F);
		checkVoice(helper, big, small, "chest.open");
		ClientboundSoundPacket plain = heard(small, "chest.open").getFirst();
		helper.assertTrue(plain.getPitch() == 0.95F && plain.getVolume() > 0.3F && plain.getVolume() <= 0.5F, "as ever, not " + plain.getVolume() + " and " + plain.getPitch());

		// It has to survive being sent, too.
		RegistryFriendlyByteBuf sent = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
		ClientboundSoundPacket.STREAM_CODEC.encode(sent, plain);
		ClientboundSoundPacket got = ClientboundSoundPacket.STREAM_CODEC.decode(sent);
		double off = new Vec3(got.getX(), got.getY(), got.getZ()).distanceTo(chest);
		helper.assertTrue(off < 1.0 / 256.0, "from where the chest is, not " + off * 16.0 + " steps away");
		leave(helper, big, small);
		helper.succeed();
	}

	// Turtle eggs

	/** Whether this one breaks the egg by jumping on it, trying often enough that anyone heavy would. */
	private static boolean cracks(GameTestHelper helper, Entity walker) {
		helper.setBlock(BLOCK, Blocks.TURTLE_EGG);
		BlockPos at = helper.absolutePos(BLOCK);
		for (int i = 0; i < 300 && helper.getBlockState(BLOCK).is(Blocks.TURTLE_EGG); i++) {
			BlockState egg = helper.getBlockState(BLOCK);
			egg.getBlock().fallOn(helper.getLevel(), egg, at, walker, 1.0F);
			egg = helper.getBlockState(BLOCK);
			if (egg.is(Blocks.TURTLE_EGG)) {
				egg.getBlock().stepOn(helper.getLevel(), at, egg, walker);
			}
		}
		return !helper.getBlockState(BLOCK).is(Blocks.TURTLE_EGG);
	}

	@GameTest(structure = EMPTY)
	public static void turtleEggsHoldTheTiny(GameTestHelper helper) {
		floor(helper);
		ServerPlayer small = Testing.tiny(helper, Testing.pixel(BLOCK, 8, 8, 8), Items.AIR);
		ServerPlayer big = Testing.survivor(helper, Testing.pixel(BLOCK, 8, 8, 8), Items.AIR);
		helper.assertFalse(cracks(helper, small), "someone tiny is too light");
		helper.assertTrue(cracks(helper, big), "anyone else is not");
		around(helper, ItemEntity.class).forEach(Entity::discard);
		helper.assertTrue(TinySize.isTiny(small), "still tiny");
		helper.succeed();
	}
}
