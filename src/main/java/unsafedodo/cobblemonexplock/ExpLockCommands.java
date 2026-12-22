package unsafedodo.cobblemonexplock;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import me.lucko.fabric.api.permissions.v0.Permissions;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.List;

public final class ExpLockCommands {
    private static final String SLOT = "slotNumber";
    private static final String LEVEL = "level";

    private static final DynamicCommandExceptionType EMPTY_SLOT =
            new DynamicCommandExceptionType(slot -> Component.literal("No Pokemon in slot " + slot));

    private static final SimpleCommandExceptionType NOTHING_TO_LOCK =
            new SimpleCommandExceptionType(Component.literal("No Pokemon without a level cap in your party"));

    private ExpLockCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        int maxLevel = Cobblemon.INSTANCE.getConfig().getMaxPokemonLevel();

        // /explock all, /explock <slot> [level]
        dispatcher.register(Commands.literal("explock")
                .requires(Permissions.require("explock.toggle", 0))
                .then(Commands.literal("all").executes(ExpLockCommands::toggleAll))
                .then(Commands.argument(SLOT, IntegerArgumentType.integer(1, 6))
                        .executes(ExpLockCommands::toggle)
                        .then(Commands.argument(LEVEL, IntegerArgumentType.integer(1, maxLevel))
                                .executes(ExpLockCommands::setLevel))));

        // /explockstatus <slot>
        dispatcher.register(Commands.literal("explockstatus")
                .requires(Permissions.require("explock.status", 0))
                .then(Commands.argument(SLOT, IntegerArgumentType.integer(1, 6))
                        .executes(ExpLockCommands::status)));
    }

    private static int toggle(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Pokemon pokemon = getPokemon(ctx);
        boolean locked = ExpLockData.toggleLock(pokemon);
        reply(ctx, prefix(pokemon, " is now ").append(lockState(locked)));
        return Command.SINGLE_SUCCESS;
    }

    /** Skips Pokémon with a level cap, so toggling the party on and off never loses the caps. */
    private static int toggleAll(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        List<Pokemon> targets = new ArrayList<>();
        int capped = 0;
        for (Pokemon pokemon : Cobblemon.INSTANCE.getStorage().getParty(ctx.getSource().getPlayerOrException())) {
            if (ExpLockData.getLevelCap(pokemon) == ExpLockData.NO_CAP) {
                targets.add(pokemon);
            } else {
                capped++;
            }
        }
        if (targets.isEmpty()) {
            throw NOTHING_TO_LOCK.create();
        }
        boolean locked = ExpLockData.toggleLocks(targets);
        MutableComponent message = Component.literal("Exp for your party is now ").append(lockState(locked));
        if (capped > 0) {
            message.append(" (" + capped + " with a level cap unchanged)");
        }
        reply(ctx, message);
        return targets.size();
    }

    private static int setLevel(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Pokemon pokemon = getPokemon(ctx);
        int level = IntegerArgumentType.getInteger(ctx, LEVEL);
        ExpLockData.setLevelCap(pokemon, level);
        reply(ctx, prefix(pokemon, " is now locked at ").append(state("Level " + level, ChatFormatting.YELLOW)));
        return Command.SINGLE_SUCCESS;
    }

    private static int status(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Pokemon pokemon = getPokemon(ctx);
        int cap = ExpLockData.getLevelCap(pokemon);
        MutableComponent message;
        if (ExpLockData.isLocked(pokemon)) {
            message = prefix(pokemon, " is currently ").append(state("LOCKED", ChatFormatting.RED));
        } else if (cap != ExpLockData.NO_CAP) {
            message = prefix(pokemon, " is currently locked at ").append(state("Level " + cap, ChatFormatting.YELLOW));
        } else {
            message = prefix(pokemon, " is currently ").append(state("UNLOCKED", ChatFormatting.GREEN));
        }
        reply(ctx, message);
        return Command.SINGLE_SUCCESS;
    }

    private static Pokemon getPokemon(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        int slot = IntegerArgumentType.getInteger(ctx, SLOT);
        Pokemon pokemon = Cobblemon.INSTANCE.getStorage()
                .getParty(ctx.getSource().getPlayerOrException())
                .get(slot - 1);
        if (pokemon == null) {
            throw EMPTY_SLOT.create(slot);
        }
        return pokemon;
    }

    private static MutableComponent prefix(Pokemon pokemon, String suffix) {
        return Component.literal("Exp for ").append(pokemon.getDisplayName(false)).append(suffix);
    }

    private static MutableComponent lockState(boolean locked) {
        return locked ? state("LOCKED", ChatFormatting.RED) : state("UNLOCKED", ChatFormatting.GREEN);
    }

    private static MutableComponent state(String text, ChatFormatting color) {
        return Component.literal(text).withStyle(color);
    }

    private static void reply(CommandContext<CommandSourceStack> ctx, Component message) {
        ctx.getSource().sendSuccess(() -> message, false);
    }
}
