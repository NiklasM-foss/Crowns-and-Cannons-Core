package de.niklasmetzger.crownscore.client.ponder;

import de.niklasmetzger.crownscore.CrownsCore;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.foundation.PonderIndex;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

/**
 * Ponder-Szene fuer den Create-Boersenanschluss (W gedrueckt halten ueber dem Block). Texte stehen als Ponder-Schluessel
 * in de_de.json und en_us.json, der englische Text hier ist nur die Vorgabe. Nur laden, wenn Create da ist.
 */
public final class BoersePonder implements PonderPlugin {
    private BoersePonder() {}

    public static void register() {
        PonderIndex.addPlugin(new BoersePonder());
    }

    @Override
    public String getModId() {
        return CrownsCore.MODID;
    }

    @Override
    public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        helper.forComponents(new ResourceLocation(CrownsCore.MODID, "boersenanschluss_create"))
                .addStoryBoard("boersenanschluss", BoersePonder::szene);
    }

    static void szene(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("boersenanschluss", "Trading on the Exchange with your Create storage network");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(10);

        BlockPos truhe = util.grid().at(1, 1, 2), packager = util.grid().at(2, 1, 2), link = util.grid().at(2, 2, 2);
        BlockPos anschluss = util.grid().at(3, 2, 2), gehaeuse = util.grid().at(3, 1, 2);
        scene.world().showSection(util.select().position(truhe), Direction.DOWN);
        scene.idle(5);
        scene.world().showSection(util.select().position(packager), Direction.WEST);
        scene.idle(10);
        scene.overlay().showText(70).text("A Packager connects one of your inventories to the storage network")
                .pointAt(util.vector().blockSurface(packager, Direction.UP)).placeNearTarget().attachKeyFrame();
        scene.idle(80);
        scene.world().showSection(util.select().position(link), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(70).text("The Stock Link on top puts it into your logistics network")
                .pointAt(util.vector().centerOf(link)).placeNearTarget();
        scene.idle(80);

        scene.world().showSection(util.select().position(gehaeuse), Direction.DOWN);
        scene.idle(5);
        scene.world().showSection(util.select().position(anschluss), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showOutline(PonderPalette.GREEN, "link", util.select().position(link), 80);
        scene.overlay().showText(80).text("Place the Create Exchange Connector right next to a Stock Link that you placed yourself")
                .colored(PonderPalette.GREEN).pointAt(util.vector().centerOf(anschluss)).placeNearTarget().attachKeyFrame();
        scene.idle(90);

        scene.world().showSection(util.select().fromTo(1, 1, 4, 2, 2, 4), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(80).text("The exchange trades with the inventories of all your Packagers in this network")
                .pointAt(util.vector().blockSurface(util.grid().at(1, 1, 4), Direction.UP)).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.overlay().showText(90).text("Right-click the connector to open the exchange: sell from your stock, buy and deliver. Goods move directly, no packages needed")
                .pointAt(util.vector().blockSurface(anschluss, Direction.UP)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
    }
}
