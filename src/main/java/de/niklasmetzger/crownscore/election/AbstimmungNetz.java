package de.niklasmetzger.crownscore.election;

import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;

/** Nachrichten fuer den Stimmzettel (alle Wahlen und Abstimmungen in einer Oberflaeche). */
public final class AbstimmungNetz {
    private AbstimmungNetz() {}

    /**
     * Eine Wahl oder Abstimmung. stimmen leer = Zwischenstand geheim (Geschworene). eigene = eigene Stimme, leer =
     * noch keine. darf = Spieler darf abstimmen, sonst steht in grund warum nicht. Beendete tragen das Ergebnis.
     */
    public record Eintrag(int id, String titel, String wo, long restMs, List<String> optionen, List<Integer> stimmen, String eigene,
                          boolean darf, String grund, boolean beendet, String ergebnis, boolean discord) {
        void write(FriendlyByteBuf b) {
            b.writeVarInt(id);
            b.writeUtf(titel, 256);
            b.writeUtf(wo, 128);
            b.writeVarLong(Math.max(0, restMs));
            b.writeVarInt(optionen.size());
            for (String o : optionen) b.writeUtf(o, 100);
            b.writeVarInt(stimmen.size());
            for (int s : stimmen) b.writeVarInt(s);
            b.writeUtf(eigene, 100);
            b.writeBoolean(darf);
            b.writeUtf(grund, 256);
            b.writeBoolean(beendet);
            b.writeUtf(ergebnis, 512);
            b.writeBoolean(discord);
        }

        static Eintrag read(FriendlyByteBuf b) {
            int id = b.readVarInt();
            String titel = b.readUtf(256), wo = b.readUtf(128);
            long rest = b.readVarLong();
            int n = Math.min(b.readVarInt(), 50);
            List<String> opt = new ArrayList<>();
            for (int i = 0; i < n; i++) opt.add(b.readUtf(100));
            int m = Math.min(b.readVarInt(), 50);
            List<Integer> st = new ArrayList<>();
            for (int i = 0; i < m; i++) st.add(b.readVarInt());
            return new Eintrag(id, titel, wo, rest, opt, st, b.readUtf(100), b.readBoolean(), b.readUtf(256), b.readBoolean(), b.readUtf(512),
                    b.readBoolean());
        }
    }

    public record Stand(boolean oeffnen, List<Eintrag> eintraege, String meldung) {
        public void write(FriendlyByteBuf b) {
            b.writeBoolean(oeffnen);
            b.writeVarInt(eintraege.size());
            for (Eintrag e : eintraege) e.write(b);
            b.writeUtf(meldung, 512);
        }

        public static Stand read(FriendlyByteBuf b) {
            boolean oe = b.readBoolean();
            int n = Math.min(b.readVarInt(), 200);
            List<Eintrag> l = new ArrayList<>();
            for (int i = 0; i < n; i++) l.add(Eintrag.read(b));
            return new Stand(oe, l, b.readUtf(512));
        }
    }

    /** Client -> Server: Stimme abgeben. id 0 = nur aktualisieren, option leer = schliessen (keine Live-Updates mehr). */
    public record Aktion(int id, String option) {
        public void write(FriendlyByteBuf b) {
            b.writeVarInt(id);
            b.writeUtf(option, 100);
        }

        public static Aktion read(FriendlyByteBuf b) {
            return new Aktion(b.readVarInt(), b.readUtf(100));
        }
    }
}
