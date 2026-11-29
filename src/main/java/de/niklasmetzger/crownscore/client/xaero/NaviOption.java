package de.niklasmetzger.crownscore.client.xaero;

import de.niklasmetzger.crownscore.client.ClientMapFlags;
import de.niklasmetzger.crownscore.client.ClientNavi;
import de.niklasmetzger.crownscore.net.CcNetwork;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import xaero.map.gui.IRightClickableElement;
import xaero.map.gui.dropdown.rightclick.RightClickOption;

import java.util.ArrayList;

/** Eintraege "Navi hierher" und "Navi beenden" im Rechtsklick-Menue der World Map. */
public final class NaviOption extends RightClickOption {
    private final int x, z;
    private final boolean stopp;

    private NaviOption(String text, int index, IRightClickableElement target, int x, int z, boolean stopp) {
        super(text, index, target);
        this.x = x;
        this.z = z;
        this.stopp = stopp;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void anhaengen(ArrayList list, Object karte, int x, int z, ResourceKey<Level> dim) {
        if (list == null || dim != Level.OVERWORLD || !ClientMapFlags.serverHatStaedte()) return;
        list.add(new NaviOption("Navi hierher", list.size(), (IRightClickableElement) karte, x, z, false));
        if (ClientNavi.aktiv()) list.add(new NaviOption("Navi beenden", list.size(), (IRightClickableElement) karte, x, z, true));
    }

    @Override
    public void onAction(Screen screen) {
        // Die Karte bleibt offen: die Linie erscheint nach der Berechnung, die Meldungen stehen im Chat
        CcNetwork.CHANNEL.sendToServer(new CcNetwork.NaviAktion(stopp ? CcNetwork.NaviAktion.STOPP : CcNetwork.NaviAktion.ZIEL, x, z));
    }
}
