package fr.tpjava.vaisseaux.server;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.backends.headless.HeadlessApplication;
import com.badlogic.gdx.backends.headless.HeadlessApplicationConfiguration;
import fr.tpjava.vaisseaux.shared.GameConstants;

import java.io.IOException;

/**
 * Point d'entrée autonome du serveur dédié (mode headless LibGDX).
 */
public class ServerMain extends ApplicationAdapter {
    private final int port;
    private GameServer gameServer;

    public ServerMain(int port) {
        this.port = port;
    }

    @Override
    public void create() {
        gameServer = new GameServer(port);
        try {
            gameServer.start();
        } catch (IOException e) {
            System.err.println("Impossible de démarrer le serveur sur le port " + port + " : " + e.getMessage());
            System.exit(1);
        }
    }

    @Override
    public void dispose() {
        if (gameServer != null) {
            gameServer.stop();
        }
    }

    public static void main(String[] args) {
        int port = GameConstants.DEFAULT_PORT;
        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0]);
            } catch (NumberFormatException ignored) {}
        }
        HeadlessApplicationConfiguration config = new HeadlessApplicationConfiguration();
        new HeadlessApplication(new ServerMain(port), config);
    }
}
