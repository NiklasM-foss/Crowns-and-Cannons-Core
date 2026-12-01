package de.niklasmetzger.crownscore.startpaket;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import de.niklasmetzger.crownscore.util.CommandUtil;
import de.niklasmetzger.crownscore.util.Msg;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** /startpaket: was Spieler beim allerersten Login bekommen. Nur fuer Admins. */
public final class StartpaketCommand {
    private StartpaketCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("startpaket")
                .executes(StartpaketCommand::bearbeiten)
                .then(Commands.literal("bearbeiten").executes(StartpaketCommand::bearbeiten))
                .then(Commands.literal("uebernehmen").executes(StartpaketCommand::uebernehmen))
                .then(Commands.literal("info").executes(StartpaketCommand::info))
                .then(Commands.literal("geld")
                        .then(Commands.argument("betrag", DoubleArgumentType.doubleArg(0)).executes(ctx -> {
                            if (!CommandUtil.admin(ctx.getSource())) return 0;
                            StartpaketData s = StartpaketData.get(ctx.getSource().getServer());
                            s.geld = DoubleArgumentType.getDouble(ctx, "betrag");
                            s.setDirty();
                            Msg.ok(ctx.getSource(), s.geld > 0 ? "Startgeld: " + Msg.money(s.geld) : "Kein Startgeld mehr.");
                            return 1;
                        })))
                .then(Commands.literal("an").executes(ctx -> schalten(ctx, true)))
                .then(Commands.literal("aus").executes(ctx -> schalten(ctx, false)))
                .then(Commands.literal("leeren").executes(ctx -> {
                    if (!CommandUtil.admin(ctx.getSource())) return 0;
                    StartpaketData s = StartpaketData.get(ctx.getSource().getServer());
                    java.util.Arrays.fill(s.items, ItemStack.EMPTY);
                    s.geld = 0;
                    s.setDirty();
                    Msg.ok(ctx.getSource(), "Startpaket geleert.");
                    return 1;
                }))
                .then(Commands.literal("testen").executes(ctx -> {
                    if (!CommandUtil.admin(ctx.getSource())) return 0;
                    return geben(ctx, ctx.getSource().getPlayerOrException());
                }))
                .then(Commands.literal("geben")
                        .then(Commands.argument("spieler", EntityArgument.player()).executes(ctx -> {
                            if (!CommandUtil.admin(ctx.getSource())) return 0;
                            return geben(ctx, EntityArgument.getPlayer(ctx, "spieler"));
                        }))));
    }

    private static int bearbeiten(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        if (!CommandUtil.admin(ctx.getSource())) return 0;
        StartpaketMenu.oeffnen(ctx.getSource().getPlayerOrException());
        return 1;
    }

    /** Das eigene Inventar samt Ruestung als Startpaket uebernehmen. */
    private static int uebernehmen(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        if (!CommandUtil.admin(ctx.getSource())) return 0;
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        StartpaketData s = StartpaketData.get(p.server);
        for (int i = 0; i < StartpaketData.PLAETZE; i++) s.items[i] = p.getInventory().getItem(i).copy();
        s.setDirty();
        Msg.ok(ctx.getSource(), "Dein Inventar ist jetzt das Startpaket (" + s.anzahl() + " Plätze belegt).");
        return 1;
    }

    private static int info(CommandContext<CommandSourceStack> ctx) {
        if (!CommandUtil.admin(ctx.getSource())) return 0;
        StartpaketData s = StartpaketData.get(ctx.getSource().getServer());
        Msg.info(ctx.getSource(), "Startpaket " + (s.aktiv ? "§aan" : "§caus") + "§7, " + s.anzahl() + " Plätze belegt, Startgeld "
                + Msg.money(s.geld) + ", schon ausgegeben an " + s.erhalten.size() + " Spieler.");
        for (int i = 0; i < StartpaketData.PLAETZE; i++) {
            ItemStack it = s.items[i];
            if (it.isEmpty()) continue;
            Msg.line(ctx.getSource(), "§7" + platz(i) + ": §f" + it.getCount() + "x " + it.getHoverName().getString());
        }
        return 1;
    }

    private static String platz(int i) {
        return switch (i) {
            case 36 -> "Schuhe";
            case 37 -> "Hose";
            case 38 -> "Brustpanzer";
            case 39 -> "Helm";
            case 40 -> "Zweithand";
            default -> i < 9 ? "Leiste " + (i + 1) : "Inventar " + (i - 8);
        };
    }

    private static int schalten(CommandContext<CommandSourceStack> ctx, boolean an) {
        if (!CommandUtil.admin(ctx.getSource())) return 0;
        StartpaketData s = StartpaketData.get(ctx.getSource().getServer());
        s.aktiv = an;
        s.setDirty();
        Msg.ok(ctx.getSource(), an ? "Neue Spieler bekommen das Startpaket." : "Startpaket wird nicht mehr ausgegeben.");
        return 1;
    }

    private static int geben(CommandContext<CommandSourceStack> ctx, ServerPlayer ziel) {
        StartpaketData s = StartpaketData.get(ctx.getSource().getServer());
        if (s.leer()) {
            Msg.err(ctx.getSource(), "Das Startpaket ist leer. Erst mit /startpaket bearbeiten füllen.");
            return 0;
        }
        int n = StartpaketService.ausgeben(ziel);
        Msg.ok(ctx.getSource(), "Startpaket an " + ziel.getGameProfile().getName() + " gegeben (" + n + " Gegenstände"
                + (s.geld > 0 ? ", " + Msg.money(s.geld) : "") + ").");
        if (ziel != ctx.getSource().getEntity()) Msg.player(ziel, "§aDu hast das Startpaket bekommen.");
        return 1;
    }
}
