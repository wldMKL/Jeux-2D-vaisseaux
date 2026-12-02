package fr.tpjava.vaisseaux.desktop;

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import fr.tpjava.vaisseaux.client.SpaceGame;
import fr.tpjava.vaisseaux.shared.GameConstants;

/**
 * Lanceur Desktop LWJGL3 du client.
 */
public class Lwjgl3Launcher {
    public static void main(String[] args) {
        Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
        config.setTitle("Projet 7 - Jeu de Vaisseaux Spatiaux (LibGDX)");
        config.setWindowedMode((int) GameConstants.WORLD_WIDTH, (int) GameConstants.WORLD_HEIGHT);
        config.useVsync(true);
        config.setForegroundFPS(60);
        new Lwjgl3Application(new SpaceGame(), config);
    }
}
