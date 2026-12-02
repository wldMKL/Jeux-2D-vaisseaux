package fr.tpjava.vaisseaux.client;

import com.badlogic.gdx.Game;
import fr.tpjava.vaisseaux.server.GameServer;

/**
 * Application principale LibGDX.
 */
public class SpaceGame extends Game {
    private GameServer embeddedServer;

    @Override
    public void create() {
        setScreen(new MenuScreen(this, null));
    }

    public void setEmbeddedServer(GameServer server) {
        this.embeddedServer = server;
    }

    public void stopEmbeddedServer() {
        if (embeddedServer != null) {
            embeddedServer.stop();
            embeddedServer = null;
        }
    }

    @Override
    public void dispose() {
        if (screen != null) {
            screen.dispose();
        }
        stopEmbeddedServer();
    }
}
