package de.niklasmetzger.crownscore.boerse;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

/** /boerse: Warenboerse ohne Lager oeffnen (ansehen, eigene Auftraege, Abholfach). Handeln mit Lager geht am Anschluss. */
public final class BoerseCommand {
    private BoerseCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("boerse").executes(ctx -> {
            BoerseService.ohneLager(ctx.getSource().getPlayerOrException());
            return 1;
        }));
    }
}
