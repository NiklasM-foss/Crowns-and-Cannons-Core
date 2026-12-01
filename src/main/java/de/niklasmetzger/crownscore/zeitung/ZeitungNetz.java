package de.niklasmetzger.crownscore.zeitung;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.List;

/** Nachrichten der Zeitung: Fotos vom Client, Ausgaben und Bilder zum Client. */
public final class ZeitungNetz {
    /** Groesse eines Fotostuecks vom Client (Pakete zum Server duerfen hoechstens 32 KB haben). */
    public static final int TEIL = 30_000;

    private ZeitungNetz() {}

    /** Server -> Client: bitte jetzt ein Foto ohne Bedienelemente machen. */
    public record FotoAnfrage(long token, String anlass) {
        void write(FriendlyByteBuf b) {
            b.writeLong(token);
            b.writeUtf(anlass, 300);
        }

        static FotoAnfrage read(FriendlyByteBuf b) {
            return new FotoAnfrage(b.readLong(), b.readUtf(300));
        }
    }

    /** Client -> Server: Stueck eines Fotos (JPEG). token 0 = Reporter-Kamera, unterschrift nur im ersten Stueck. */
    public record FotoTeil(long token, int teil, int gesamt, byte[] daten, String unterschrift) {
        void write(FriendlyByteBuf b) {
            b.writeLong(token);
            b.writeVarInt(teil);
            b.writeVarInt(gesamt);
            b.writeByteArray(daten);
            b.writeUtf(unterschrift, 200);
        }

        static FotoTeil read(FriendlyByteBuf b) {
            return new FotoTeil(b.readLong(), b.readVarInt(), b.readVarInt(), b.readByteArray(TEIL + 100), b.readUtf(200));
        }
    }

    /** Client -> Server: Ausgabe nr lesen (0 = neueste). habe = Fotos, die der Client schon hat. */
    public record Anfrage(int nr, List<String> habe) {
        void write(FriendlyByteBuf b) {
            b.writeVarInt(nr);
            b.writeVarInt(habe.size());
            for (String s : habe) b.writeUtf(s, 32);
        }

        static Anfrage read(FriendlyByteBuf b) {
            int nr = b.readVarInt();
            int n = Math.min(b.readVarInt(), 200);
            List<String> l = new ArrayList<>();
            for (int i = 0; i < n; i++) l.add(b.readUtf(32));
            return new Anfrage(nr, l);
        }
    }

    /** Server -> Client: Inhalt einer Ausgabe als JSON (leer = gibt es nicht). oeffnen = gleich anzeigen (Befehl). */
    public record Inhalt(int nr, String json, boolean oeffnen) {
        void write(FriendlyByteBuf b) {
            b.writeVarInt(nr);
            b.writeUtf(json, 200_000);
            b.writeBoolean(oeffnen);
        }

        static Inhalt read(FriendlyByteBuf b) {
            return new Inhalt(b.readVarInt(), b.readUtf(200_000), b.readBoolean());
        }
    }

    /** Server -> Client: ein Foto (JPEG). */
    public record Bild(String id, byte[] jpg) {
        void write(FriendlyByteBuf b) {
            b.writeUtf(id, 32);
            b.writeByteArray(jpg);
        }

        static Bild read(FriendlyByteBuf b) {
            return new Bild(b.readUtf(32), b.readByteArray(900_000));
        }
    }

    public static void registrieren(SimpleChannel ch) {
        ch.messageBuilder(FotoAnfrage.class, 16, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(FotoAnfrage::write).decoder(FotoAnfrage::read)
                .consumerMainThread((msg, ctx) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> de.niklasmetzger.crownscore.client.ClientZeitung.fotoAnfrage(msg.token(), msg.anlass())))
                .add();
        ch.messageBuilder(FotoTeil.class, 17, NetworkDirection.PLAY_TO_SERVER)
                .encoder(FotoTeil::write).decoder(FotoTeil::read)
                .consumerMainThread((msg, ctx) -> {
                    ServerPlayer p = ctx.get().getSender();
                    if (p != null) ZeitungFotos.teil(p, msg);
                })
                .add();
        ch.messageBuilder(Anfrage.class, 18, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Anfrage::write).decoder(Anfrage::read)
                .consumerMainThread((msg, ctx) -> {
                    ServerPlayer p = ctx.get().getSender();
                    if (p != null) ZeitungService.anfrage(p, msg.nr(), msg.habe(), false);
                })
                .add();
        ch.messageBuilder(Inhalt.class, 19, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Inhalt::write).decoder(Inhalt::read)
                .consumerMainThread((msg, ctx) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> de.niklasmetzger.crownscore.client.ClientZeitung.inhalt(msg.nr(), msg.json(), msg.oeffnen())))
                .add();
        ch.messageBuilder(Bild.class, 20, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Bild::write).decoder(Bild::read)
                .consumerMainThread((msg, ctx) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> de.niklasmetzger.crownscore.client.ClientZeitung.bild(msg.id(), msg.jpg())))
                .add();
    }
}
