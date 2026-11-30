package de.niklasmetzger.crownscore.selftest;

import de.niklasmetzger.crownscore.client.MenueScreen;
import de.niklasmetzger.crownscore.help.CommandCatalog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.EditBox;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Client-Test des Crowns-Menues: nur mit -Dcrownscore.menue=1 (./gradlew runClient -PmenueTest). Prueft, dass ein Admin
 * jeden Befehl der Liste im Menue findet, fuellt Felder, holt Vorschlaege, fuehrt Befehle aus und fotografiert alles
 * (run/screenshots/menue_*.png).
 */
@Mod.EventBusSubscriber(modid = "crownscoretest", value = Dist.CLIENT)
public final class MenueShot {
    private static final Logger LOG = LoggerFactory.getLogger("CCTEST");
    private static int ticks = -1, pass, fail;

    private MenueShot() {}

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !"1".equals(System.getProperty("crownscore.menue"))) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        ticks++;
        try {
            schritt(mc);
        } catch (Throwable t) {
            LOG.error("[CCTEST] FAIL Menue-Client bei Tick {}: {}", ticks, t.toString(), t);
            fail++;
            ticks = 1990;
        }
    }

    private static void check(String name, boolean ok, String info) {
        if (ok) pass++;
        else fail++;
        LOG.info("[CCTEST] {} {} {}", ok ? "PASS" : "FAIL", name, ok ? "" : info);
    }

    private static Field feld(String name) throws Exception {
        Field f = MenueScreen.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static Object call(Object o, String name) throws Exception {
        Method m = MenueScreen.class.getDeclaredMethod(name);
        m.setAccessible(true);
        return m.invoke(o);
    }

    private static void waehle(Minecraft mc, String modul, String syntax) throws Exception {
        feld("modul").set(null, modul);
        feld("gewaehlt").set(null, syntax);
        feld("sSuche").set(null, "");
        mc.setScreen(new MenueScreen());
    }

    @SuppressWarnings("unchecked")
    private static Map<Integer, EditBox> felder(MenueScreen s) throws Exception {
        return (Map<Integer, EditBox>) feld("felder").get(s);
    }

    private static void schritt(Minecraft mc) throws Exception {
        switch (ticks) {
            case 20 -> {
                if (mc.player.isDeadOrDying()) mc.player.respawn();
            }
            case 40 -> {
                LOG.info("[CCTEST] START Menue-Client");
                mc.player.connection.sendCommand("cctest boersedemo");
            }
            case 120 -> waehle(mc, "nation", "");
            case 150 -> {
                MenueScreen s = (MenueScreen) mc.screen;
                List<?> befehle = (List<?>) feld("befehle").get(s);
                List<String> da = new ArrayList<>(), fehlt = new ArrayList<>();
                for (Object b : befehle) {
                    Method em = b.getClass().getDeclaredMethod("eintrag");
                    em.setAccessible(true);
                    da.add(((CommandCatalog.Entry) em.invoke(b)).syntax());
                }
                for (CommandCatalog.Entry e : CommandCatalog.entries()) {
                    if (!e.syntax().startsWith("/cccore menue") && !da.contains(e.syntax())) fehlt.add(e.syntax());
                }
                check("Menue: Admin sieht alle Befehle", fehlt.isEmpty(), befehle.size() + " da, fehlt: " + fehlt);
                shot("menue_nation.png");
            }
            case 160 -> {
                feld("sSuche").set(null, "kasse");
                feld("gewaehlt").set(null, "");
                mc.setScreen(new MenueScreen());
            }
            case 180 -> shot("menue_suche.png");
            case 190 -> waehle(mc, "nation", "/nation info [Land]");
            case 200 -> {
                MenueScreen s = (MenueScreen) mc.screen;
                EditBox e = felder(s).values().iterator().next();
                s.setFocused(e);
                e.setFocused(true);
                e.setValue("alpha");
            }
            case 240 -> {
                MenueScreen s = (MenueScreen) mc.screen;
                List<?> v = (List<?>) feld("vorschlaege").get(s);
                check("Menue: Vorschlaege fuer Land", !v.isEmpty(), "keine");
                shot("menue_vorschlag.png");
                if (!v.isEmpty()) {
                    Method m = MenueScreen.class.getDeclaredMethod("uebernehmen", String.class);
                    m.setAccessible(true);
                    m.invoke(s, v.get(0));
                }
                call(s, "ausfuehren");
            }
            case 290 -> {
                List<?> a = (List<?>) feld("AUSGABE").get(null);
                check("Menue: Antwort im Menue", a.size() >= 2, String.valueOf(a.size()));
                shot("menue_antwort.png");
            }
            case 300 -> {
                waehle(mc, "perms", "/cccore perms user <Spieler> permission set <Knoten> [true|false] [Dauer] [Dimension]");
            }
            case 320 -> {
                MenueScreen s = (MenueScreen) mc.screen;
                check("Menue: Rechte-Formular offen", feld("gewaehlt").get(null).toString().contains("permission set") && felder(s).size() == 4, felder(s).keySet().toString());
                shot("menue_formular.png");
                // Pflichtfeld leer -> Hinweis statt Befehl
                call(s, "ausfuehren");
                check("Menue: Pflichtfeld wird verlangt", feld("fehler").get(s).toString().contains("ausfüllen"), feld("fehler").get(s).toString());
            }
            case 330 -> waehle(mc, "nation", "/nation wahlmodus <KEINE|DIREKT|PARLAMENT> [Amtszeit]");
            case 350 -> shot("menue_wahl.png");
            case 360 -> {
                LOG.info("[CCTEST] Menue-Client FERTIG: {} bestanden, {} fehlgeschlagen", pass, fail);
                mc.stop();
            }
            case 2000 -> mc.stop();
            default -> {
            }
        }
    }

    private static void shot(String name) {
        Minecraft mc = Minecraft.getInstance();
        Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), msg -> LOG.info("[CCTEST] {}", msg.getString()));
    }
}
