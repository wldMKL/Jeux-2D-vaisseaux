package fr.tpjava.vaisseaux.shared;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Sérialisation binaire légère sur TCP (avec TCP_NODELAY) pour les échanges client-serveur.
 */
public final class NetworkProtocol {
    private NetworkProtocol() {}

    public static final byte PACKET_JOIN = 1;
    public static final byte PACKET_WELCOME = 2;
    public static final byte PACKET_INPUT = 3;
    public static final byte PACKET_SNAPSHOT = 4;

    public static byte[] encodeJoin(String playerName) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(64);
        DataOutputStream out = new DataOutputStream(baos);
        out.writeByte(PACKET_JOIN);
        out.writeUTF(playerName != null ? playerName : "Pilote");
        out.flush();
        return baos.toByteArray();
    }

    public static byte[] encodeWelcome(int playerId, float worldWidth, float worldHeight) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(16);
        DataOutputStream out = new DataOutputStream(baos);
        out.writeByte(PACKET_WELCOME);
        out.writeInt(playerId);
        out.writeFloat(worldWidth);
        out.writeFloat(worldHeight);
        out.flush();
        return baos.toByteArray();
    }

    public static byte[] encodeInput(PlayerInput input) throws IOException {
        return new byte[] { PACKET_INPUT, input.toMask() };
    }

    public static byte[] encodeSnapshot(WorldSnapshot snapshot) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(2048);
        DataOutputStream out = new DataOutputStream(baos);
        out.writeByte(PACKET_SNAPSHOT);
        out.writeLong(snapshot.tick);

        out.writeInt(snapshot.ships.size());
        for (ShipState s : snapshot.ships) {
            out.writeInt(s.id);
            out.writeUTF(s.name != null ? s.name : "Pilote");
            out.writeFloat(s.x);
            out.writeFloat(s.y);
            out.writeFloat(s.vx);
            out.writeFloat(s.vy);
            out.writeFloat(s.angle);
            out.writeBoolean(s.thrusting);
            out.writeBoolean(s.alive);
            out.writeInt(s.hp);
            out.writeInt(s.score);
            out.writeFloat(s.invulnerableTimer);
            out.writeFloat(s.teleportCooldown);
            out.writeInt(s.colorIndex);
        }

        out.writeInt(snapshot.rocks.size());
        for (RockState r : snapshot.rocks) {
            out.writeInt(r.id);
            out.writeFloat(r.x);
            out.writeFloat(r.y);
            out.writeFloat(r.vx);
            out.writeFloat(r.vy);
            out.writeFloat(r.angle);
            out.writeFloat(r.angularSpeed);
            out.writeFloat(r.radius);
            out.writeInt(r.sizeTier);
            out.writeInt(r.shapeSeed);
        }

        out.writeInt(snapshot.bullets.size());
        for (BulletState b : snapshot.bullets) {
            out.writeInt(b.id);
            out.writeInt(b.ownerId);
            out.writeFloat(b.x);
            out.writeFloat(b.y);
            out.writeFloat(b.vx);
            out.writeFloat(b.vy);
        }

        out.writeInt(snapshot.events.size());
        for (GameEvent e : snapshot.events) {
            out.writeByte(e.type);
            out.writeFloat(e.x);
            out.writeFloat(e.y);
            out.writeFloat(e.x2);
            out.writeFloat(e.y2);
            out.writeFloat(e.radius);
            out.writeInt(e.entityId);
        }

        out.flush();
        return baos.toByteArray();
    }

    public static WorldSnapshot readSnapshot(DataInputStream in) throws IOException {
        WorldSnapshot snapshot = new WorldSnapshot();
        snapshot.tick = in.readLong();

        int shipCount = in.readInt();
        for (int i = 0; i < shipCount; i++) {
            ShipState s = new ShipState();
            s.id = in.readInt();
            s.name = in.readUTF();
            s.x = in.readFloat();
            s.y = in.readFloat();
            s.vx = in.readFloat();
            s.vy = in.readFloat();
            s.angle = in.readFloat();
            s.thrusting = in.readBoolean();
            s.alive = in.readBoolean();
            s.hp = in.readInt();
            s.score = in.readInt();
            s.invulnerableTimer = in.readFloat();
            s.teleportCooldown = in.readFloat();
            s.colorIndex = in.readInt();
            snapshot.ships.add(s);
        }

        int rockCount = in.readInt();
        for (int i = 0; i < rockCount; i++) {
            RockState r = new RockState();
            r.id = in.readInt();
            r.x = in.readFloat();
            r.y = in.readFloat();
            r.vx = in.readFloat();
            r.vy = in.readFloat();
            r.angle = in.readFloat();
            r.angularSpeed = in.readFloat();
            r.radius = in.readFloat();
            r.sizeTier = in.readInt();
            r.shapeSeed = in.readInt();
            snapshot.rocks.add(r);
        }

        int bulletCount = in.readInt();
        for (int i = 0; i < bulletCount; i++) {
            BulletState b = new BulletState();
            b.id = in.readInt();
            b.ownerId = in.readInt();
            b.x = in.readFloat();
            b.y = in.readFloat();
            b.vx = in.readFloat();
            b.vy = in.readFloat();
            snapshot.bullets.add(b);
        }

        int eventCount = in.readInt();
        for (int i = 0; i < eventCount; i++) {
            GameEvent e = new GameEvent();
            e.type = in.readByte();
            e.x = in.readFloat();
            e.y = in.readFloat();
            e.x2 = in.readFloat();
            e.y2 = in.readFloat();
            e.radius = in.readFloat();
            e.entityId = in.readInt();
            snapshot.events.add(e);
        }

        return snapshot;
    }
}
