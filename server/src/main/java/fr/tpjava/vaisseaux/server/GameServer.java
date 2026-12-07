package fr.tpjava.vaisseaux.server;

import fr.tpjava.vaisseaux.shared.*;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Serveur TCP multijoueur (boucle de simulation fixe à 60 Hz).
 * Peut être lancé en standalone via ServerMain ou embarqué depuis un client hôte.
 */
public class GameServer {
    private final int port;
    private final GameSimulation simulation = new GameSimulation();
    private final List<ClientSession> clients = new CopyOnWriteArrayList<>();

    private volatile boolean running;
    private ServerSocket serverSocket;
    private Thread acceptThread;
    private Thread tickThread;

    public GameServer(int port) {
        this.port = port;
    }

    public void start() throws IOException {
        if (running) return;
        serverSocket = new ServerSocket();
        serverSocket.setReuseAddress(true);
        serverSocket.bind(new InetSocketAddress(port));
        running = true;

        acceptThread = new Thread(this::acceptLoop, "server-accept");
        acceptThread.setDaemon(true);
        acceptThread.start();

        tickThread = new Thread(this::tickLoop, "server-tick");
        tickThread.setDaemon(true);
        tickThread.start();

        System.out.println("[Serveur] Démarré sur le port " + port);
    }

    public void stop() {
        running = false;
        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (IOException ignored) {}

        for (ClientSession session : clients) {
            session.close();
        }
        clients.clear();
        System.out.println("[Serveur] Arrêté.");
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket socket = serverSocket.accept();
                socket.setTcpNoDelay(true);
                ClientSession session = new ClientSession(socket);
                clients.add(session);
                Thread clientThread = new Thread(session, "client-handler-" + socket.getPort());
                clientThread.setDaemon(true);
                clientThread.start();
            } catch (IOException e) {
                if (running) {
                    System.err.println("[Serveur] Erreur accept: " + e.getMessage());
                }
            }
        }
    }

    private void tickLoop() {
        final double stepNs = 1_000_000_000.0 / GameConstants.TICK_RATE;
        final float fixedDt = 1f / GameConstants.TICK_RATE;
        long previousTime = System.nanoTime();
        double accumulator = 0.0;
        long tick = 0;

        while (running) {
            long now = System.nanoTime();
            accumulator += (now - previousTime);
            previousTime = now;

            boolean stepped = false;
            while (accumulator >= stepNs) {
                simulation.step(fixedDt);
                tick++;
                accumulator -= stepNs;
                stepped = true;
            }

            if (stepped && !clients.isEmpty()) {
                WorldSnapshot snapshot = simulation.createSnapshot(tick);
                try {
                    byte[] payload = NetworkProtocol.encodeSnapshot(snapshot);
                    for (ClientSession session : clients) {
                        if (session.joined) {
                            session.send(payload);
                        }
                    }
                } catch (IOException e) {
                    System.err.println("[Serveur] Erreur encodage snapshot: " + e.getMessage());
                }
            }

            try {
                Thread.sleep(4);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    private class ClientSession implements Runnable {
        private final Socket socket;
        private final DataOutputStream out;
        private int playerId = -1;
        volatile boolean joined = false;

        ClientSession(Socket socket) throws IOException {
            this.socket = socket;
            this.out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
        }

        @Override
        public void run() {
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream()))) {
                while (running && !socket.isClosed()) {
                    byte type = in.readByte();
                    switch (type) {
                        case NetworkProtocol.PACKET_JOIN -> {
                            String name = in.readUTF();
                            playerId = simulation.addPlayer(name);
                            joined = true;
                            send(NetworkProtocol.encodeWelcome(
                                    playerId,
                                    GameConstants.WORLD_WIDTH,
                                    GameConstants.WORLD_HEIGHT
                            ));
                            System.out.println("[Serveur] Joueur connecté: " + name + " (id=" + playerId + ")");
                        }
                        case NetworkProtocol.PACKET_INPUT -> {
                            byte mask = in.readByte();
                            if (playerId > 0) {
                                simulation.setInput(playerId, PlayerInput.fromMask(mask));
                            }
                        }
                        case NetworkProtocol.PACKET_CONTINUE -> {
                            if (playerId > 0) {
                                simulation.continueWithPurchasedLife(playerId);
                            }
                        }
                        case NetworkProtocol.PACKET_RESTART -> {
                            if (playerId > 0) {
                                simulation.restartMatch();
                            }
                        }
                        default -> {
                            // Paquet inconnu ignoré
                        }
                    }
                }
            } catch (IOException ignored) {
                // Déconnexion normale du client
            } finally {
                close();
                clients.remove(this);
                if (playerId > 0) {
                    simulation.removePlayer(playerId);
                    System.out.println("[Serveur] Joueur déconnecté (id=" + playerId + ")");
                }
            }
        }

        synchronized void send(byte[] payload) {
            try {
                out.write(payload);
                out.flush();
            } catch (IOException e) {
                close();
            }
        }

        void close() {
            joined = false;
            try {
                socket.close();
            } catch (IOException ignored) {}
        }
    }
}
