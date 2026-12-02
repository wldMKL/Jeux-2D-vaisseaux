package fr.tpjava.vaisseaux.server;

import fr.tpjava.vaisseaux.shared.*;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

class GameSimulationTest {

    @Test
    void shipMovesWithThrustAndRotates() {
        GameSimulation sim = new GameSimulation();
        int id = sim.addPlayer("Alice");
        WorldSnapshot initial = sim.createSnapshot(0);
        ShipState before = initial.ships.get(0);
        float startAngle = before.angle;
        float startX = before.x;
        float startY = before.y;

        PlayerInput input = new PlayerInput();
        input.left = true;
        input.thrust = true;
        sim.setInput(id, input);

        for (int i = 0; i < 20; i++) {
            sim.step(1f / 60f);
        }

        WorldSnapshot after = sim.createSnapshot(20);
        ShipState ship = after.ships.get(0);
        assertNotEquals(startAngle, ship.angle, 0.01f);
        assertTrue(Math.hypot(ship.x - startX, ship.y - startY) > 1.0);
        assertTrue(ship.thrusting);
    }

    @Test
    void shipCanShootAndTeleport() {
        GameSimulation sim = new GameSimulation();
        int id = sim.addPlayer("Bob");
        WorldSnapshot beforeSnap = sim.createSnapshot(0);
        float startX = beforeSnap.ships.get(0).x;
        float startY = beforeSnap.ships.get(0).y;

        PlayerInput input = new PlayerInput();
        input.shoot = true;
        input.teleport = true;
        sim.setInput(id, input);
        sim.step(1f / 60f);

        WorldSnapshot snap = sim.createSnapshot(1);
        assertFalse(snap.bullets.isEmpty(), "Le tir doit creer un projectile");
        ShipState ship = snap.ships.get(0);
        assertTrue(ship.teleportCooldown > 0f, "La teleportation doit declencher son cooldown");
        assertTrue(Math.hypot(ship.x - startX, ship.y - startY) > 1.0);
        assertTrue(snap.events.stream().anyMatch(e -> e.type == GameEvent.TYPE_SHIP_TELEPORT));
    }

    @Test
    void shipCollisionWithRockShattersRock() {
        GameSimulation sim = new GameSimulation();
        int id = sim.addPlayer("Carol");
        int rockId = sim.addRockForTest(640f, 360f, 3);
        sim.setShipPositionForTest(id, 645f, 360f);

        sim.step(1f / 60f);

        WorldSnapshot snap = sim.createSnapshot(1);
        assertFalse(snap.rocks.stream().anyMatch(r -> r.id == rockId), "Le rocher touche doit etre detruit/eclate");
        assertTrue(snap.events.stream().anyMatch(e -> e.type == GameEvent.TYPE_ROCK_SHATTER && e.entityId == rockId),
                "Un evenement d'eclatement du rocher doit etre emis");
        assertEquals(GameConstants.SHIP_MAX_HP - 1, snap.ships.get(0).hp);
    }

    @Test
    void networkProtocolRoundTripSnapshot() throws IOException {
        GameSimulation sim = new GameSimulation();
        sim.addPlayer("Dave");
        sim.step(1f / 60f);
        WorldSnapshot original = sim.createSnapshot(42);

        byte[] encoded = NetworkProtocol.encodeSnapshot(original);
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(encoded));
        assertEquals(NetworkProtocol.PACKET_SNAPSHOT, in.readByte());

        WorldSnapshot decoded = NetworkProtocol.readSnapshot(in);
        assertEquals(42L, decoded.tick);
        assertEquals(original.ships.size(), decoded.ships.size());
        assertEquals(original.rocks.size(), decoded.rocks.size());
        assertEquals("Dave", decoded.ships.get(0).name);
    }
}
