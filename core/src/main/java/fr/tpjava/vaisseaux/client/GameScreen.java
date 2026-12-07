package fr.tpjava.vaisseaux.client;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;
import fr.tpjava.vaisseaux.shared.*;

import java.util.Random;

/**
 * Écran de jeu principal : capture les contrôles, affiche les vaisseaux, tirs,
 * rochers et effets.
 */
public class GameScreen extends ScreenAdapter {
    private static final Color[] SHIP_COLORS = {
            Color.CYAN,
            Color.LIME,
            Color.GOLD,
            Color.MAGENTA,
            Color.CORAL,
            new Color(0.65f, 0.55f, 1f, 1f)
    };
    private static final Color VERMILLON = new Color(0.82f, 0.50f, 0.48f, 1f);

    private final SpaceGame game;
    private final NetworkClient client;
    private final FitViewport viewport = new FitViewport(GameConstants.WORLD_WIDTH, GameConstants.WORLD_HEIGHT);
    private final ParticleEffectSystem particles = new ParticleEffectSystem();

    private ShapeRenderer shapeRenderer;
    private SpriteBatch spriteBatch;
    private BitmapFont font;
    private BitmapFont gameOverFont;
    private BitmapFont timerFont;
    private final GlyphLayout layout = new GlyphLayout();
    private final Rectangle continueRect = new Rectangle();
    private final Rectangle restartRect = new Rectangle();
    private final Vector2 touch = new Vector2();

    private final float[][] stars = new float[110][3]; // x, y, brightness
    private float elapsed;

    public GameScreen(SpaceGame game, NetworkClient client) {
        this.game = game;
        this.client = client;

        Random rng = new Random(42L);
        for (int i = 0; i < stars.length; i++) {
            stars[i][0] = rng.nextFloat() * GameConstants.WORLD_WIDTH;
            stars[i][1] = rng.nextFloat() * GameConstants.WORLD_HEIGHT;
            stars[i][2] = 0.25f + rng.nextFloat() * 0.75f;
        }
    }

    @Override
    public void show() {
        shapeRenderer = new ShapeRenderer();
        spriteBatch = new SpriteBatch();
        font = new BitmapFont();
        font.getData().setScale(1.1f);
        gameOverFont = new BitmapFont();
        gameOverFont.getData().setScale(3.2f);
        timerFont = new BitmapFont();
        timerFont.getData().setScale(2.2f);
        Gdx.input.setInputProcessor(null);
    }

    @Override
    public void render(float delta) {
        elapsed += delta;

        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            disconnectAndReturn("Partie quittee.");
            return;
        }
        if (!client.isConnected()) {
            disconnectAndReturn(client.getErrorMessage() != null ? client.getErrorMessage() : "Deconnecte du serveur.");
            return;
        }

        sendLocalInput();

        WorldSnapshot snapshot = client.getLatestSnapshot();

        GameEvent event;
        while ((event = client.pollEvent()) != null) {
            particles.trigger(event);
        }
        if (snapshot != null) {
            for (ShipState s : snapshot.ships) {
                if (s.alive && s.thrusting)
                    particles.emitTrail(s.x, s.y, s.angle);
            }
        }
        particles.update(delta);

        ScreenUtils.clear(0.02f, 0.03f, 0.07f, 1f);
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        viewport.apply();

        applyCamera(particles.getShake()); // tremblement
        drawStarfield();

        if (snapshot != null) {
            drawRocks(snapshot);
            drawPowerUps(snapshot);
            drawBullets(snapshot);
            drawShips(snapshot);
            particles.render(shapeRenderer);
            drawShipNames(snapshot);

            applyCamera(0f); // HUD stable
            drawLocalBars(snapshot);
            drawHud(snapshot);
            ShipState localShip = findLocalShip(snapshot);
            if (localShip != null && !localShip.alive) {
                layoutGameOverButtons();
                handleGameOverInput(localShip);
                drawGameOver(localShip);
            }
        } else {
            applyCamera(0f);
            spriteBatch.begin();
            font.setColor(Color.LIGHT_GRAY);
            font.draw(spriteBatch, "Connexion au serveur...", 520f, 360f);
            spriteBatch.end();
        }
    }

    private void applyCamera(float shake) {
        OrthographicCamera cam = (OrthographicCamera) viewport.getCamera();
        cam.position.set(
                GameConstants.WORLD_WIDTH / 2f + MathUtils.random(-shake, shake),
                GameConstants.WORLD_HEIGHT / 2f + MathUtils.random(-shake, shake), 0f);
        cam.update();
        shapeRenderer.setProjectionMatrix(cam.combined);
        spriteBatch.setProjectionMatrix(cam.combined);
    }

    private Color colorOf(int idx) {
        return SHIP_COLORS[Math.abs(idx) % SHIP_COLORS.length];
    }

    private Color ownerColor(WorldSnapshot snap, int ownerId) {
        for (ShipState s : snap.ships)
            if (s.id == ownerId)
                return colorOf(s.colorIndex);
        return Color.YELLOW;
    }

    private void drawLocalBars(WorldSnapshot snapshot) {
        ShipState me = findLocalShip(snapshot);
        if (me == null)
            return;

        float top = GameConstants.WORLD_HEIGHT;
        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);
        for (int i = 0; i < GameConstants.SHIP_MAX_HP; i++) {
            if (i < me.hp)
                shapeRenderer.setColor(1f, 0.3f, 0.4f, 1f);
            else
                shapeRenderer.setColor(0.2f, 0.2f, 0.25f, 1f);
            shapeRenderer.rect(18f + i * 34f, top - 52f, 28f, 12f);
        }
        float ready = 1f - MathUtils.clamp(me.teleportCooldown / GameConstants.TELEPORT_COOLDOWN, 0f, 1f);
        shapeRenderer.setColor(0.15f, 0.2f, 0.3f, 1f);
        shapeRenderer.rect(18f, top - 72f, 102f, 8f);
        shapeRenderer.setColor(ready >= 1f ? Color.CYAN : Color.SKY);
        shapeRenderer.rect(18f, top - 72f, 102f * ready, 8f);
        shapeRenderer.end();
    }

    private ShipState findLocalShip(WorldSnapshot snapshot) {
        int localId = client.getLocalPlayerId();
        for (ShipState s : snapshot.ships) {
            if (s.id == localId)
                return s;
        }
        return null;
    }

    private void sendLocalInput() {
        PlayerInput input = new PlayerInput();
        input.left = Gdx.input.isKeyPressed(Input.Keys.A) || Gdx.input.isKeyPressed(Input.Keys.Q)
                || Gdx.input.isKeyPressed(Input.Keys.LEFT);
        input.right = Gdx.input.isKeyPressed(Input.Keys.D) || Gdx.input.isKeyPressed(Input.Keys.RIGHT);
        input.thrust = Gdx.input.isKeyPressed(Input.Keys.W) || Gdx.input.isKeyPressed(Input.Keys.Z)
                || Gdx.input.isKeyPressed(Input.Keys.UP);
        input.shoot = Gdx.input.isKeyPressed(Input.Keys.SPACE);
        input.teleport = Gdx.input.isKeyJustPressed(Input.Keys.T)
                || Gdx.input.isKeyJustPressed(Input.Keys.SHIFT_LEFT)
                || Gdx.input.isKeyJustPressed(Input.Keys.SHIFT_RIGHT);
        client.sendInput(input);
    }

    private void drawStarfield() {
        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);
        for (float[] star : stars) {
            float twinkle = star[2] * (0.75f + 0.25f * MathUtils.sin(elapsed * 2f + star[0]));
            shapeRenderer.setColor(twinkle, twinkle, Math.min(1f, twinkle + 0.15f), 1f);
            shapeRenderer.circle(star[0], star[1], 1.4f);
        }
        shapeRenderer.end();
    }

    private void drawRocks(WorldSnapshot snapshot) {
        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);
        for (RockState r : snapshot.rocks) {
            float[] pts = rockVertices(r);
            float shade = 0.78f + hash01(r.shapeSeed, 21) * 0.18f;
            float red = 0.42f * shade + hash01(r.shapeSeed, 22) * 0.12f;
            float green = 0.36f * shade + hash01(r.shapeSeed, 23) * 0.08f;
            float blue = 0.32f * shade;

            shapeRenderer.setColor(red * 0.55f, green * 0.52f, blue * 0.48f, 1f);
            fillFan(r.x, r.y, pts);

            float[] inner = scaledPolygon(pts, r.x, r.y, 0.62f);
            shapeRenderer.setColor(red * 0.78f, green * 0.74f, blue * 0.66f, 1f);
            fillFan(r.x, r.y, inner);

            int craters = 2 + (int) (hash01(r.shapeSeed, 30) * 3f);
            for (int c = 0; c < craters; c++) {
                float ca = (hash01(r.shapeSeed, 40 + c) * 360f + r.angle) * MathUtils.degreesToRadians;
                float cd = r.radius * (0.18f + hash01(r.shapeSeed, 50 + c) * 0.38f);
                float cr = r.radius * (0.10f + hash01(r.shapeSeed, 60 + c) * 0.14f);
                float cx = r.x + MathUtils.cos(ca) * cd;
                float cy = r.y + MathUtils.sin(ca) * cd;
                shapeRenderer.setColor(red * 0.32f, green * 0.30f, blue * 0.28f, 1f);
                shapeRenderer.circle(cx, cy, cr, 10);
                shapeRenderer.setColor(red * 0.48f, green * 0.45f, blue * 0.40f, 1f);
                shapeRenderer.circle(cx - cr * 0.25f, cy + cr * 0.22f, cr * 0.45f, 8);
            }
        }
        shapeRenderer.end();

        shapeRenderer.begin(ShapeRenderer.ShapeType.Line);
        for (RockState r : snapshot.rocks) {
            float shade = 0.85f + hash01(r.shapeSeed, 21) * 0.12f;
            shapeRenderer.setColor(0.82f * shade, 0.74f * shade, 0.62f * shade, 1f);
            shapeRenderer.polygon(rockVertices(r));
        }
        shapeRenderer.end();
    }

    private float[] rockVertices(RockState r) {
        int vertices = switch (r.sizeTier) {
            case 3 -> 13;
            case 2 -> 11;
            default -> 8;
        };
        float[] pts = new float[vertices * 2];
        for (int i = 0; i < vertices; i++) {
            float jitter = (hash01(r.shapeSeed, i) - 0.5f) * 18f;
            float a = (i * (360f / vertices) + r.angle + jitter) * MathUtils.degreesToRadians;
            float radialScale = 0.68f + hash01(r.shapeSeed, 80 + i) * 0.46f;
            float rad = r.radius * radialScale;
            pts[i * 2] = r.x + MathUtils.cos(a) * rad;
            pts[i * 2 + 1] = r.y + MathUtils.sin(a) * rad;
        }
        return pts;
    }

    private void drawBullets(WorldSnapshot snapshot) {
        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);
        for (BulletState b : snapshot.bullets) {
            Color c = ownerColor(snapshot, b.ownerId);
            shapeRenderer.setColor(c.r, c.g, c.b, 0.18f);
            shapeRenderer.circle(b.x, b.y, GameConstants.BULLET_RADIUS * 3.2f, 14);
            shapeRenderer.setColor(c.r, c.g, c.b, 0.8f);
            shapeRenderer.rectLine(b.x, b.y, b.x - b.vx * 0.03f, b.y - b.vy * 0.03f, 3f);
            shapeRenderer.setColor(Color.WHITE);
            shapeRenderer.circle(b.x, b.y, GameConstants.BULLET_RADIUS, 10);
        }
        shapeRenderer.end();
    }

    private void drawShips(WorldSnapshot snapshot) {
        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);
        for (ShipState s : snapshot.ships) {
            if (!shouldDrawShip(s)) {
                continue;
            }
            Color color = colorOf(s.colorIndex);
            float cos = MathUtils.cosDeg(s.angle);
            float sin = MathUtils.sinDeg(s.angle);

            if (s.thrusting) {
                drawRocketFlame(s.x, s.y, cos, sin);
            }

            float[] hull = rocketHull(s.x, s.y, cos, sin);
            shapeRenderer.setColor(color.r * 0.22f, color.g * 0.22f, color.b * 0.28f, 1f);
            fillFan(s.x, s.y, hull);

            float[] body = rocketBody(s.x, s.y, cos, sin);
            shapeRenderer.setColor(color.r * 0.85f, color.g * 0.85f, color.b * 0.9f, 1f);
            fillFan(s.x, s.y, body);

            float[] leftWing = rocketWing(s.x, s.y, cos, sin, 1f);
            float[] rightWing = rocketWing(s.x, s.y, cos, sin, -1f);
            shapeRenderer.setColor(color.r * 0.55f, color.g * 0.55f, color.b * 0.62f, 1f);
            shapeRenderer.triangle(leftWing[0], leftWing[1], leftWing[2], leftWing[3], leftWing[4], leftWing[5]);
            shapeRenderer.triangle(rightWing[0], rightWing[1], rightWing[2], rightWing[3], rightWing[4], rightWing[5]);

            float cx = s.x + cos * 6.5f;
            float cy = s.y + sin * 6.5f;
            shapeRenderer.setColor(0.12f, 0.18f, 0.28f, 1f);
            shapeRenderer.circle(cx, cy, 4.2f, 12);
            shapeRenderer.setColor(color.r * 0.55f + 0.35f, color.g * 0.75f + 0.2f, color.b * 0.95f + 0.15f, 1f);
            shapeRenderer.circle(cx + cos * 0.8f, cy + sin * 0.8f, 2.4f, 10);
        }
        shapeRenderer.end();

        shapeRenderer.begin(ShapeRenderer.ShapeType.Line);
        for (ShipState s : snapshot.ships) {
            if (!shouldDrawShip(s)) {
                continue;
            }
            Color color = colorOf(s.colorIndex);
            float cos = MathUtils.cosDeg(s.angle);
            float sin = MathUtils.sinDeg(s.angle);

            shapeRenderer.setColor(color);
            shapeRenderer.polygon(rocketHull(s.x, s.y, cos, sin));
            shapeRenderer.polygon(rocketBody(s.x, s.y, cos, sin));
            float[] leftWing = rocketWing(s.x, s.y, cos, sin, 1f);
            float[] rightWing = rocketWing(s.x, s.y, cos, sin, -1f);
            shapeRenderer.triangle(leftWing[0], leftWing[1], leftWing[2], leftWing[3], leftWing[4], leftWing[5]);
            shapeRenderer.triangle(rightWing[0], rightWing[1], rightWing[2], rightWing[3], rightWing[4], rightWing[5]);
            shapeRenderer.circle(s.x + cos * 6.5f, s.y + sin * 6.5f, 4.2f, 14);

            if (s.shieldTimer > 0f) {
                float pulse = 1f + 0.08f * MathUtils.sin(elapsed * 8f);
                shapeRenderer.setColor(0.4f, 0.9f, 1f, 0.85f);
                shapeRenderer.circle(s.x, s.y, GameConstants.SHIP_RADIUS * 1.7f * pulse, 24);
            }
        }
        shapeRenderer.end();
    }

    private boolean shouldDrawShip(ShipState s) {
        if (!s.alive) {
            return false;
        }
        return !(s.invulnerableTimer > 0f && ((int) (elapsed * 14f) % 2 == 0));
    }

    private void drawRocketFlame(float x, float y, float cos, float sin) {
        float flicker = 10f + MathUtils.sin(elapsed * 38f) * 3f + MathUtils.random(0f, 5f);
        float px = x - cos * 12f;
        float py = y - sin * 12f;
        float sideX = -sin;
        float sideY = cos;

        shapeRenderer.setColor(1f, 0.25f, 0.08f, 0.85f);
        shapeRenderer.triangle(
                px + sideX * 7f, py + sideY * 7f,
                px - sideX * 7f, py - sideY * 7f,
                px - cos * (flicker + 8f), py - sin * (flicker + 8f));
        shapeRenderer.setColor(1f, 0.72f, 0.15f, 1f);
        shapeRenderer.triangle(
                px + sideX * 4.2f, py + sideY * 4.2f,
                px - sideX * 4.2f, py - sideY * 4.2f,
                px - cos * flicker, py - sin * flicker);
        shapeRenderer.setColor(1f, 0.96f, 0.75f, 1f);
        shapeRenderer.triangle(
                px + sideX * 2f, py + sideY * 2f,
                px - sideX * 2f, py - sideY * 2f,
                px - cos * (flicker * 0.55f), py - sin * (flicker * 0.55f));
    }

    private float[] rocketHull(float x, float y, float cos, float sin) {
        return new float[] {
                wx(x, 20f, 0f, cos, sin), wy(y, 20f, 0f, cos, sin),
                wx(x, 4f, 8f, cos, sin), wy(y, 4f, 8f, cos, sin),
                wx(x, -6f, 13f, cos, sin), wy(y, -6f, 13f, cos, sin),
                wx(x, -13f, 7f, cos, sin), wy(y, -13f, 7f, cos, sin),
                wx(x, -11f, 0f, cos, sin), wy(y, -11f, 0f, cos, sin),
                wx(x, -13f, -7f, cos, sin), wy(y, -13f, -7f, cos, sin),
                wx(x, -6f, -13f, cos, sin), wy(y, -6f, -13f, cos, sin),
                wx(x, 4f, -8f, cos, sin), wy(y, 4f, -8f, cos, sin)
        };
    }

    private float[] rocketBody(float x, float y, float cos, float sin) {
        return new float[] {
                wx(x, 16f, 0f, cos, sin), wy(y, 16f, 0f, cos, sin),
                wx(x, 3f, 5.2f, cos, sin), wy(y, 3f, 5.2f, cos, sin),
                wx(x, -9f, 4.4f, cos, sin), wy(y, -9f, 4.4f, cos, sin),
                wx(x, -9f, -4.4f, cos, sin), wy(y, -9f, -4.4f, cos, sin),
                wx(x, 3f, -5.2f, cos, sin), wy(y, 3f, -5.2f, cos, sin)
        };
    }

    private float[] rocketWing(float x, float y, float cos, float sin, float side) {
        return new float[] {
                wx(x, 1f, 5f * side, cos, sin), wy(y, 1f, 5f * side, cos, sin),
                wx(x, -8f, 14f * side, cos, sin), wy(y, -8f, 14f * side, cos, sin),
                wx(x, -11f, 5.5f * side, cos, sin), wy(y, -11f, 5.5f * side, cos, sin)
        };
    }

    private static float wx(float x, float lx, float ly, float cos, float sin) {
        return x + lx * cos - ly * sin;
    }

    private static float wy(float y, float lx, float ly, float cos, float sin) {
        return y + lx * sin + ly * cos;
    }

    private void fillFan(float cx, float cy, float[] pts) {
        int n = pts.length / 2;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            shapeRenderer.triangle(cx, cy, pts[i * 2], pts[i * 2 + 1], pts[j * 2], pts[j * 2 + 1]);
        }
    }

    private static float[] scaledPolygon(float[] pts, float cx, float cy, float scale) {
        float[] out = new float[pts.length];
        for (int i = 0; i < pts.length; i += 2) {
            out[i] = cx + (pts[i] - cx) * scale;
            out[i + 1] = cy + (pts[i + 1] - cy) * scale;
        }
        return out;
    }

    private void drawPowerUps(WorldSnapshot snapshot) {
        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);
        for (PowerUpState p : snapshot.powerUps) {
            Color color = powerUpColor(p.type);
            float pulse = 1f + 0.12f * MathUtils.sin(elapsed * 5f + p.id);
            shapeRenderer.setColor(color.r, color.g, color.b, 0.18f);
            shapeRenderer.circle(p.x, p.y, GameConstants.POWERUP_RADIUS * 1.8f * pulse, 16);
            shapeRenderer.setColor(color);
            shapeRenderer.circle(p.x, p.y, GameConstants.POWERUP_RADIUS * 0.7f, 14);
            shapeRenderer.setColor(Color.WHITE);
            shapeRenderer.circle(p.x, p.y, 3.2f, 8);
        }
        shapeRenderer.end();

        shapeRenderer.begin(ShapeRenderer.ShapeType.Line);
        for (PowerUpState p : snapshot.powerUps) {
            shapeRenderer.setColor(powerUpColor(p.type));
            shapeRenderer.circle(p.x, p.y, GameConstants.POWERUP_RADIUS, 18);
        }
        shapeRenderer.end();
    }

    private static Color powerUpColor(int type) {
        return switch (type) {
            case PowerUpState.TYPE_SHIELD -> Color.CYAN;
            case PowerUpState.TYPE_TRIPLE -> Color.GOLD;
            case PowerUpState.TYPE_RAPID -> Color.ORANGE;
            default -> Color.LIME;
        };
    }

    private static float hash01(int seed, int index) {
        int h = seed * 374761393 + index * 668265263;
        h = (h ^ (h >> 13)) * 1274126177;
        h ^= (h >> 16);
        return (h & 0xFFFF) / 65535f;
    }

    private void drawShipNames(WorldSnapshot snapshot) {
        spriteBatch.begin();
        for (ShipState s : snapshot.ships) {
            if (!s.alive)
                continue;
            font.setColor(colorOf(s.colorIndex));
            font.draw(spriteBatch, s.name, s.x - 24f, s.y + 34f);
        }
        spriteBatch.end();
    }

    private void drawHud(WorldSnapshot snapshot) {
        spriteBatch.begin();

        int localId = client.getLocalPlayerId();
        ShipState localShip = findLocalShip(snapshot);
        float top = GameConstants.WORLD_HEIGHT;

        // Statut du joueur local en haut à gauche (aligné avec les barres de drawLocalBars)
        if (localShip != null) {
            font.setColor(Color.WHITE);
            font.draw(spriteBatch, "Score : " + localShip.score, 18f, top - 18f);

            boolean tpReady = localShip.teleportCooldown <= 0f;
            font.setColor(tpReady ? Color.CYAN : Color.LIGHT_GRAY);
            String tpStatus = tpReady ? "TP : PRET [T/Shift]" : String.format("TP : %.1fs", localShip.teleportCooldown);
            font.draw(spriteBatch, tpStatus, 130f, top - 62f);

            float bonusY = top - 94f;
            if (localShip.shieldTimer > 0f) {
                font.setColor(Color.CYAN);
                font.draw(spriteBatch, String.format("Bouclier %.0fs", localShip.shieldTimer), 18f, bonusY);
                bonusY -= 18f;
            }
            if (localShip.tripleTimer > 0f) {
                font.setColor(Color.GOLD);
                font.draw(spriteBatch, String.format("Triple tir %.0fs", localShip.tripleTimer), 18f, bonusY);
                bonusY -= 18f;
            }
            if (localShip.rapidTimer > 0f) {
                font.setColor(Color.ORANGE);
                font.draw(spriteBatch, String.format("Tir rapide %.0fs", localShip.rapidTimer), 18f, bonusY);
            }

        }

        // Tableau des scores en haut à droite
        float y = top - 18f;
        font.setColor(Color.LIGHT_GRAY);
        font.draw(spriteBatch, "Joueurs (" + snapshot.ships.size() + ") :", GameConstants.WORLD_WIDTH - 240f, y);
        y -= 22f;
        for (ShipState s : snapshot.ships) {
            font.setColor(colorOf(s.colorIndex));
            String marker = (s.id == localId) ? " (Vous)" : "";
            font.draw(spriteBatch, s.name + marker + " : " + s.score, GameConstants.WORLD_WIDTH - 240f, y);
            y -= 20f;
        }

        spriteBatch.end();
    }

    private void layoutGameOverButtons() {
        float cx = GameConstants.WORLD_WIDTH * 0.5f;
        float cy = GameConstants.WORLD_HEIGHT * 0.5f;
        float btnW = 250f;
        float btnH = 52f;
        float btnY = cy - 168f;
        continueRect.set(cx - btnW - 16f, btnY, btnW, btnH);
        restartRect.set(cx + 16f, btnY, btnW, btnH);
    }

    private void handleGameOverInput(ShipState localShip) {
        if (!Gdx.input.justTouched()) {
            return;
        }
        touch.set(Gdx.input.getX(), Gdx.input.getY());
        viewport.unproject(touch);
        boolean canContinue = localShip.score >= GameConstants.CONTINUE_COST;
        if (canContinue && continueRect.contains(touch.x, touch.y)) {
            client.sendContinue();
        } else if (restartRect.contains(touch.x, touch.y)) {
            client.sendRestart();
        }
    }

    private void drawGameOver(ShipState localShip) {
        float cx = GameConstants.WORLD_WIDTH * 0.5f;
        float cy = GameConstants.WORLD_HEIGHT * 0.5f;
        float remaining = Math.max(0f, localShip.respawnTimer);
        float fraction = GameConstants.SHIP_RESPAWN_TIME <= 0f
                ? 0f
                : MathUtils.clamp(remaining / GameConstants.SHIP_RESPAWN_TIME, 0f, 1f);
        boolean canContinue = localShip.score >= GameConstants.CONTINUE_COST;

        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);
        shapeRenderer.setColor(0.16f, 0.07f, 0.08f, 0.52f);
        shapeRenderer.rect(0f, 0f, GameConstants.WORLD_WIDTH, GameConstants.WORLD_HEIGHT);
        shapeRenderer.setColor(0.18f, 0.10f, 0.11f, 0.88f);
        shapeRenderer.circle(cx, cy + 8f, 70f, 48);
        shapeRenderer.setColor(0.10f, 0.06f, 0.07f, 1f);
        shapeRenderer.circle(cx, cy + 8f, 50f, 40);

        if (canContinue) {
            shapeRenderer.setColor(0.48f, 0.26f, 0.26f, 1f);
        } else {
            shapeRenderer.setColor(0.24f, 0.16f, 0.16f, 1f);
        }
        shapeRenderer.rect(continueRect.x, continueRect.y, continueRect.width, continueRect.height);
        shapeRenderer.setColor(0.40f, 0.22f, 0.22f, 1f);
        shapeRenderer.rect(restartRect.x, restartRect.y, restartRect.width, restartRect.height);
        shapeRenderer.end();

        shapeRenderer.begin(ShapeRenderer.ShapeType.Line);
        shapeRenderer.setColor(0.62f, 0.38f, 0.36f, 1f);
        shapeRenderer.circle(cx, cy + 8f, 60f, 48);
        shapeRenderer.setColor(VERMILLON);
        shapeRenderer.arc(cx, cy + 8f, 60f, 90f, fraction * 360f, 56);
        shapeRenderer.setColor(canContinue ? VERMILLON : new Color(0.55f, 0.40f, 0.38f, 1f));
        shapeRenderer.rect(continueRect.x, continueRect.y, continueRect.width, continueRect.height);
        shapeRenderer.setColor(VERMILLON);
        shapeRenderer.rect(restartRect.x, restartRect.y, restartRect.width, restartRect.height);
        shapeRenderer.end();

        spriteBatch.begin();
        gameOverFont.setColor(VERMILLON);
        drawCentered(gameOverFont, "GAME OVER", cx, cy + 168f);

        timerFont.setColor(VERMILLON);
        drawCentered(timerFont, String.valueOf((int) Math.ceil(remaining)), cx, cy + 20f);

        font.setColor(new Color(0.94f, 0.78f, 0.76f, 1f));
        drawCentered(font, "Le vaisseau se redessine dans " + (int) Math.ceil(remaining) + " s", cx, cy - 72f);

        font.setColor(canContinue ? Color.WHITE : new Color(0.65f, 0.55f, 0.55f, 1f));
        drawCentered(font, "Continuer", continueRect.x + continueRect.width * 0.5f, continueRect.y + 36f);
        font.setColor(canContinue ? new Color(1f, 0.82f, 0.78f, 1f) : new Color(0.58f, 0.48f, 0.48f, 1f));
        drawCentered(font, GameConstants.CONTINUE_COST + " pts / barre de vie",
                continueRect.x + continueRect.width * 0.5f, continueRect.y + 18f);

        font.setColor(Color.WHITE);
        drawCentered(font, "Recommencer", restartRect.x + restartRect.width * 0.5f, restartRect.y + 36f);
        font.setColor(new Color(1f, 0.82f, 0.78f, 1f));
        drawCentered(font, "Nouvelle partie", restartRect.x + restartRect.width * 0.5f, restartRect.y + 18f);
        spriteBatch.end();
    }

    private void drawCentered(BitmapFont target, String text, float cx, float y) {
        layout.setText(target, text);
        target.draw(spriteBatch, layout, cx - layout.width * 0.5f, y);
    }

    private void disconnectAndReturn(String reason) {
        client.close();
        game.stopEmbeddedServer();
        game.setScreen(new MenuScreen(game, reason));
    }

    @Override
    public void resize(int width, int height) {
        viewport.update(width, height, true);
    }

    @Override
    public void dispose() {
        if (shapeRenderer != null)
            shapeRenderer.dispose();
        if (spriteBatch != null)
            spriteBatch.dispose();
        if (font != null)
            font.dispose();
        if (gameOverFont != null)
            gameOverFont.dispose();
        if (timerFont != null)
            timerFont.dispose();
    }
}
