package de.niklasmetzger.crownscore.rueckruf;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import de.niklasmetzger.crownscore.util.CommandUtil;
import de.niklasmetzger.crownscore.util.Msg;
import de.niklasmetzger.crownscore.util.TimeUtil;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

/** /rueckruf: gesperrte Items einziehen und die Zutaten im Rucksack erstatten. Nur fuer Admins. */
public final class RueckrufCommand {
    private RueckrufCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("rueckruf")
                .executes(RueckrufCommand::liste)
                .then(Commands.literal("liste").executes(RueckrufCommand::liste))
                .then(Commands.literal("hinzufuegen")
                        .then(Commands.argument("item", StringArgumentType.greedyString())
                                .suggests((c, b) -> SharedSuggestionProvider.suggestResource(ForgeRegistries.ITEMS.getKeys(), b))
                                .executes(RueckrufCommand::hinzufuegen)))
                .then(Commands.literal("entfernen")
                        .then(Commands.argument("item", StringArgumentType.greedyString())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(RueckrufData.get(c.getSource().getServer()).items, b))
                                .executes(RueckrufCommand::entfernen)))
                .then(Commands.literal("vorschau")
                        .then(Commands.argument("item", StringArgumentType.greedyString())
                                .suggests((c, b) -> SharedSuggestionProvider.suggestResource(ForgeRegistries.ITEMS.getKeys(), b))
                                .executes(RueckrufCommand::vorschau)))
                .then(Commands.literal("pruefen").executes(ctx -> {
                    if (!CommandUtil.admin(ctx.getSource())) return 0;
                    int n = RueckrufService.alleOnline(ctx.getSource().getServer());
                    Msg.ok(ctx.getSource(), n == 0 ? "Bei keinem Spieler online etwas gefunden." : "Bei " + n + " Spielern eingezogen.");
                    return 1;
                }))
                .then(Commands.literal("protokoll").executes(RueckrufCommand::protokoll)));
    }

    private static String id(CommandContext<CommandSourceStack> ctx) {
        String s = StringArgumentType.getString(ctx, "item").trim();
        return s.contains(":") ? s : "minecraft:" + s;
    }

    private static int hinzufuegen(CommandContext<CommandSourceStack> ctx) {
        if (!CommandUtil.admin(ctx.getSource())) return 0;
        String id = id(ctx);
        Item item = RueckrufService.item(id);
        if (item == null) {
            Msg.err(ctx.getSource(), "Unbekanntes Item: " + id);
            return 0;
        }
        RueckrufData d = RueckrufData.get(ctx.getSource().getServer());
        if (!d.items.add(id)) {
            Msg.err(ctx.getSource(), id + " ist schon zurückgerufen.");
            return 0;
        }
        d.setDirty();
        Msg.ok(ctx.getSource(), id + " ist zurückgerufen. Wer es hat, verliert es und bekommt die Zutaten im Rucksack (online sofort, sonst beim nächsten Login).");
        vorschauText(ctx.getSource(), item);
        int n = RueckrufService.alleOnline(ctx.getSource().getServer());
        if (n > 0) Msg.info(ctx.getSource(), "Gerade bei " + n + " Spielern eingezogen.");
        return 1;
    }

    private static int entfernen(CommandContext<CommandSourceStack> ctx) {
        if (!CommandUtil.admin(ctx.getSource())) return 0;
        String id = id(ctx);
        RueckrufData d = RueckrufData.get(ctx.getSource().getServer());
        if (!d.items.remove(id)) {
            Msg.err(ctx.getSource(), id + " ist nicht zurückgerufen.");
            return 0;
        }
        d.setDirty();
        Msg.ok(ctx.getSource(), "Rückruf für " + id + " aufgehoben.");
        return 1;
    }

    private static int vorschau(CommandContext<CommandSourceStack> ctx) {
        if (!CommandUtil.admin(ctx.getSource())) return 0;
        Item item = RueckrufService.item(id(ctx));
        if (item == null) {
            Msg.err(ctx.getSource(), "Unbekanntes Item: " + id(ctx));
            return 0;
        }
        RueckrufService.cacheLeeren();
        vorschauText(ctx.getSource(), item);
        return 1;
    }

    private static void vorschauText(CommandSourceStack src, Item item) {
        var e = RueckrufService.erstattung(src.getServer(), item);
        if (e.isEmpty()) {
            Msg.info(src, "§eKein Rezept gefunden, es gibt nur die eingebauten Module zurück (falls vorhanden).");
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (ItemStack z : e.get().zutaten()) sb.append(sb.length() == 0 ? "" : ", ").append(z.getCount()).append("x ").append(z.getHoverName().getString());
        Msg.info(src, "Erstattung je " + (e.get().ergibt() > 1 ? e.get().ergibt() + " Stück" : "Stück") + ": §f" + sb + " §7(" + e.get().quelle() + ")");
    }

    private static int liste(CommandContext<CommandSourceStack> ctx) {
        if (!CommandUtil.admin(ctx.getSource())) return 0;
        RueckrufData d = RueckrufData.get(ctx.getSource().getServer());
        if (d.items.isEmpty()) {
            Msg.info(ctx.getSource(), "Nichts zurückgerufen. /rueckruf hinzufuegen <Item>");
            return 1;
        }
        Msg.info(ctx.getSource(), "Zurückgerufen (" + d.items.size() + "):");
        for (String id : d.items) {
            int n = 0;
            for (RueckrufData.Eintrag e : d.protokoll) if (e.item().equals(id)) n += e.anzahl();
            Msg.line(ctx.getSource(), "§f" + id + " §7(" + n + " eingezogen)");
        }
        return 1;
    }

    private static int protokoll(CommandContext<CommandSourceStack> ctx) {
        if (!CommandUtil.admin(ctx.getSource())) return 0;
        List<RueckrufData.Eintrag> l = RueckrufData.get(ctx.getSource().getServer()).protokoll;
        if (l.isEmpty()) {
            Msg.info(ctx.getSource(), "Noch nichts eingezogen.");
            return 1;
        }
        for (int i = Math.max(0, l.size() - 15); i < l.size(); i++) {
            RueckrufData.Eintrag e = l.get(i);
            Msg.line(ctx.getSource(), "§7" + TimeUtil.fmtShort(e.zeit()) + " §f" + e.spieler() + "§7: " + e.anzahl() + "x " + e.item());
        }
        return 1;
    }
}
