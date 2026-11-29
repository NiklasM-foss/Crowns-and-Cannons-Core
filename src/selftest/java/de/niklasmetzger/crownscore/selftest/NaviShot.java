package de.niklasmetzger.crownscore.selftest;

import de.niklasmetzger.crownscore.client.ClientNavi;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.util.List;

/**
 * Client-Test des Navis auf Xaero's World Map: nur mit -Dcrownscore.navi=1 (./gradlew runClient -PkartenTest).
 * Stellt sich nach Kiel, setzt das Ziel Tallinn ueber das Rechtsklick-Menue der World Map, macht Screenshots von
 * Karte und Actionbar, prueft Neuberechnung und Ankunft und beendet das Spiel. Der Spieler braucht OP fuer /tp.
 */
@Mod.EventBusSubscriber(modid = "crownscoretest", value = Dist.CLIENT)
public final class NaviShot {
    private static final Logger LOG = LoggerFactory.getLogger("CCTEST");
    private static final int KIEL_X = 1383, KIEL_Z = -7418, TALLINN_X = 3379, TALLINN_Z = -8116;
    private static int ticks = -1, standVorher;
    /** Xaero's GuiMap, per Reflection (ihre Oberklasse liegt in xaerolib, die zum Kompilieren fehlt). */
    private static net.minecraft.client.gui.screens.Screen karte;

    private NaviShot() {}

    private static void check(String name, boolean ok, String detail) {
        LOG.info("[CCTEST] {} {}{}", ok ? "PASS" : "FAIL", name, detail == null || detail.isEmpty() ? "" : " -> " + detail);
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !"1".equals(System.getProperty("crownscore.navi"))) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        ticks++;
        try {
            schritt(mc);
        } catch (Throwable t) {
            check("Navi-Client: Ausnahme bei Tick " + ticks, false, t.toString());
            LOG.error("Navi-Client", t);
            ticks = 2000;
        }
    }

    private static void schritt(Minecraft mc) throws Exception {
        switch (ticks) {
            case 20 -> {
                if (mc.player.isDeadOrDying()) mc.player.respawn();
            }
            case 40 -> {
                LOG.info("[CCTEST] START Navi-Client");
                mc.player.connection.sendCommand("gamemode spectator");
                mc.player.connection.sendCommand("tp @s " + KIEL_X + " 90 " + KIEL_Z + " 70 0");
            }
            case 200 -> {
                var s = xaero.map.WorldMapSession.getCurrentSession();
                check("Navi-Client: World Map geladen", s != null && s.getMapProcessor() != null, "");
                Class<?> gm = Class.forName("xaero.map.gui.GuiMap");
                karte = (net.minecraft.client.gui.screens.Screen) gm.getConstructor(net.minecraft.client.gui.screens.Screen.class,
                        net.minecraft.client.gui.screens.Screen.class, xaero.map.MapProcessor.class, net.minecraft.world.entity.Entity.class)
                        .newInstance(null, null, s.getMapProcessor(), mc.player);
                mc.setScreen(karte);
            }
            case 260 -> {
                setze("rightClickX", TALLINN_X);
                setze("rightClickZ", TALLINN_Z);
                setze("rightClickDim", Level.OVERWORLD);
                List<xaero.map.gui.dropdown.rightclick.RightClickOption> opts = optionen();
                xaero.map.gui.dropdown.rightclick.RightClickOption navi = null;
                StringBuilder namen = new StringBuilder();
                for (var o : opts) {
                    namen.append(o.getDisplayName().getString()).append(" | ");
                    if (o.getDisplayName().getString().contains("Navi hierher")) navi = o;
                }
                check("Navi-Client: Eintrag Navi hierher im Kartenmenue", navi != null, namen.toString());
                if (navi != null) navi.onAction(karte);
            }
            case 400 -> {
                check("Navi-Client: Route angekommen", ClientNavi.aktiv(), ClientNavi.ziel());
                Field f = karte.getClass().getDeclaredField("destScale");
                f.setAccessible(true);
                f.setDouble(null, 0.35);
            }
            case 520 -> shot(mc, "navi_karte.png");
            case 525 -> {
                Field f = karte.getClass().getDeclaredField("destScale");
                f.setAccessible(true);
                f.setDouble(null, 3.0);
            }
            case 600 -> shot(mc, "navi_karte_nah.png");
            case 610 -> {
                // Menue mit "Navi beenden"
                List<xaero.map.gui.dropdown.rightclick.RightClickOption> opts = optionen();
                boolean beenden = opts.stream().anyMatch(o -> o.getDisplayName().getString().contains("Navi beenden"));
                check("Navi-Client: Eintrag Navi beenden, solange das Navi laeuft", beenden, "");
                mc.setScreen(null);
                mc.player.connection.sendCommand("tp @s " + (KIEL_X + 60) + " 90 " + (KIEL_Z - 20) + " 60 0");
            }
            case 670 -> shot(mc, "navi_hud.png");
            case 690 -> {
                // weit neben die Route (Bottnischer Meerbusen): der Client muss eine neue Route anfordern
                standVorher = ClientNavi.hash();
                mc.player.connection.sendCommand("tp @s 2662 90 -8328");
            }
            case 900 -> {
                int[] z = ClientNavi.zielPunkt();
                check("Navi-Client: nach Abweichung neue Route zum selben Ziel", ClientNavi.aktiv() && z != null && z[0] == TALLINN_X
                        && ClientNavi.hash() != standVorher, z == null ? "" : z[0] + " " + z[1]);
                mc.player.connection.sendCommand("tp @s " + TALLINN_X + " 90 " + TALLINN_Z);
            }
            case 1000 -> {
                check("Navi-Client: am Ziel beendet", !ClientNavi.aktiv(), ClientNavi.ziel());
            }
            case 1060 -> {
                mc.player.connection.sendCommand("tp @s " + KIEL_X + " 90 " + KIEL_Z);
            }
            case 1100 -> mc.player.connection.sendCommand("navi " + TALLINN_X + " " + TALLINN_Z);
            case 1200 -> {
                check("Navi-Client: /navi mit Koordinaten", ClientNavi.aktiv(), ClientNavi.ziel());
                mc.player.connection.sendCommand("navi stopp");
            }
            case 1260 -> {
                check("Navi-Client: /navi stopp", !ClientNavi.aktiv(), "");
                LOG.info("[CCTEST] Navi-Client FERTIG");
                mc.stop();
            }
            case 2000 -> mc.stop();
            default -> {
            }
        }
    }

    private static void setze(String name, Object wert) throws Exception {
        Field f = karte.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(karte, wert);
    }

    @SuppressWarnings("unchecked")
    private static List<xaero.map.gui.dropdown.rightclick.RightClickOption> optionen() throws Exception {
        return (List<xaero.map.gui.dropdown.rightclick.RightClickOption>) karte.getClass().getMethod("getRightClickOptions").invoke(karte);
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), msg -> LOG.info("[CCTEST] {}", msg.getString()));
    }
}
