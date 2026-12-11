package shrinkbeyond.dev;

import static shrinkbeyond.dev.Testing.EMPTY;

import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.giant.GiantHearing;
import shrinkbeyond.giant.GiantLooks;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.size.TinyNameTag;
import shrinkbeyond.size.TinyVoices;

/** How giants look and sound. What only the player's own game does with this is not seen here. */
@GameTestHolder(ShrinkBeyond.ID)
public class GiantSenseTests {
	private static ServerPlayer giant(GameTestHelper helper, Vec3 at, double scale) {
		ServerPlayer player = Testing.survivor(helper, at, Items.AIR);
		GiantSize.setScale(player, scale);
		player.refreshDimensions();
		return player;
	}

	/** The sounds a player's game was sent since the last look. */
	private static List<ClientboundSoundPacket> heard(ServerPlayer listener, String sound) {
		EmbeddedChannel channel = (EmbeddedChannel) listener.connection.getConnection().channel();
		List<ClientboundSoundPacket> heard = new ArrayList<>();
		for (Object message : channel.outboundMessages()) {
			if (message instanceof ClientboundSoundPacket packet && packet.getSound().value().getLocation().getPath().equals(sound)) {
				heard.add(packet);
			}
		}
		channel.outboundMessages().clear();
		return heard;
	}

	private static boolean is(ClientboundSoundPacket packet, float volume, float pitch) {
		// The pitch travels in steps of a sixty-third.
		return Math.abs(packet.getVolume() - volume) < 0.01F && Math.abs(packet.getPitch() - pitch) < 0.02F;
	}

	@GameTest(template = EMPTY, batch = "giantvoices")
	public static void giantsSoundDeepAndLoudToTheSmaller(GameTestHelper helper) {
		ServerPlayer maker = giant(helper, new Vec3(2.5, 2, 2.5), GiantSize.HUGE);
		ServerPlayer normal = Testing.survivor(helper, new Vec3(1.5, 2, 2.5), Items.AIR);
		ServerPlayer tiny = Testing.tiny(helper, new Vec3(3.5, 2, 2.5), Items.AIR);
		ServerPlayer smaller = giant(helper, new Vec3(2.5, 2, 1.5), GiantSize.BIG);
		ServerPlayer same = giant(helper, new Vec3(2.5, 2, 3.5), GiantSize.HUGE);
		List<ServerPlayer> all = List.of(maker, normal, tiny, smaller, same);
		all.forEach(helper.getLevel()::addNewPlayer);
		try {
			all.forEach(player -> heard(player, ""));
			// What the game calls for steps and grunts.
			maker.playSound(SoundEvents.PLAYER_HURT, 1.0F, 1.0F);
			for (ServerPlayer listener : List.of(normal, tiny, smaller)) {
				List<ClientboundSoundPacket> got = heard(listener, "entity.player.hurt");
				helper.assertTrue(got.size() == 1 && is(got.get(0), TinyVoices.GIANT_VOLUME, TinyVoices.GIANT_PITCH), "deep and loud for someone smaller");
			}
			List<ClientboundSoundPacket> got = heard(same, "entity.player.hurt");
			helper.assertTrue(got.size() == 1 && is(got.get(0), 1.0F, 1.0F), "like anyone to a giant their size");
			helper.assertTrue(heard(maker, "entity.player.hurt").isEmpty(), "their own game plays their own");

			// The burp after a meal is for everyone, the one eating included.
			maker.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD));
			maker.eat(helper.getLevel(), maker.getMainHandItem());
			List<ClientboundSoundPacket> burp = heard(normal, "entity.player.burp");
			helper.assertTrue(burp.size() == 1 && burp.get(0).getPitch() < 0.7F, "a deep burp");
			List<ClientboundSoundPacket> own = heard(maker, "entity.player.burp");
			helper.assertTrue(own.size() == 1 && own.get(0).getPitch() > 0.85F, "and a normal one to themselves");

			// Further off than a normal grunt carries.
			Testing.move(helper, normal, new Vec3(2.5, 2, 32.5));
			maker.playSound(SoundEvents.PLAYER_HURT, 1.0F, 1.0F);
			helper.assertTrue(heard(normal, "entity.player.hurt").size() == 1, "heard from thirty blocks away");
		} finally {
			all.forEach(player -> helper.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED));
		}
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void giantNamesAndShadowsGoWithTheirSize(GameTestHelper helper) {
		ServerPlayer normal = Testing.survivor(helper, new Vec3(2.5, 2, 2.5), Items.AIR);
		ServerPlayer huge = giant(helper, new Vec3(2.5, 2, 2.5), GiantSize.HUGE);
		double far = 100.0 * 100.0;
		helper.assertTrue(GiantLooks.asIfCloser(far, normal) == far, "nothing changes for anyone else");
		helper.assertTrue(GiantLooks.asIfCloser(far, huge) < 7.0 * 7.0, "a hundred blocks is close for someone this big");
		helper.assertTrue(TinyNameTag.letters(16.0, 1.0) == 16.0, "letters as big as the giant");
		helper.assertTrue(TinyNameTag.letters(4.0, 64.0) == 8.0 && TinyNameTag.letters(1.0, 64.0) == 8.0, "and never too small for a bigger one to read");
		double head = 1.8 * 16.0;
		double gap = TinyNameTag.height(head, 16.0, 16.0) - head;
		helper.assertTrue(Math.abs(gap - TinyNameTag.ABOVE_HEAD * 16.0) < 1.0E-9, "all of it grown, not " + gap);
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void theBiggestListenByTheirFeet(GameTestHelper helper) {
		ServerPlayer huge = giant(helper, new Vec3(2.5, 2, 2.5), GiantSize.HUGE);
		Vec3 ears = GiantHearing.ears(huge.position());
		helper.assertTrue(ears.distanceTo(huge.position()) < 2.0, "ears near the ground");
		Vec3 low = huge.position().add(5.0, 0.0, 0.0);
		helper.assertTrue(GiantHearing.heardAt(low, ears, huge.getEyeY()).equals(low), "the ground is heard where it is");
		Vec3 chest = huge.position().add(3.0, 20.0, 0.0);
		helper.assertTrue(GiantHearing.heardAt(chest, ears, huge.getEyeY()).y == ears.y, "what happens up along them is heard too");
		Vec3 above = new Vec3(huge.getX(), huge.getEyeY() + 5.0, huge.getZ());
		helper.assertTrue(Math.abs(GiantHearing.heardAt(above, ears, huge.getEyeY()).y - ears.y - 5.0) < 1.0E-9, "over their head stays over it");
		helper.succeed();
	}
}
