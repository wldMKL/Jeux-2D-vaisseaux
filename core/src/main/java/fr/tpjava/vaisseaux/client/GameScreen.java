package fr.tpjava.vaisseaux.client;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;
import fr.tpjava.vaisseaux.shared.*;

import java.util.Random;

/**
 * Écran de jeu principal : capture les contrôles, affiche les vaisseaux, tirs, rochers et effets.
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

    private final SpaceGame game;
    private final NetworkClient client;
    private final FitViewport viewport = new FitViewport(GameConstants.WORLD_WIDTH, GameConstants.WORLD_HEIGHT);
    private final ParticleEffectSystem particles = new ParticleEffectSystem();

    private ShapeRenderer shapeRenderer;
    private SpriteBatch spriteBatch;
    private BitmapFont font;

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

        GameEvent event;
        while ((event = client.pollEvent()) != null) {
            particles.trigger(event);
        }
        particles.update(delta);

        ScreenUtils.clear(0.02f, 0.03f, 0.07f, 1f);
        viewport.apply();

        shapeRenderer.setProjectionMatrix(viewport.getCamera().combined);
        spriteBatch.setProjectionMatrix(viewport.getCamera().combined);

        drawStarfield();

        WorldSnapshot snapshot = client.getLatestSnapshot();
        if (snapshot != null) {
            drawRocks(snapshot);
            drawBullets(snapshot);
            drawShips(snapshot);
            particles.render(shapeRenderer);
            drawHud(snapshot);
        } else {
            spriteBatch.begin();
            font.setColor(Color.LIGHT_GRAY);
            font.draw(spriteBatch, "Connexion au serveur...", 520f, 360f);
            spriteBatch.end();
        }
    }

    private void sendLocalInput() {
        PlayerInput input = new PlayerInput();
        input.left = Gdx.input.isKeyPressed(Input.Keys.A) || Gdx.input.isKeyPressed(Input.Keys.Q) || Gdx.input.isKeyPressed(Input.Keys.LEFT);
        input.right = Gdx.input.isKeyPressed(Input.Keys.D) || Gdx.input.isKeyPressed(Input.Keys.RIGHT);
        input.thrust = Gdx.input.isKeyPressed(Input.Keys.W) || Gdx.input.isKeyPressed(Input.Keys.Z) || Gdx.input.isKeyPressed(Input.Keys.UP);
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
        shapeRenderer.begin(ShapeRenderer.ShapeType.Line);
        for (RockState r : snapshot.rocks) {
            shapeRenderer.setColor(0.78f, 0.72f, 0.64f, 1f);
            int vertices = 10;
            float[] pts = new float[vertices * 2];
            Random rng = new Random(r.shapeSeed);
            for (int i = 0; i < vertices; i++) {
                float a = (i * (360f / vertices) + r.angle) * MathUtils.degreesToRadians;
                float radialScale = 0.78f + rng.nextFloat() * 0.36f;
                float rad = r.radius * radialScale;
                pts[i * 2] = r.x + MathUtils.cos(a) * rad;
                pts[i * 2 + 1] = r.y + MathUtils.sin(a) * rad;
            }
            shapeRenderer.polygon(pts);
        }
        shapeRenderer.end();
    }

    private void drawBullets(WorldSnapshot snapshot) {
        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);
        shapeRenderer.setColor(1f, 0.95f, 0.35f, 1f);
        for (BulletState b : snapshot.bullets) {
            shapeRenderer.circle(b.x, b.y, GameConstants.BULLET_RADIUS);
        }
        shapeRenderer.end();
    }

    private void drawShips(WorldSnapshot snapshot) {
        shapeRenderer.begin(ShapeRenderer.ShapeType.Line);
        for (ShipState s : snapshot.ships) {
            if (!s.alive) continue;
            // Clignotement pendant l'invulnérabilité
            if (s.invulnerableTimer > 0f && ((int) (elapsed * 14f) % 2 == 0)) {
                continue;
            }

            Color color = SHIP_COLORS[Math.abs(s.colorIndex) % SHIP_COLORS.length];
            shapeRenderer.setColor(color);

            float rad = s.angle * MathUtils.degreesToRadians;
            float cos = MathUtils.cos(rad);
            float sin = MathUtils.sin(rad);

            float noseX = s.x + cos * 18f;
            float noseY = s.y + sin * 18f;

            float leftAngle = (s.angle + 140f) * MathUtils.degreesToRadians;
            float rightAngle = (s.angle - 140f) * MathUtils.degreesToRadians;

            float leftX = s.x + MathUtils.cos(leftAngle) * 15f;
            float leftY = s.y + MathUtils.sin(leftAngle) * 15f;
            float rightX = s.x + MathUtils.cos(rightAngle) * 15f;
            float rightY = s.y + MathUtils.sin(rightAngle) * 15f;

            float tailX = s.x - cos * 6f;
            float tailY = s.y - sin * 6f;

            shapeRenderer.polygon(new float[]{noseX, noseY, leftX, leftY, tailX, tailY, rightX, rightY});

            // Flamme de propulsion
            if (s.thrusting) {
                shapeRenderer.setColor(Color.ORANGE);
                float flameLen = 14f + MathUtils.random(0f, 8f);
                float flameX = s.x - cos * (6f + flameLen);
                float flameY = s.y - sin * (6f + flameLen);
                float fLeftX = s.x - cos * 7f + MathUtils.cos(rad + MathUtils.HALF_PI) * 5f;
                float fLeftY = s.y - sin * 7f + MathUtils.sin(rad + MathUtils.HALF_PI) * 5f;
                float fRightX = s.x - cos * 7f - MathUtils.cos(rad + MathUtils.HALF_PI) * 5f;
                float fRightY = s.y - sin * 7f - MathUtils.sin(rad + MathUtils.HALF_PI) * 5f;
                shapeRenderer.line(fLeftX, fLeftY, flameX, flameY);
                shapeRenderer.line(fRightX, fRightY, flameX, flameY);
            }
        }
        shapeRenderer.end();
    }

    private void drawHud(WorldSnapshot snapshot) {
        spriteBatch.begin();

        ShipState localShip = null;
        int localId = client.getLocalPlayerId();
        for (ShipState s : snapshot.ships) {
            if (s.id == localId) {
                localShip = s;
            }
            if (s.alive) {
                Color color = SHIP_COLORS[Math.abs(s.colorIndex) % SHIP_COLORS.length];
                font.setColor(color);
                font.draw(spriteBatch, s.name, s.x - 24f, s.y + 34f);
            }
        }

        // Statut du joueur local en haut à gauche
        if (localShip != null) {
            font.setColor(Color.WHITE);
            String tpStatus = localShip.teleportCooldown <= 0f
                    ? "PRET [T/Shift]"
                    : String.format("%.1fs", localShip.teleportCooldown);
            font.draw(spriteBatch,
                    "Vies : " + localShip.hp + "/" + GameConstants.SHIP_MAX_HP
                            + "   |   Score : " + localShip.score
                            + "   |   Teleportation : " + tpStatus,
                    18f, GameConstants.WORLD_HEIGHT - 18f);

            if (!localShip.alive) {
                font.setColor(Color.ORANGE);
                font.draw(spriteBatch, "Vaisseau detruit ! Reapparition imminente...", 470f, 380f);
            }
        }

        // Tableau des scores en haut à droite
        float y = GameConstants.WORLD_HEIGHT - 18f;
        font.setColor(Color.LIGHT_GRAY);
        font.draw(spriteBatch, "Joueurs (" + snapshot.ships.size() + ") :", GameConstants.WORLD_WIDTH - 240f, y);
        y -= 22f;
        for (ShipState s : snapshot.ships) {
            Color color = SHIP_COLORS[Math.abs(s.colorIndex) % SHIP_COLORS.length];
            font.setColor(color);
            String marker = (s.id == localId) ? " (Vous)" : "";
            font.draw(spriteBatch, s.name + marker + " : " + s.score, GameConstants.WORLD_WIDTH - 240f, y);
            y -= 20f;
        }

        spriteBatch.end();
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
        if (shapeRenderer != null) shapeRenderer.dispose();
        if (spriteBatch != null) spriteBatch.dispose();
        if (font != null) font.dispose();
    }
}
