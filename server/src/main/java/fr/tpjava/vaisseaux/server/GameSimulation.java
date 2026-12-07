package fr.tpjava.vaisseaux.server;

import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;

import fr.tpjava.vaisseaux.shared.*;

import java.util.*;

/**
 * Simulation physique et logique autoritaire exécutée sur le serveur à 60 Hz.
 */
public class GameSimulation {
    private static class ShipEntity {
        final ShipState state = new ShipState();
        PlayerInput input = new PlayerInput();
        float fireCooldown;
    }

    private static class BulletEntity {
        final BulletState state = new BulletState();
        float ttl = GameConstants.BULLET_TTL;
    }

    private final Map<Integer, ShipEntity> ships = new LinkedHashMap<>();
    private final List<RockState> rocks = new ArrayList<>();
    private final List<BulletEntity> bullets = new ArrayList<>();
    private final List<GameEvent> pendingEvents = new ArrayList<>();

    private int nextEntityId = 1;
    private float rockSpawnTimer = 0f;
    private final List<PowerUpState> powerUps = new ArrayList<>();
    private float powerUpSpawnTimer = 0f;

    public GameSimulation() {
        for (int i = 0; i < GameConstants.INITIAL_ROCK_COUNT; i++) {
            spawnRockAtEdge(3);
        }
    }

    public synchronized int addPlayer(String name) {
        int id = nextEntityId++;
        ShipEntity entity = new ShipEntity();
        entity.state.id = id;
        entity.state.name = (name == null || name.isBlank()) ? ("Pilote-" + id) : name.trim();
        entity.state.colorIndex = (id - 1) % 6;
        spawnShipSafely(entity);
        ships.put(id, entity);
        return id;
    }

    public synchronized void removePlayer(int playerId) {
        ships.remove(playerId);
    }

    public synchronized boolean continueWithPurchasedLife(int playerId) {
        ShipEntity entity = ships.get(playerId);
        if (entity == null || entity.state.alive) {
            return false;
        }
        if (entity.state.score < GameConstants.CONTINUE_COST) {
            return false;
        }
        entity.state.score -= GameConstants.CONTINUE_COST;
        spawnShipSafely(entity);
        return true;
    }

    public synchronized void restartMatch() {
        rocks.clear();
        bullets.clear();
        powerUps.clear();
        pendingEvents.clear();
        rockSpawnTimer = 0f;
        powerUpSpawnTimer = 0f;
        for (int i = 0; i < GameConstants.INITIAL_ROCK_COUNT; i++) {
            spawnRockAtEdge(3);
        }
        for (ShipEntity entity : ships.values()) {
            entity.state.score = 0;
            entity.input = new PlayerInput();
            spawnShipSafely(entity);
        }
    }

    public synchronized void setInput(int playerId, PlayerInput input) {
        ShipEntity entity = ships.get(playerId);
        if (entity != null && input != null) {
            entity.input = input;
        }
    }

    synchronized void setShipPositionForTest(int playerId, float x, float y) {
        ShipEntity entity = ships.get(playerId);
        if (entity != null) {
            entity.state.x = x;
            entity.state.y = y;
            entity.state.invulnerableTimer = 0f;
        }
    }

    synchronized int addPowerUpForTest(int type, float x, float y) {
        PowerUpState powerUp = new PowerUpState();
        powerUp.id = nextEntityId++;
        powerUp.type = type;
        powerUp.x = x;
        powerUp.y = y;
        powerUp.ttl = GameConstants.POWERUP_TTL;
        powerUps.add(powerUp);
        return powerUp.id;
    }

    synchronized void setScoreForTest(int playerId, int score) {
        ShipEntity entity = ships.get(playerId);
        if (entity != null) {
            entity.state.score = score;
        }
    }

    synchronized void killShipForTest(int playerId) {
        ShipEntity entity = ships.get(playerId);
        if (entity != null) {
            entity.state.alive = false;
            entity.state.hp = 0;
            entity.state.respawnTimer = GameConstants.SHIP_RESPAWN_TIME;
        }
    }

    synchronized int addRockForTest(float x, float y, int tier) {
        RockState rock = new RockState();
        rock.id = nextEntityId++;
        rock.x = x;
        rock.y = y;
        rock.vx = 0f;
        rock.vy = 0f;
        rock.sizeTier = tier;
        rock.radius = radiusForTier(tier);
        rock.shapeSeed = 123;
        rocks.add(rock);
        return rock.id;
    }

    public synchronized void step(float dt) {
        updateShips(dt);
        updateRocks(dt);
        updateBullets(dt);
        handleCollisions();
        handleShipCollisions();
        updatePowerUps(dt);
        maintainRockPopulation(dt);
    }

    public synchronized WorldSnapshot createSnapshot(long tick) {
        WorldSnapshot snapshot = new WorldSnapshot();
        snapshot.tick = tick;

        for (ShipEntity entity : ships.values()) {
            snapshot.ships.add(entity.state.copy());
        }
        for (RockState r : rocks) {
            snapshot.rocks.add(r.copy());
        }
        for (PowerUpState p : powerUps) {
            snapshot.powerUps.add(p.copy());
        }
        for (BulletEntity b : bullets) {
            snapshot.bullets.add(b.state.copy());
        }

        snapshot.events.addAll(pendingEvents);
        pendingEvents.clear();
        return snapshot;
    }

    private void updateShips(float dt) {
        for (ShipEntity entity : ships.values()) {
            ShipState s = entity.state;
            if (!s.alive) {
                s.respawnTimer -= dt;
                if (s.respawnTimer <= 0f) {
                    spawnShipSafely(entity);
                }
                continue;
            }

            tickTimer(s, dt);
            if (entity.fireCooldown > 0f) {
                entity.fireCooldown = Math.max(0f, entity.fireCooldown - dt);
            }

            PlayerInput in = entity.input;

            // Rotation
            if (in.left) {
                s.angle += GameConstants.SHIP_ROTATION_SPEED * dt;
            }
            if (in.right) {
                s.angle -= GameConstants.SHIP_ROTATION_SPEED * dt;
            }
            s.angle = ((s.angle % 360f) + 360f) % 360f;

            // Propulsion
            s.thrusting = in.thrust;
            if (in.thrust) {
                float rad = s.angle * MathUtils.degreesToRadians;
                s.vx += MathUtils.cos(rad) * GameConstants.SHIP_THRUST * dt;
                s.vy += MathUtils.sin(rad) * GameConstants.SHIP_THRUST * dt;
            }

            // Légère dissipation + vitesse maximale
            float damping = (float) Math.exp(-GameConstants.SHIP_DAMPING * dt);
            s.vx *= damping;
            s.vy *= damping;

            float speed = Vector2.len(s.vx, s.vy);
            if (speed > GameConstants.SHIP_MAX_SPEED) {
                float scale = GameConstants.SHIP_MAX_SPEED / speed;
                s.vx *= scale;
                s.vy *= scale;
            }

            s.x = wrapX(s.x + s.vx * dt);
            s.y = wrapY(s.y + s.vy * dt);

            // Téléportation
            if (in.teleport && s.teleportCooldown <= 0f) {
                float oldX = s.x;
                float oldY = s.y;
                Vector2 safePos = findSafePosition(GameConstants.SHIP_RADIUS * 3f);
                s.x = safePos.x;
                s.y = safePos.y;
                s.vx *= 0.25f;
                s.vy *= 0.25f;
                s.teleportCooldown = GameConstants.TELEPORT_COOLDOWN;
                pendingEvents.add(new GameEvent(
                        GameEvent.TYPE_SHIP_TELEPORT,
                        oldX, oldY, s.x, s.y,
                        GameConstants.SHIP_RADIUS, s.id));
            }

            // Tir
            if (in.shoot && entity.fireCooldown <= 0f) {
                if (s.tripleTimer > 0f) {
                    spawnBullet(s, -14f);
                    spawnBullet(s, 0f);
                    spawnBullet(s, 14f);
                } else {
                    spawnBullet(s, 0f);
                }
                entity.fireCooldown = s.rapidTimer > 0f
                        ? GameConstants.FIRE_COOLDOWN_RAPID
                        : GameConstants.FIRE_COOLDOWN;
            }
        }
    }

    private static void tickTimer(ShipState s, float dt) {
        if (s.invulnerableTimer > 0f) {
            s.invulnerableTimer = Math.max(0f, s.invulnerableTimer - dt);
        }
        if (s.teleportCooldown > 0f) {
            s.teleportCooldown = Math.max(0f, s.teleportCooldown - dt);
        }
        if (s.shieldTimer > 0f) {
            s.shieldTimer = Math.max(0f, s.shieldTimer - dt);
        }
        if (s.tripleTimer > 0f) {
            s.tripleTimer = Math.max(0f, s.tripleTimer - dt);
        }
        if (s.rapidTimer > 0f) {
            s.rapidTimer = Math.max(0f, s.rapidTimer - dt);
        }
    }

    private void spawnBullet(ShipState ship, float angleOffsetDeg) {
        float rad = (ship.angle + angleOffsetDeg) * MathUtils.degreesToRadians;
        float cos = MathUtils.cos(rad);
        float sin = MathUtils.sin(rad);

        BulletEntity bullet = new BulletEntity();
        bullet.state.id = nextEntityId++;
        bullet.state.ownerId = ship.id;
        bullet.state.x = wrapX(ship.x + cos * (GameConstants.SHIP_RADIUS + 6f));
        bullet.state.y = wrapY(ship.y + sin * (GameConstants.SHIP_RADIUS + 6f));
        bullet.state.vx = ship.vx * 0.35f + cos * GameConstants.BULLET_SPEED;
        bullet.state.vy = ship.vy * 0.35f + sin * GameConstants.BULLET_SPEED;
        bullets.add(bullet);

        pendingEvents.add(new GameEvent(
                GameEvent.TYPE_SHOT,
                bullet.state.x, bullet.state.y, 0f, 0f,
                GameConstants.BULLET_RADIUS, ship.id));
    }

    private void updateRocks(float dt) {
        for (RockState r : rocks) {
            r.x = wrapX(r.x + r.vx * dt);
            r.y = wrapY(r.y + r.vy * dt);
            r.angle += r.angularSpeed * dt;
        }
    }

    private void updateBullets(float dt) {
        Iterator<BulletEntity> it = bullets.iterator();
        while (it.hasNext()) {
            BulletEntity b = it.next();
            b.ttl -= dt;
            if (b.ttl <= 0f) {
                it.remove();
                continue;
            }
            b.state.x = wrapX(b.state.x + b.state.vx * dt);
            b.state.y = wrapY(b.state.y + b.state.vy * dt);
        }
    }

    private void handleCollisions() {
        Set<RockState> rocksToRemove = new HashSet<>();
        List<RockState> rocksToAdd = new ArrayList<>();
        Set<BulletEntity> bulletsToRemove = new HashSet<>();

        for (BulletEntity b : bullets) {
            boolean hit = false;
            for (RockState r : rocks) {
                if (rocksToRemove.contains(r)) {
                    continue;
                }
                if (Physics.circlesOverlap(b.state.x, b.state.y, GameConstants.BULLET_RADIUS, r.x, r.y, r.radius)) {
                    hit = true;
                    rocksToRemove.add(r);
                    shatterRock(r, rocksToAdd);
                    ShipEntity owner = ships.get(b.state.ownerId);
                    if (owner != null) {
                        owner.state.score += (4 - r.sizeTier) * 25;
                    }
                    break;
                }
            }

            if (!hit) {
                for (ShipEntity target : ships.values()) {
                    if (!target.state.alive || target.state.id == b.state.ownerId) {
                        continue;
                    }
                    if (Physics.circlesOverlap(
                            b.state.x, b.state.y, GameConstants.BULLET_RADIUS,
                            target.state.x, target.state.y, GameConstants.SHIP_RADIUS)) {
                        hit = true;
                        damageShip(target, b.state.ownerId);
                        break;
                    }
                }
            }

            if (hit) {
                bulletsToRemove.add(b);
            }
        }

        for (ShipEntity entity : ships.values()) {
            ShipState s = entity.state;
            if (!s.alive) {
                continue;
            }

            for (RockState r : rocks) {
                if (rocksToRemove.contains(r)) {
                    continue;
                }
                float[] shipBody = { s.x, s.y, s.vx, s.vy, GameConstants.SHIP_MASS, GameConstants.SHIP_RADIUS };
                float[] rockBody = { r.x, r.y, r.vx, r.vy, r.sizeTier * 2.0f, r.radius };
                if (Physics.elasticCollision(shipBody, rockBody, 0.7f) >= 0f) {
                    rocksToRemove.add(r);
                    shatterRock(r, rocksToAdd);
                    applyBody(s, shipBody);
                    damageShip(entity, -1);
                    break;
                }
            }
        }

        bullets.removeAll(bulletsToRemove);
        rocks.removeAll(rocksToRemove);
        rocks.addAll(rocksToAdd);

        for (int i = 0; i < rocks.size(); i++) {
            RockState a = rocks.get(i);
            for (int j = i + 1; j < rocks.size(); j++) {
                RockState b = rocks.get(j);
                float[] bodyA = { a.x, a.y, a.vx, a.vy, a.sizeTier * 2.0f, a.radius };
                float[] bodyB = { b.x, b.y, b.vx, b.vy, b.sizeTier * 2.0f, b.radius };
                if (Physics.elasticCollision(bodyA, bodyB, 0.9f) >= 0f) {
                    applyBody(a, bodyA);
                    applyBody(b, bodyB);
                }
            }
        }
    }

    private void handleShipCollisions() {
        List<ShipEntity> shipList = new ArrayList<>(ships.values());
        for (int i = 0; i < shipList.size(); i++) {
            ShipEntity entityA = shipList.get(i);
            ShipState a = entityA.state;
            if (!a.alive) {
                continue;
            }
            for (int j = i + 1; j < shipList.size(); j++) {
                ShipEntity entityB = shipList.get(j);
                ShipState b = entityB.state;
                if (!b.alive) {
                    continue;
                }
                float[] bodyA = { a.x, a.y, a.vx, a.vy, GameConstants.SHIP_MASS, GameConstants.SHIP_RADIUS };
                float[] bodyB = { b.x, b.y, b.vx, b.vy, GameConstants.SHIP_MASS, GameConstants.SHIP_RADIUS };
                float impact = Physics.elasticCollision(bodyA, bodyB, GameConstants.SHIP_BOUNCE);
                if (impact >= 0f) {
                    applyBody(a, bodyA);
                    applyBody(b, bodyB);
                    if (impact >= GameConstants.SHIP_CRASH_SPEED) {
                        damageShip(entityA, b.id);
                        damageShip(entityB, a.id);
                    }
                }
            }
        }
    }

    private void updatePowerUps(float dt) {
        Iterator<PowerUpState> it = powerUps.iterator();
        while (it.hasNext()) {
            PowerUpState powerUp = it.next();
            powerUp.ttl -= dt;
            if (powerUp.ttl <= 0f) {
                it.remove();
                continue;
            }

            boolean collected = false;
            for (ShipEntity entity : ships.values()) {
                ShipState s = entity.state;
                if (!s.alive) {
                    continue;
                }
                if (Physics.circlesOverlap(
                        s.x, s.y, GameConstants.SHIP_RADIUS,
                        powerUp.x, powerUp.y, GameConstants.POWERUP_RADIUS)) {
                    applyPowerUp(s, powerUp);
                    pendingEvents.add(new GameEvent(
                            GameEvent.TYPE_POWERUP,
                            powerUp.x, powerUp.y, 0f, 0f,
                            GameConstants.POWERUP_RADIUS * 2f, s.id));
                    collected = true;
                    break;
                }
            }
            if (collected) {
                it.remove();
            }
        }

        if (powerUps.size() >= GameConstants.MAX_POWERUPS) {
            return;
        }
        powerUpSpawnTimer += dt;
        if (powerUpSpawnTimer >= GameConstants.POWERUP_SPAWN_INTERVAL) {
            powerUpSpawnTimer = 0f;
            spawnPowerUp();
        }
    }

    private void spawnPowerUp() {
        Vector2 pos = findSafePosition(GameConstants.POWERUP_RADIUS * 3f);
        PowerUpState powerUp = new PowerUpState();
        powerUp.id = nextEntityId++;
        powerUp.type = MathUtils.random(PowerUpState.TYPE_SHIELD, PowerUpState.TYPE_REPAIR);
        powerUp.x = pos.x;
        powerUp.y = pos.y;
        powerUp.ttl = GameConstants.POWERUP_TTL;
        powerUps.add(powerUp);
    }

    private static void applyPowerUp(ShipState ship, PowerUpState powerUp) {
        switch (powerUp.type) {
            case PowerUpState.TYPE_SHIELD -> ship.shieldTimer = GameConstants.POWERUP_DURATION;
            case PowerUpState.TYPE_TRIPLE -> ship.tripleTimer = GameConstants.POWERUP_DURATION;
            case PowerUpState.TYPE_RAPID -> ship.rapidTimer = GameConstants.POWERUP_DURATION;
            case PowerUpState.TYPE_REPAIR -> ship.hp = Math.min(GameConstants.SHIP_MAX_HP, ship.hp + 1);
            default -> {
            }
        }
    }

    private static void applyBody(ShipState s, float[] body) {
        s.x = wrapX(body[0]);
        s.y = wrapY(body[1]);
        s.vx = body[2];
        s.vy = body[3];
    }

    private static void applyBody(RockState r, float[] body) {
        r.x = wrapX(body[0]);
        r.y = wrapY(body[1]);
        r.vx = body[2];
        r.vy = body[3];
    }

    private void damageShip(ShipEntity target, int attackerId) {
        ShipState s = target.state;
        if (!s.alive || s.invulnerableTimer > 0f) {
            return;
        }
        if (s.shieldTimer > 0f) {
            pendingEvents.add(new GameEvent(
                    GameEvent.TYPE_SHIP_HIT,
                    s.x, s.y, 0f, 0f,
                    GameConstants.SHIP_RADIUS * 1.2f, s.id));
            return;
        }
        s.hp -= 1;
        s.invulnerableTimer = 1.2f;
        pendingEvents.add(new GameEvent(
                GameEvent.TYPE_SHIP_HIT,
                s.x, s.y, 0f, 0f,
                GameConstants.SHIP_RADIUS * 1.5f, s.id));

        if (s.hp <= 0) {
            s.alive = false;
            s.respawnTimer = GameConstants.SHIP_RESPAWN_TIME;
            if (attackerId > 0 && attackerId != s.id) {
                ShipEntity attacker = ships.get(attackerId);
                if (attacker != null) {
                    attacker.state.score += 150;
                }
            }
        }
    }

    private void shatterRock(RockState rock, List<RockState> rocksToAdd) {
        pendingEvents.add(new GameEvent(
                GameEvent.TYPE_ROCK_SHATTER,
                rock.x, rock.y, 0f, 0f,
                rock.radius, rock.id));

        if (rock.sizeTier > 1 && rocks.size() + rocksToAdd.size() < GameConstants.MAX_ROCK_COUNT) {
            int nextTier = rock.sizeTier - 1;
            float nextRadius = radiusForTier(nextTier);
            float baseAngle = MathUtils.atan2(rock.vy, rock.vx) * MathUtils.radiansToDegrees;
            for (int i = 0; i < 2; i++) {
                float spread = (i == 0 ? 45f : -45f) + MathUtils.random(-15f, 15f);
                float angleRad = (baseAngle + spread) * MathUtils.degreesToRadians;
                float speed = Vector2.len(rock.vx, rock.vy) * MathUtils.random(1.1f, 1.45f);
                speed = MathUtils.clamp(speed, 70f, 220f);

                RockState fragment = new RockState();
                fragment.id = nextEntityId++;
                fragment.sizeTier = nextTier;
                fragment.radius = nextRadius;
                fragment.x = wrapX(rock.x + MathUtils.cos(angleRad) * nextRadius * 0.6f);
                fragment.y = wrapY(rock.y + MathUtils.sin(angleRad) * nextRadius * 0.6f);
                fragment.vx = MathUtils.cos(angleRad) * speed;
                fragment.vy = MathUtils.sin(angleRad) * speed;
                fragment.angle = MathUtils.random(0f, 360f);
                fragment.angularSpeed = MathUtils.random(-110f, 110f);
                fragment.shapeSeed = MathUtils.random(1, 100000);
                rocksToAdd.add(fragment);
            }
        }
    }

    private void maintainRockPopulation(float dt) {
        if (rocks.size() >= GameConstants.INITIAL_ROCK_COUNT) {
            rockSpawnTimer = 0f;
            return;
        }
        rockSpawnTimer += dt;
        if (rockSpawnTimer >= GameConstants.ROCK_SPAWN_INTERVAL) {
            rockSpawnTimer = 0f;
            spawnRockAtEdge(MathUtils.randomBoolean(0.65f) ? 3 : 2);
        }
    }

    private void spawnRockAtEdge(int tier) {
        RockState rock = new RockState();
        rock.id = nextEntityId++;
        rock.sizeTier = tier;
        rock.radius = radiusForTier(tier);
        rock.shapeSeed = MathUtils.random(1, 100000);
        rock.angle = MathUtils.random(0f, 360f);
        rock.angularSpeed = MathUtils.random(-70f, 70f);

        int edge = MathUtils.random(3);
        switch (edge) {
            case 0 -> {
                rock.x = 0f;
                rock.y = MathUtils.random(0f, GameConstants.WORLD_HEIGHT);
            }
            case 1 -> {
                rock.x = GameConstants.WORLD_WIDTH;
                rock.y = MathUtils.random(0f, GameConstants.WORLD_HEIGHT);
            }
            case 2 -> {
                rock.x = MathUtils.random(0f, GameConstants.WORLD_WIDTH);
                rock.y = 0f;
            }
            default -> {
                rock.x = MathUtils.random(0f, GameConstants.WORLD_WIDTH);
                rock.y = GameConstants.WORLD_HEIGHT;
            }
        }

        float dirAngle = MathUtils.random(0f, 360f) * MathUtils.degreesToRadians;
        float speed = MathUtils.random(45f, 115f);
        rock.vx = MathUtils.cos(dirAngle) * speed;
        rock.vy = MathUtils.sin(dirAngle) * speed;
        rocks.add(rock);
    }

    private void spawnShipSafely(ShipEntity entity) {
        Vector2 pos = findSafePosition(GameConstants.SHIP_RADIUS * 4f);
        entity.state.x = pos.x;
        entity.state.y = pos.y;
        entity.state.vx = 0f;
        entity.state.vy = 0f;
        entity.state.angle = MathUtils.random(0f, 360f);
        entity.state.alive = true;
        entity.state.respawnTimer = 0f;
        entity.state.hp = GameConstants.SHIP_MAX_HP;
        entity.state.invulnerableTimer = GameConstants.SHIP_INVULN_TIME;
        entity.state.teleportCooldown = 0f;
        entity.state.shieldTimer = 0f;
        entity.state.tripleTimer = 0f;
        entity.state.rapidTimer = 0f;
        entity.fireCooldown = 0f;
    }

    private Vector2 findSafePosition(float clearance) {
        float bestX = GameConstants.WORLD_WIDTH * 0.5f;
        float bestY = GameConstants.WORLD_HEIGHT * 0.5f;
        float bestMinDist = -1f;

        for (int attempt = 0; attempt < 15; attempt++) {
            float cx = MathUtils.random(80f, GameConstants.WORLD_WIDTH - 80f);
            float cy = MathUtils.random(80f, GameConstants.WORLD_HEIGHT - 80f);
            float minDist = Float.MAX_VALUE;
            for (RockState r : rocks) {
                float d = (float) Math.sqrt(Physics.wrappedDst2(cx, cy, r.x, r.y)) - r.radius;
                if (d < minDist) {
                    minDist = d;
                }
            }
            if (minDist >= clearance) {
                return new Vector2(cx, cy);
            }
            if (minDist > bestMinDist) {
                bestMinDist = minDist;
                bestX = cx;
                bestY = cy;
            }
        }
        return new Vector2(bestX, bestY);
    }

    private static float radiusForTier(int tier) {
        return switch (tier) {
            case 3 -> GameConstants.ROCK_RADIUS_LARGE;
            case 2 -> GameConstants.ROCK_RADIUS_MEDIUM;
            default -> GameConstants.ROCK_RADIUS_SMALL;
        };
    }

    private static float wrapX(float x) {
        float w = GameConstants.WORLD_WIDTH;
        if (x < 0f)
            return x + w;
        if (x >= w)
            return x - w;
        return x;
    }

    private static float wrapY(float y) {
        float h = GameConstants.WORLD_HEIGHT;
        if (y < 0f)
            return y + h;
        if (y >= h)
            return y - h;
        return y;
    }
}
