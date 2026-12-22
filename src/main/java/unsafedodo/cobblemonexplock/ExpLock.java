package unsafedodo.cobblemonexplock;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.events.battles.BattleEndedEvent;
import com.cobblemon.mod.common.api.events.pokemon.ExperienceGainedEvent;
import com.cobblemon.mod.common.api.events.pokemon.interaction.ExperienceCandyUseEvent;
import com.cobblemon.mod.common.api.pokemon.experience.BattleExperienceSource;
import com.cobblemon.mod.common.pokemon.Pokemon;
import net.fabricmc.api.ModInitializer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class ExpLock implements ModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("cobblemon-explock");

    /** Pokémon whose exp was limited in a battle that is just ending, by battle id. */
    private static final Map<UUID, Set<Pokemon>> LIMITED_IN_BATTLE = new HashMap<>();

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                ExpLockCommands.register(dispatcher));

        // Every exp source (battles, candies, commands, other mods) goes through Pokemon.addExperience,
        // which fires this event. LOWEST so the cap applies after other mods adjust the amount.
        CobblemonEvents.EXPERIENCE_GAINED_EVENT_PRE.subscribe(Priority.LOWEST, ExpLock::onExperienceGained);

        // Refuse candies up front so they aren't consumed on a locked or capped Pokémon.
        CobblemonEvents.EXPERIENCE_CANDY_USE_PRE.subscribe(Priority.NORMAL, ExpLock::onCandyUse);

        // Exp is awarded separately for every defeated opponent, right before this event.
        // Collecting the Pokémon until then keeps it to one message per Pokémon.
        CobblemonEvents.BATTLE_ENDED.subscribe(Priority.NORMAL, ExpLock::onBattleEnded);

        LOGGER.info("cobblemon-explock loaded!");
    }

    private static void onExperienceGained(ExperienceGainedEvent.Pre event) {
        int requested = event.getExperience();
        int allowed = ExpLockData.allowedExperience(event.getPokemon(), requested);
        if (allowed == requested) {
            return;
        }
        if (allowed <= 0) {
            event.cancel();
        } else {
            event.setExperience(allowed);
        }
        if (event.getSource() instanceof BattleExperienceSource source) {
            LIMITED_IN_BATTLE.computeIfAbsent(source.getBattle().getBattleId(), id -> new LinkedHashSet<>())
                    .add(event.getPokemon());
        }
    }

    private static void onBattleEnded(BattleEndedEvent event) {
        Set<Pokemon> limited = LIMITED_IN_BATTLE.remove(event.getBattle().getBattleId());
        if (limited == null) {
            return;
        }
        for (Pokemon pokemon : limited) {
            ServerPlayer owner = pokemon.getOwnerPlayer();
            if (owner != null) {
                owner.sendSystemMessage(lockMessage(pokemon, " gained no exp because it is locked"));
            }
        }
    }

    private static void onCandyUse(ExperienceCandyUseEvent.Pre event) {
        Pokemon pokemon = event.getPokemon();
        if (ExpLockData.allowedExperience(pokemon, 1) > 0) {
            return;
        }
        event.cancel();

        event.getPlayer().displayClientMessage(lockMessage(pokemon, " has its exp locked"), true);
    }

    private static Component lockMessage(Pokemon pokemon, String lockedText) {
        String reason = ExpLockData.isLocked(pokemon)
                ? lockedText
                : " has reached its exp lock level (" + ExpLockData.getLevelCap(pokemon) + ")";
        return pokemon.getDisplayName(false).copy().append(reason).withStyle(ChatFormatting.RED);
    }
}
