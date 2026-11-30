package de.niklasmetzger.crownscore.gericht;

import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;

/** Nachrichten zwischen Richterpult-Oberflaeche und Server. */
public final class GerichtNetz {
    private GerichtNetz() {}

    /**
     * Ein Teilnehmer: schluessel "d:<Discord-ID>" (auf der Buehne) oder "p:<UUID>" (nur Wortmeldung im Spiel).
     * ign leer = nicht verknuepft, discord leer = nicht auf der Buehne.
     */
    public record Eintrag(String schluessel, String ign, String discord, boolean sprecher, boolean meldung) {
        void write(FriendlyByteBuf b) {
            b.writeUtf(schluessel, 64);
            b.writeUtf(ign, 64);
            b.writeUtf(discord, 64);
            b.writeBoolean(sprecher);
            b.writeBoolean(meldung);
        }

        static Eintrag read(FriendlyByteBuf b) {
            return new Eintrag(b.readUtf(64), b.readUtf(64), b.readUtf(64), b.readBoolean(), b.readBoolean());
        }
    }

    /** Stand fuer die Oberflaeche. oeffnen = Oberflaeche aufmachen, sonst nur aktualisieren, falls offen. */
    public record Stand(boolean oeffnen, boolean offen, String titel, String vorsitz, boolean richter, boolean discord,
                        List<Eintrag> eintraege, String meldung) {
        public void write(FriendlyByteBuf b) {
            b.writeBoolean(oeffnen);
            b.writeBoolean(offen);
            b.writeUtf(titel, 256);
            b.writeUtf(vorsitz, 64);
            b.writeBoolean(richter);
            b.writeBoolean(discord);
            b.writeVarInt(eintraege.size());
            for (Eintrag e : eintraege) e.write(b);
            b.writeUtf(meldung, 512);
        }

        public static Stand read(FriendlyByteBuf b) {
            boolean oeffnen = b.readBoolean(), offen = b.readBoolean();
            String titel = b.readUtf(256), vorsitz = b.readUtf(64);
            boolean richter = b.readBoolean(), discord = b.readBoolean();
            int n = Math.min(b.readVarInt(), 500);
            List<Eintrag> l = new ArrayList<>();
            for (int i = 0; i < n; i++) l.add(Eintrag.read(b));
            return new Stand(oeffnen, offen, titel, vorsitz, richter, discord, l, b.readUtf(512));
        }
    }

    /** Handlung am Richterpult. text = Titel (Eroeffnen) oder Schluessel des Teilnehmers (Wort/Entziehen). */
    public record Aktion(int art, String text) {
        public static final int AKTUALISIEREN = 0, EROEFFNEN = 1, SCHLIESSEN = 2, WORT = 3, ENTZIEHEN = 4, ALLE_ENTZIEHEN = 5, ABLEHNEN = 6;

        public void write(FriendlyByteBuf b) {
            b.writeVarInt(art);
            b.writeUtf(text, 256);
        }

        public static Aktion read(FriendlyByteBuf b) {
            return new Aktion(b.readVarInt(), b.readUtf(256));
        }
    }
}
