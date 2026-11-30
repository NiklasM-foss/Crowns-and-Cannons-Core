package de.niklasmetzger.crownscore.gericht;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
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
                .then(Commands.literal("richter")
                        .executes(GerichtCommand::richterListe)
                        .then(Commands.literal("ernennen")
                                .then(Commands.argument("spieler", GameProfileArgument.gameProfile())
                                        .executes(ctx -> richter(ctx, true))))
                        .then(Commands.literal("entlassen")
                                .then(Commands.argument("spieler", GameProfileArgument.gameProfile())
                                        .executes(ctx -> richter(ctx, false))))));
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
