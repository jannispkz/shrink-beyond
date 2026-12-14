package shrinkbeyond;

import net.minecraft.commands.arguments.BooleanArgument;
import com.mojang.serialization.Codec;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;
import net.minecraft.world.level.gamerules.GameRuleType;
import net.minecraft.world.level.gamerules.GameRuleTypeVisitor;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/** What can be turned off with the gamerule command. */
public final class Rules {
	private static final DeferredRegister<GameRule<?>> RULES = DeferredRegister.create(Registries.GAME_RULE, ShrinkBeyond.ID);

	/** Turn this off and giants stay big, but break and hurt nothing by walking around. */
	public static final RegistryObject<GameRule<Boolean>> GIANT_STOMPING = toggle("giant_stomping", GameRuleCategory.PLAYER);
	/** Turn this off and no spiders come out for anyone tiny. */
	public static final RegistryObject<GameRule<Boolean>> TINY_MONSTERS = toggle("tiny_monsters", GameRuleCategory.SPAWNING);

	private Rules() {
	}

	static void register(BusGroup group) {
		RULES.register(group);
	}

	private static RegistryObject<GameRule<Boolean>> toggle(String name, GameRuleCategory category) {
		return RULES.register(name, () -> new GameRule<>(
			category, GameRuleType.BOOL, BooleanArgument.INSTANCE, GameRuleTypeVisitor::visitBoolean, Codec.BOOL, on -> on ? 1 : 0, true, FeatureFlagSet.of()
		));
	}
}
