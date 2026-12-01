package de.niklasmetzger.crownscore.gericht;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import de.niklasmetzger.crownscore.util.CommandUtil;
import de.niklasmetzger.crownscore.util.Msg;
import de.niklasmetzger.crownscore.util.Names;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** /gericht: Verhandlungen mit Discord-Buehne. Dasselbe geht am Richterpult und am Rednerpult. */
public final class GerichtCommand {
    private GerichtCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("gericht")
                .executes(ctx -> {
                    for (String z : GerichtService.statusZeilen(ctx.getSource().getServer())) ctx.getSource().sendSystemMessage(Msg.text(z));
                    return 1;
                })
                .then(Commands.literal("pult").executes(ctx -> {
                    GerichtService.pult(ctx.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("melden").executes(ctx -> antwort(ctx, GerichtService.melden(ctx.getSource().getPlayerOrException()))))
                .then(Commands.literal("zurueckziehen").executes(ctx -> antwort(ctx, GerichtService.zurueckziehen(ctx.getSource().getPlayerOrException()))))
                .then(Commands.literal("eroeffnen")
                        .then(Commands.argument("titel", StringArgumentType.greedyString())
                                .executes(ctx -> antwort(ctx, GerichtService.eroeffnen(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "titel"))))))
                .then(Commands.literal("schliessen").executes(ctx -> antwort(ctx, GerichtService.schliessen(ctx.getSource().getPlayerOrException()))))
                .then(Commands.literal("wort")
                        .then(Commands.argument("spieler", GameProfileArgument.gameProfile())
                                .executes(ctx -> wort(ctx, true))))
                .then(Commands.literal("entziehen")
                        .then(Commands.argument("spieler", GameProfileArgument.gameProfile())
                                .executes(ctx -> wort(ctx, false))))
                .then(Commands.literal("klage")
                        .then(Commands.argument("spieler", GameProfileArgument.gameProfile())
                                .then(Commands.argument("grund", StringArgumentType.greedyString())
                                        .executes(ctx -> {
                                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                                            Collection<GameProfile> gps = GameProfileArgument.getGameProfiles(ctx, "spieler");
                                            if (gps.size() != 1) return antwort(ctx, "§cBitte genau einen Spieler angeben.");
                                            return antwort(ctx, GerichtFaelle.klage(p, gps.iterator().next(), StringArgumentType.getString(ctx, "grund")));
                                        }))))
                .then(Commands.literal("faelle")
                        .executes(ctx -> faelle(ctx, false))
                        .then(Commands.literal("alle").executes(ctx -> faelle(ctx, true))))
                .then(Commands.literal("verhandeln")
                        .then(Commands.argument("nr", IntegerArgumentType.integer(1))
                                .executes(ctx -> antwort(ctx, GerichtFaelle.verhandeln(ctx.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(ctx, "nr"))))))
                .then(Commands.literal("abweisen")
                        .then(Commands.argument("nr", IntegerArgumentType.integer(1))
                                .executes(ctx -> antwort(ctx, GerichtFaelle.abweisen(ctx.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(ctx, "nr"), "")))
                                .then(Commands.argument("grund", StringArgumentType.greedyString())
                                        .executes(ctx -> antwort(ctx, GerichtFaelle.abweisen(ctx.getSource().getPlayerOrException(),
                                                IntegerArgumentType.getInteger(ctx, "nr"), StringArgumentType.getString(ctx, "grund")))))))
                .then(Commands.literal("geschworene")
                        .then(Commands.literal("anmelden").executes(ctx -> antwort(ctx, GerichtFaelle.anmelden(ctx.getSource().getPlayerOrException(), true))))
                        .then(Commands.literal("abmelden").executes(ctx -> antwort(ctx, GerichtFaelle.anmelden(ctx.getSource().getPlayerOrException(), false))))
                        .then(Commands.literal("auslosen")
                                .executes(ctx -> antwort(ctx, GerichtFaelle.auslosen(ctx.getSource().getPlayerOrException(), 0)))
                                .then(Commands.argument("anzahl", IntegerArgumentType.integer(1, 25))
                                        .executes(ctx -> antwort(ctx, GerichtFaelle.auslosen(ctx.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(ctx, "anzahl"))))))
                        .then(Commands.literal("ernennen")
                                .then(Commands.argument("spieler", GameProfileArgument.gameProfile())
                                        .executes(ctx -> geschworener(ctx, true))))
                        .then(Commands.literal("entlassen")
                                .then(Commands.argument("spieler", GameProfileArgument.gameProfile())
                                        .executes(ctx -> geschworener(ctx, false))))
                        .then(Commands.literal("abstimmen")
                                .then(Commands.argument("minuten", IntegerArgumentType.integer(1, 10080))
                                        .executes(ctx -> antwort(ctx, GerichtFaelle.abstimmen(ctx.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(ctx, "minuten"))))))
                        .then(Commands.literal("auszaehlen").executes(ctx -> antwort(ctx, GerichtFaelle.auszaehlen(ctx.getSource().getPlayerOrException())))))
                .then(Commands.literal("urteil")
                        .then(Commands.literal("freispruch")
                                .executes(ctx -> urteil(ctx, GerichtFaelle.Strafe.FREISPRUCH, 0, false, ""))
                                .then(Commands.argument("begruendung", StringArgumentType.greedyString())
                                        .executes(ctx -> urteil(ctx, GerichtFaelle.Strafe.FREISPRUCH, 0, false, StringArgumentType.getString(ctx, "begruendung")))))
                        .then(Commands.literal("geldstrafe")
                                .then(Commands.argument("betrag", DoubleArgumentType.doubleArg(0.01))
                                        .then(Commands.literal("klaeger")
                                                .executes(ctx -> urteil(ctx, GerichtFaelle.Strafe.GELDSTRAFE, DoubleArgumentType.getDouble(ctx, "betrag"), true, ""))
                                                .then(Commands.argument("begruendung", StringArgumentType.greedyString())
                                                        .executes(ctx -> urteil(ctx, GerichtFaelle.Strafe.GELDSTRAFE, DoubleArgumentType.getDouble(ctx, "betrag"), true,
                                                                StringArgumentType.getString(ctx, "begruendung")))))
                                        .then(Commands.literal("staat")
                                                .executes(ctx -> urteil(ctx, GerichtFaelle.Strafe.GELDSTRAFE, DoubleArgumentType.getDouble(ctx, "betrag"), false, ""))
                                                .then(Commands.argument("begruendung", StringArgumentType.greedyString())
                                                        .executes(ctx -> urteil(ctx, GerichtFaelle.Strafe.GELDSTRAFE, DoubleArgumentType.getDouble(ctx, "betrag"), false,
                                                                StringArgumentType.getString(ctx, "begruendung")))))))
                        .then(Commands.literal("haft")
                                .then(Commands.argument("minuten", IntegerArgumentType.integer(1))
                                        .executes(ctx -> urteil(ctx, GerichtFaelle.Strafe.HAFT, IntegerArgumentType.getInteger(ctx, "minuten"), false, ""))
                                        .then(Commands.argument("begruendung", StringArgumentType.greedyString())
                                                .executes(ctx -> urteil(ctx, GerichtFaelle.Strafe.HAFT, IntegerArgumentType.getInteger(ctx, "minuten"), false,
                                                        StringArgumentType.getString(ctx, "begruendung"))))))
                        .then(Commands.literal("bann")
                                .then(Commands.argument("stunden", IntegerArgumentType.integer(1))
                                        .executes(ctx -> urteil(ctx, GerichtFaelle.Strafe.BANN, IntegerArgumentType.getInteger(ctx, "stunden"), false, ""))
                                        .then(Commands.argument("begruendung", StringArgumentType.greedyString())
                                                .executes(ctx -> urteil(ctx, GerichtFaelle.Strafe.BANN, IntegerArgumentType.getInteger(ctx, "stunden"), false,
                                                        StringArgumentType.getString(ctx, "begruendung")))))))
                .then(Commands.literal("gefaengnis")
                        .then(Commands.literal("setzen").executes(ctx -> {
                            if (!CommandUtil.admin(ctx.getSource())) return 0;
                            return antwort(ctx, GerichtFaelle.gefaengnisSetzen(ctx.getSource().getPlayerOrException()));
                        })))
                .then(Commands.literal("freilassen")
                        .then(Commands.argument("spieler", GameProfileArgument.gameProfile())
                                .executes(ctx -> {
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    int n = 0;
                                    for (GameProfile gp : GameProfileArgument.getGameProfiles(ctx, "spieler")) n += antwort(ctx, GerichtFaelle.freilassen(p, gp.getId()));
                                    return n;
                                })))
                .then(Commands.literal("richter")
                        .executes(GerichtCommand::richterListe)
                        .then(Commands.literal("ernennen")
                                .then(Commands.argument("spieler", GameProfileArgument.gameProfile())
                                        .executes(ctx -> richter(ctx, true))))
                        .then(Commands.literal("entlassen")
                                .then(Commands.argument("spieler", GameProfileArgument.gameProfile())
                                        .executes(ctx -> richter(ctx, false))))));
    }

    private static int faelle(CommandContext<CommandSourceStack> ctx, boolean alle) {
        Msg.info(ctx.getSource(), alle ? "Alle Fälle (neueste zuerst):" : "Offene Fälle:");
        for (String z : GerichtFaelle.liste(ctx.getSource().getServer(), alle)) ctx.getSource().sendSystemMessage(Msg.text(" " + z));
        return 1;
    }

    private static int geschworener(CommandContext<CommandSourceStack> ctx, boolean ernennen) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        int n = 0;
        for (GameProfile gp : GameProfileArgument.getGameProfiles(ctx, "spieler")) n += antwort(ctx, GerichtFaelle.ernennen(p, gp.getId(), ernennen));
        return n;
    }

    private static int urteil(CommandContext<CommandSourceStack> ctx, GerichtFaelle.Strafe s, double wert, boolean anKlaeger, String grund)
            throws CommandSyntaxException {
        return antwort(ctx, GerichtFaelle.urteil(ctx.getSource().getPlayerOrException(), s, wert, anKlaeger, grund));
    }

    private static int antwort(CommandContext<CommandSourceStack> ctx, String m) {
        ctx.getSource().sendSystemMessage(Msg.text(m));
        return m.startsWith("§c") ? 0 : 1;
    }

    private static int wort(CommandContext<CommandSourceStack> ctx, boolean geben) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        Collection<GameProfile> gps = GameProfileArgument.getGameProfiles(ctx, "spieler");
        int n = 0;
        for (GameProfile gp : gps) n += antwort(ctx, GerichtService.wort(p, "p:" + gp.getId(), geben));
        return n;
    }

    private static int richterListe(CommandContext<CommandSourceStack> ctx) {
        List<String> namen = new ArrayList<>();
        for (UUID u : GerichtData.get(ctx.getSource().getServer()).richter) namen.add(Names.of(ctx.getSource().getServer(), u));
        Msg.info(ctx.getSource(), "Richter: " + (namen.isEmpty() ? "keine ernannt (Admins dürfen immer)" : String.join(", ", namen)));
        return 1;
    }

    private static int richter(CommandContext<CommandSourceStack> ctx, boolean ernennen) throws CommandSyntaxException {
        if (!CommandUtil.admin(ctx.getSource())) return 0;
        GerichtData d = GerichtData.get(ctx.getSource().getServer());
        for (GameProfile gp : GameProfileArgument.getGameProfiles(ctx, "spieler")) {
            boolean geaendert = ernennen ? d.richter.add(gp.getId()) : d.richter.remove(gp.getId());
            if (ernennen) Msg.ok(ctx.getSource(), gp.getName() + (geaendert ? " ist jetzt Richter." : " ist schon Richter."));
            else Msg.ok(ctx.getSource(), gp.getName() + (geaendert ? " ist kein Richter mehr." : " war kein Richter."));
            ServerPlayer p = ctx.getSource().getServer().getPlayerList().getPlayer(gp.getId());
            if (p != null && geaendert) Msg.player(p, ernennen ? "§6Gericht: §aDu bist jetzt Richter. Das Richterpult oder /gericht pult öffnet das Gericht."
                    : "§6Gericht: §7Du bist kein Richter mehr.");
        }
        d.setDirty();
        return 1;
    }
}
