package de.niklasmetzger.crownscore.startpaket;

import de.niklasmetzger.crownscore.CrownsCore;
import de.niklasmetzger.crownscore.economy.Economy;
import de.niklasmetzger.crownscore.util.Msg;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.UUID;

/** Gibt Spielern, die zum allerersten Mal auf den Server kommen, das Startpaket. */
public final class StartpaketService {
    private StartpaketService() {}

    /** Noch nie online: kein einziges Verlassen des Spiels in der Statistik und das Paket noch nicht bekommen. */
    public static boolean neu(ServerPlayer p) {
        return p.getStats().getValue(Stats.CUSTOM.get(Stats.LEAVE_GAME)) == 0
                && !StartpaketData.get(p.server).erhalten.contains(p.getUUID());
    }

    /**
     * Legt das Paket ins Inventar: jeder Gegenstand auf seinen Platz, ist der belegt irgendwo hin, ist alles voll vor
     * die Fuesse. Dazu das Geld. Gibt die Zahl der Gegenstaende zurueck.
     */
    public static int ausgeben(ServerPlayer p) {
        StartpaketData d = StartpaketData.get(p.server);
        Inventory inv = p.getInventory();
        int n = 0;
        for (int i = 0; i < StartpaketData.PLAETZE; i++) {
            ItemStack s = d.items[i];
            if (s.isEmpty()) continue;
            ItemStack c = s.copy();
            n++;
            if (inv.getItem(i).isEmpty()) {
                inv.setItem(i, c);
            } else if (!inv.add(c) || !c.isEmpty()) {
                p.drop(c, false);
            }
        }
        inv.setChanged();
        p.inventoryMenu.broadcastChanges();
        if (d.geld > 0) geld(p, d, d.geld);
        d.erhalten.add(p.getUUID());
        d.setDirty();
        return n;
    }

    private static void geld(ServerPlayer p, StartpaketData d, double betrag) {
        boolean ok;
        try {
            ok = Economy.get().deposit(p, betrag);
        } catch (Throwable t) {
            CrownsCore.LOGGER.warn("Startpaket: Geld fuer {} nicht gutgeschrieben: {}", p.getGameProfile().getName(), t.toString());
            ok = false;
        }
        if (ok) {
            d.geldOffen.remove(p.getUUID());
        } else {
            d.geldOffen.merge(p.getUUID(), betrag, Double::sum);
        }
        d.setDirty();
    }

    /** Was an Geld noch aussteht (Konto war beim Ausgeben nicht bereit), wird beim naechsten Login nachgezahlt. */
    private static void nachzahlen(ServerPlayer p) {
        StartpaketData d = StartpaketData.get(p.server);
        Double offen = d.geldOffen.remove(p.getUUID());
        if (offen == null || offen <= 0) return;
        geld(p, d, offen);
        if (!d.geldOffen.containsKey(p.getUUID())) Msg.player(p, "§aStartgeld nachgezahlt: §f" + Msg.money(offen));
    }

    public static final class Events {
        @SubscribeEvent(priority = EventPriority.LOW)
        public void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
            if (!(e.getEntity() instanceof ServerPlayer p)) return;
            MinecraftServer server = p.server;
            StartpaketData d = StartpaketData.get(server);
            UUID id = p.getUUID();
            if (!d.aktiv || d.leer() || !neu(p)) {
                if (d.geldOffen.containsKey(id)) server.tell(new TickTask(server.getTickCount() + 40, () -> nachzahlen(p)));
                return;
            }
            // Einen Moment warten, bis Inventar und Konto (Wirtschaftsmod) sicher bereit sind
            server.tell(new TickTask(server.getTickCount() + 40, () -> {
                if (p.isRemoved() || StartpaketData.get(server).erhalten.contains(id)) return;
                int n = ausgeben(p);
                StringBuilder m = new StringBuilder("§aWillkommen auf dem Server! Du hast dein Startpaket bekommen");
                if (n > 0) m.append(" §7(").append(n).append(n == 1 ? " Gegenstand" : " Gegenstände");
                if (d.geld > 0) m.append(n > 0 ? ", " : " §7(").append(Msg.money(d.geld));
                if (n > 0 || d.geld > 0) m.append(")");
                Msg.player(p, m.append("§a.").toString());
                CrownsCore.LOGGER.info("Startpaket an {} ausgegeben ({} Gegenstaende, {} Geld)", p.getGameProfile().getName(), n, d.geld);
            }));
        }
    }
}
