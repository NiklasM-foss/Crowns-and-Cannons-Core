package de.niklasmetzger.crownscore.zeitung;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import de.niklasmetzger.crownscore.util.CommandUtil;
import de.niklasmetzger.crownscore.util.Msg;
import de.niklasmetzger.crownscore.util.TimeUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** /zeitung: lesen, Archiv, Exemplar holen; Admins: Ausgabe jetzt erstellen, Fotos ansehen und loeschen. */
public final class ZeitungCommand {
    private ZeitungCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("zeitung")
                .executes(ctx -> lesen(ctx, 0))
                .then(Commands.literal("lesen")
                        .executes(ctx -> lesen(ctx, 0))
                        .then(Commands.argument("nr", IntegerArgumentType.integer(1)).executes(ctx -> lesen(ctx, IntegerArgumentType.getInteger(ctx, "nr")))))
                .then(Commands.literal("exemplar")
                        .executes(ctx -> exemplar(ctx, 0))
                        .then(Commands.argument("nr", IntegerArgumentType.integer(1)).executes(ctx -> exemplar(ctx, IntegerArgumentType.getInteger(ctx, "nr")))))
                .then(Commands.literal("archiv").executes(ZeitungCommand::archiv))
                .then(Commands.literal("erstellen").executes(ctx -> {
                    if (!CommandUtil.admin(ctx.getSource())) return 0;
                    ServerPlayer p = ctx.getSource().getPlayer();
                    String m = ZeitungService.erstellen(ctx.getSource().getServer(), p);
                    ctx.getSource().sendSystemMessage(Msg.text(m));
                    return m.startsWith("§c") ? 0 : 1;
                }))
                .then(Commands.literal("fotos").executes(ZeitungCommand::fotos)
                        .then(Commands.literal("loeschen")
                                .then(Commands.argument("id", StringArgumentType.word()).executes(ctx -> {
                                    if (!CommandUtil.admin(ctx.getSource())) return 0;
                                    String id = StringArgumentType.getString(ctx, "id");
                                    boolean ok = ZeitungFotos.loeschen(ctx.getSource().getServer(), id);
                                    ctx.getSource().sendSystemMessage(Msg.text(ok ? "§aFoto " + id + " gelöscht." : "§cKein Foto " + id + "."));
                                    return ok ? 1 : 0;
                                })))));
    }

    private static int lesen(CommandContext<CommandSourceStack> ctx, int nr) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        if (ZeitungService.neueste(p.server) == 0) {
            Msg.player(p, "§7Es ist noch keine Ausgabe erschienen.");
            return 0;
        }
        ZeitungService.anfrage(p, nr, List.of(), true);
        return 1;
    }

    private static int exemplar(CommandContext<CommandSourceStack> ctx, int nr) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        int n = nr <= 0 ? ZeitungService.neueste(p.server) : nr;
        ItemStack s = n == 0 ? ItemStack.EMPTY : ZeitungService.exemplar(p.server, n);
        if (s.isEmpty()) {
            Msg.player(p, "§cDiese Ausgabe gibt es nicht.");
            return 0;
        }
        if (!p.getInventory().add(s)) {
            Msg.player(p, "§cKein Platz im Inventar.");
            return 0;
        }
        Msg.player(p, "§aExemplar Nr. " + n + " ins Inventar gelegt.");
        return 1;
    }

    private static int archiv(CommandContext<CommandSourceStack> ctx) {
        List<ZeitungData.Ausgabe> l = ZeitungData.get(ctx.getSource().getServer()).ausgaben;
        if (l.isEmpty()) {
            Msg.info(ctx.getSource(), "Es ist noch keine Ausgabe erschienen.");
            return 0;
        }
        Msg.info(ctx.getSource(), "Die letzten Ausgaben (Klick zum Lesen):");
        for (int i = l.size() - 1; i >= Math.max(0, l.size() - 10); i--) {
            ZeitungData.Ausgabe a = l.get(i);
            MutableComponent c = Component.literal(" Nr. " + a.nr() + " §7" + a.datum() + "§f: " + a.schlagzeile());
            c.setStyle(Style.EMPTY.withColor(ChatFormatting.WHITE).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/zeitung lesen " + a.nr())));
            ctx.getSource().sendSystemMessage(c);
        }
        return 1;
    }

    private static int fotos(CommandContext<CommandSourceStack> ctx) {
        if (!CommandUtil.admin(ctx.getSource())) return 0;
        List<ZeitungData.Foto> l = ZeitungData.get(ctx.getSource().getServer()).fotos;
        Msg.info(ctx.getSource(), l.size() + " Fotos, die neuesten:");
        for (int i = l.size() - 1; i >= Math.max(0, l.size() - 15); i--) {
            ZeitungData.Foto f = l.get(i);
            ctx.getSource().sendSystemMessage(Msg.text(" §f" + f.id() + " §7" + TimeUtil.fmtShort(f.zeit()) + " " + f.fotograf() + (f.kamera() ? " (Kamera)" : "")
                    + ": " + (f.unterschrift().isEmpty() ? f.anlass() : f.unterschrift()) + " §8/zeitung fotos loeschen " + f.id()));
        }
        return 1;
    }
}
