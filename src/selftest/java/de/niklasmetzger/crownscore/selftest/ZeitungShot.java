package de.niklasmetzger.crownscore.selftest;

import de.niklasmetzger.crownscore.client.ClientZeitung;
import de.niklasmetzger.crownscore.client.FotoScreen;
import de.niklasmetzger.crownscore.client.ZeitungScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client-Test der Zeitung: nur mit -Dcrownscore.zeitung=1 (./gradlew runClient -PboerseTest -PzeitungTest). Verhandlung
 * eroeffnen (der Server fragt ein Foto an), Reporter-Kamera mit Bildunterschrift, Ausgabe erstellen und lesen.
 */
@Mod.EventBusSubscriber(modid = "crownscoretest", value = Dist.CLIENT)
public final class ZeitungShot {
    private static final Logger LOG = LoggerFactory.getLogger("CCTEST");
    private static int ticks = -1;

    private ZeitungShot() {}

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !"1".equals(System.getProperty("crownscore.zeitung"))) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        ticks++;
        try {
            switch (ticks) {
                case 20 -> {
                    if (mc.player.isDeadOrDying()) mc.player.respawn();
                }
                case 40 -> {
                    LOG.info("[CCTEST] START Zeitung-Client");
                    mc.player.connection.sendCommand("gamemode creative");
                    mc.player.connection.sendCommand("weather clear");
                    mc.player.connection.sendCommand("time set noon");
                    mc.player.connection.sendCommand("gericht eroeffnen Pressetest der Zeitung");
                }
                case 140 -> mc.player.connection.sendCommand("gericht schliessen");
                case 160 -> ClientZeitung.kamera();
                case 220 -> {
                    LOG.info("[CCTEST] {} Kamera-Vorschau offen", mc.screen instanceof FotoScreen ? "PASS" : "FAIL");
                    shot(mc, "zeitung_kamera.png");
                }
                case 230 -> {
                    if (mc.screen instanceof FotoScreen f) f.einreichen("Blick über das Land, aufgenommen mit der Reporter-Kamera");
                }
                case 260 -> mc.player.connection.sendCommand("zeitung erstellen");
                case 460 -> mc.player.connection.sendCommand("zeitung");
                case 540 -> {
                    LOG.info("[CCTEST] {} Zeitung offen", mc.screen instanceof ZeitungScreen ? "PASS" : "FAIL");
                    shot(mc, "zeitung_titel.png");
                }
                case 550 -> {
                    if (mc.screen != null) mc.screen.keyPressed(262, 0, 0);
                }
                case 570 -> shot(mc, "zeitung_seite2.png");
                case 580 -> {
                    if (mc.screen != null) mc.screen.keyPressed(262, 0, 0);
                }
                case 600 -> shot(mc, "zeitung_seite3.png");
                case 620 -> {
                    LOG.info("[CCTEST] Zeitung-Client FERTIG");
                    mc.stop();
                }
                case 3000 -> mc.stop();
                default -> {
                }
            }
        } catch (Throwable t) {
            LOG.error("[CCTEST] FAIL Zeitung-Client bei Tick {}: {}", ticks, t.toString(), t);
            ticks = 2990;
        }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), msg -> LOG.info("[CCTEST] {}", msg.getString()));
    }
}
