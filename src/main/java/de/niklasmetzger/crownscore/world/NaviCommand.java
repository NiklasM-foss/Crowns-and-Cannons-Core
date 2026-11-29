package de.niklasmetzger.crownscore.world;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import de.niklasmetzger.crownscore.data.Stadt;
import de.niklasmetzger.crownscore.util.Msg;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.server.level.ServerPlayer;

/** /navi: Seeroute zu einer Stadt oder zu Koordinaten, /navi stopp. Das Ziel geht auch per Rechtsklick auf der World Map. */
public final class NaviCommand {
    private NaviCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("navi")
                .executes(NaviCommand::info)
                .then(Commands.literal("stopp").executes(ctx -> {
                    NaviService.stopp(ctx.getSource().getPlayerOrException(), false);
                    return 1;
                }))
                .then(Commands.argument("x", IntegerArgumentType.integer(-30_000_000, 30_000_000))
                        .then(Commands.argument("z", IntegerArgumentType.integer(-30_000_000, 30_000_000))
                                .executes(NaviCommand::koordinaten)))
                .then(Commands.argument("stadt", StringArgumentType.string())
                        .suggests((ctx, b) -> ctx.getSource().getEntity() instanceof ServerPlayer p
                                ? SharedSuggestionProvider.suggest(NaviService.staedte(p).stream()
                                .map(s -> s.name.matches("[A-Za-z0-9_.+-]+") ? s.name : "\"" + s.name + "\"").toList(), b)
                                : b.buildFuture())
                        .executes(NaviCommand::stadt)));
    }

    private static int info(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        NaviService.Ziel z = NaviService.ziel(p);
        CommandSourceStack src = ctx.getSource();
        if (z != null) Msg.info(src, "Navi laeuft: Ziel §f" + z.name() + "§r (" + z.x() + ", " + z.z() + ").");
        Msg.line(src, " §e/navi <Stadt>§7 oder §e/navi <x> <z>§7: Seeroute dorthin, als Linie auf Minimap und World Map.");
        Msg.line(src, " §7Auf der World Map geht es auch per Rechtsklick: §fNavi hierher§7.");
        Msg.line(src, " §e/navi stopp§7: Navi beenden.");
        return 1;
    }

    private static int koordinaten(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        int x = IntegerArgumentType.getInteger(ctx, "x"), z = IntegerArgumentType.getInteger(ctx, "z");
        NaviService.starten(p, x + ", " + z, x, z, false);
        return 1;
    }

    private static int stadt(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        String name = StringArgumentType.getString(ctx, "stadt");
        for (Stadt s : NaviService.staedte(p)) {
            if (s.name.equalsIgnoreCase(name)) {
                NaviService.starten(p, s.name, s.pos.getX(), s.pos.getZ(), false);
                return 1;
            }
        }
        Msg.err(ctx.getSource(), "Keine Stadt namens " + name + ", die du kennst. Fremde Staedte musst du erst entdecken.");
        return 0;
    }
}
