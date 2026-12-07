package fr.tpjava.vaisseaux.client;

import fr.tpjava.vaisseaux.shared.*;

import java.io.*;
import java.net.Socket;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Client TCP asynchrone communiquant avec le GameServer.
 */
public class NetworkClient {
    private Socket socket;
    private DataOutputStream out;
    private Thread readerThread;

    private volatile boolean connected;
    private volatile int localPlayerId = -1;
    private volatile String errorMessage;

    private final AtomicReference<WorldSnapshot> latestSnapshot = new AtomicReference<>();
    private final ConcurrentLinkedQueue<GameEvent> eventQueue = new ConcurrentLinkedQueue<>();

    public void connect(String host, int port, String playerName) throws IOException {
        socket = new Socket(host, port);
        socket.setTcpNoDelay(true);
        out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
        connected = true;

        sendRaw(NetworkProtocol.encodeJoin(playerName));

        readerThread = new Thread(this::readLoop, "client-network-reader");
        readerThread.setDaemon(true);
        readerThread.start();
    }

    private void readLoop() {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream()))) {
            while (connected && !socket.isClosed()) {
                byte type = in.readByte();
                switch (type) {
                    case NetworkProtocol.PACKET_WELCOME -> {
                        localPlayerId = in.readInt();
                        in.readFloat(); // worldWidth
                        in.readFloat(); // worldHeight
                    }
                    case NetworkProtocol.PACKET_SNAPSHOT -> {
                        WorldSnapshot snapshot = NetworkProtocol.readSnapshot(in);
                        latestSnapshot.set(snapshot);
                        if (!snapshot.events.isEmpty()) {
                            eventQueue.addAll(snapshot.events);
                        }
                    }
                    default -> {
                        errorMessage = "Paquet inconnu reçu du serveur: " + type;
                        connected = false;
                    }
                }
            }
        } catch (IOException e) {
            if (connected) {
                errorMessage = "Connexion perdue: " + e.getMessage();
            }
        } finally {
            connected = false;
        }
    }

    public void sendInput(PlayerInput input) {
        sendPacket(NetworkProtocol.encodeInput(input));
    }

    public void sendContinue() {
        sendPacket(NetworkProtocol.encodeContinue());
    }

    public void sendRestart() {
        sendPacket(NetworkProtocol.encodeRestart());
    }

    private void sendPacket(byte[] payload) {
        if (!connected) {
            return;
        }
        try {
            sendRaw(payload);
        } catch (IOException e) {
            errorMessage = "Erreur d'envoi: " + e.getMessage();
            close();
        }
    }

    private synchronized void sendRaw(byte[] data) throws IOException {
        if (out == null || !connected) return;
        out.write(data);
        out.flush();
    }

    public WorldSnapshot getLatestSnapshot() {
        return latestSnapshot.get();
    }

    public GameEvent pollEvent() {
        return eventQueue.poll();
    }

    public int getLocalPlayerId() {
        return localPlayerId;
    }

    public boolean isConnected() {
        return connected;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void close() {
        connected = false;
        try {
            if (socket != null) {
                socket.close();
            }
        } catch (IOException ignored) {}
    }
}
