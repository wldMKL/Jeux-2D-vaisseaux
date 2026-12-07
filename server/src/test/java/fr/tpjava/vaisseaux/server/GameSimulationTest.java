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
        assertEquals(original.powerUps.size(), decoded.powerUps.size());
        assertEquals(original.ships.get(0).shieldTimer, decoded.ships.get(0).shieldTimer, 0.001f);
    }

    @Test
    void collectingRepairPowerUpHealsShip() {
        GameSimulation sim = new GameSimulation();
        int id = sim.addPlayer("Eve");
        sim.setShipPositionForTest(id, 400f, 400f);
        int rockId = sim.addRockForTest(400f, 400f, 1);
        sim.step(1f / 60f);

        WorldSnapshot afterHit = sim.createSnapshot(1);
        assertEquals(GameConstants.SHIP_MAX_HP - 1, afterHit.ships.get(0).hp);
        assertFalse(afterHit.rocks.stream().anyMatch(r -> r.id == rockId));

        float x = afterHit.ships.get(0).x;
        float y = afterHit.ships.get(0).y;
        sim.addPowerUpForTest(PowerUpState.TYPE_REPAIR, x, y);
        sim.setShipPositionForTest(id, x, y);
        sim.step(1f / 60f);

        WorldSnapshot afterHeal = sim.createSnapshot(2);
        assertEquals(GameConstants.SHIP_MAX_HP, afterHeal.ships.get(0).hp);
        assertTrue(afterHeal.powerUps.isEmpty());
        assertTrue(afterHeal.events.stream().anyMatch(e -> e.type == GameEvent.TYPE_POWERUP));
    }

    @Test
    void shieldPowerUpBlocksDamage() {
        GameSimulation sim = new GameSimulation();
        int id = sim.addPlayer("Fay");
        sim.setShipPositionForTest(id, 300f, 300f);
        sim.addPowerUpForTest(PowerUpState.TYPE_SHIELD, 300f, 300f);
        sim.step(1f / 60f);

        WorldSnapshot withShield = sim.createSnapshot(1);
        assertTrue(withShield.ships.get(0).shieldTimer > 0f);

        float x = withShield.ships.get(0).x;
        float y = withShield.ships.get(0).y;
        int rockId = sim.addRockForTest(x, y, 1);
        sim.setShipPositionForTest(id, x, y);
        sim.step(1f / 60f);

        WorldSnapshot snap = sim.createSnapshot(2);
        assertEquals(GameConstants.SHIP_MAX_HP, snap.ships.get(0).hp);
        assertFalse(snap.rocks.stream().anyMatch(r -> r.id == rockId));
    }

    @Test
    void continueRequiresScoreAndRestoresLife() {
        GameSimulation sim = new GameSimulation();
        int id = sim.addPlayer("Guy");
        sim.killShipForTest(id);
        sim.setScoreForTest(id, GameConstants.CONTINUE_COST - 1);
        assertFalse(sim.continueWithPurchasedLife(id));
        assertFalse(sim.createSnapshot(0).ships.get(0).alive);

        sim.setScoreForTest(id, GameConstants.CONTINUE_COST + 300);
        assertTrue(sim.continueWithPurchasedLife(id));
        WorldSnapshot snap = sim.createSnapshot(1);
        assertTrue(snap.ships.get(0).alive);
        assertEquals(300, snap.ships.get(0).score);
        assertEquals(GameConstants.SHIP_MAX_HP, snap.ships.get(0).hp);
    }

    @Test
    void restartMatchResetsScoresAndRespawns() {
        GameSimulation sim = new GameSimulation();
        int id = sim.addPlayer("Helene");
        sim.setScoreForTest(id, 2500);
        sim.killShipForTest(id);
        sim.restartMatch();
        WorldSnapshot snap = sim.createSnapshot(0);
        assertTrue(snap.ships.get(0).alive);
        assertEquals(0, snap.ships.get(0).score);
        assertEquals(GameConstants.SHIP_MAX_HP, snap.ships.get(0).hp);
    }
}
