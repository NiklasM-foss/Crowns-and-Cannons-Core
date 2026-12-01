package de.niklasmetzger.crownscore.config;

import net.minecraftforge.common.ForgeConfigSpec;

/** Client-Config (config/crownscore-client.toml), gilt nur fuer den eigenen Rechner. */
public final class CrownsClientConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue ZEITUNG_FOTOS;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.comment("Zeitung").push("zeitung");
        ZEITUNG_FOTOS = b.comment("Der Server darf bei Ereignissen (Verhandlung, Urteil, Stadtgruendung) und ab und zu unterwegs ein Foto",
                "fuer die Zeitung anfragen. Fotografiert wird nur das Spielbild ohne Bedienelemente, nie der Desktop.").define("autoFotos", true);
        b.pop();
        SPEC = b.build();
    }

    private CrownsClientConfig() {}
}
