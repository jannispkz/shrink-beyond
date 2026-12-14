package shrinkbeyond.dev;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/**
 * What the game tests share. The players are not added to the world and nothing ticks them: call doTick() to let
 * them move. The empty test area is 5 wide, 6 high and 5 deep.
 */
final class Testing {
	static final String EMPTY = "shrinkbeyond:empty";

	private Testing() {
	}

	/** A survival player standing at a spot given in blocks from the corner of the test area. */
	static ServerPlayer survivor(GameTestHelper helper, Vec3 at, Item tool) {
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "tester"), false);
		ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		player.connection = new ServerGamePacketListenerImpl(helper.getLevel().getServer(), connection, player, cookie);
		ready(player);
		player.setGameMode(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(tool));
		player.setOnGround(true);
		player.setPos(helper.absoluteVec(at));
		return player;
	}

	/** Done loading, as nothing can happen to them before that, and looking south. The game has everybody look some way or other to begin with. */
	static ServerPlayer ready(ServerPlayer player) {
		player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		player.absSnapRotationTo(0.0F, 0.0F);
		player.setYHeadRot(0.0F);
		player.setYBodyRot(0.0F);
		return player;
	}

	static ServerPlayer tiny(GameTestHelper helper, Vec3 at, Item tool) {
		ServerPlayer player = survivor(helper, at, tool);
		TinySize.setScale(player, TinySize.TINY_SCALE);
		player.refreshDimensions();
		return player;
	}

	/** A spot given in pixels from the corner of a block of the test area. */
	static Vec3 pixel(BlockPos block, double x, double y, double z) {
		return Vec3.atLowerCornerOf(block).add(x / 16, y / 16, z / 16);
	}

	/** A click on a face, at a spot in pixels from the corner of a block. */
	static BlockHitResult hit(GameTestHelper helper, BlockPos block, Direction face, double x, double y, double z) {
		return new BlockHitResult(helper.absoluteVec(pixel(block, x, y, z)), face, helper.absolutePos(block), false);
	}

	/** Moves a player without letting the game check for walls. */
	static void move(GameTestHelper helper, ServerPlayer player, Vec3 at) {
		player.setPos(helper.absoluteVec(at));
	}

	/** Uses what is in the main hand on a block, with everything the game checks first. */
	static void rightClick(ServerPlayer player, BlockHitResult hit) {
		player.gameMode.useItemOn(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
	}

	/** Whether the player has got this advancement of the game. */
	static boolean hasAdvancement(ServerPlayer player, String name) {
		return player.getAdvancements().getOrStartProgress(player.level().getServer().getAdvancements().get(Identifier.withDefaultNamespace(name))).isDone();
	}

	static void hold(ServerPlayer player, Item item, int count) {
		player.setItemInHand(InteractionHand.MAIN_HAND, TinyItem.shrink(new ItemStack(item, count)));
	}

	/** Lets a player pick up what lies around, as if they walked over every bit of it. */
	static void pickUp(ServerPlayer player) {
		for (ItemEntity item : player.level().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(2.0))) {
			if (TinyItem.isTiny(item.getItem())) {
				item.setNoPickUpDelay();
				item.setPos(player.position());
				item.playerTouch(player);
			}
		}
	}

	static int tinyCount(ServerPlayer player, Item item) {
		pickUp(player);
		ItemStack wanted = TinyItem.shrink(new ItemStack(item));
		return player.getInventory().getNonEquipmentItems().stream().filter(stack -> ItemStack.isSameItemSameComponents(stack, wanted)).mapToInt(ItemStack::getCount).sum();
	}

	/** What the game would write down about something alive, without what it is. */
	static CompoundTag saved(Entity entity) {
		TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, entity.registryAccess());
		entity.saveWithoutId(output);
		return output.buildResult();
	}

	static ValueInput read(GameTestHelper helper, CompoundTag saved) {
		return TagValueInput.create(ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), saved);
	}

	/** Where they come back to, or nothing. */
	@Nullable
	static BlockPos home(ServerPlayer player) {
		return player.getRespawnConfig() == null ? null : player.getRespawnConfig().respawnData().pos();
	}

	static void setTime(ServerLevel level, long time) {
		level.getServer().clockManager().setTotalTicks(level.registryAccess().getOrThrow(WorldClocks.OVERWORLD), time);
	}

	/** Turns fighting between players on or off while something is tried. */
	static void pvp(ServerLevel level, boolean allowed) {
		level.getGameRules().set(GameRules.PVP, allowed, level.getServer());
	}

	static String line(SignText text, int line) {
		return text.getMessages(false).get(line).getString();
	}

	static ResourceKey<Recipe<?>> recipe(String name) {
		return ResourceKey.create(Registries.RECIPE, Identifier.withDefaultNamespace(name));
	}
}
