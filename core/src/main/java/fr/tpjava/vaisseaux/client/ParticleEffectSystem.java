package fr.tpjava.vaisseaux.client;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import fr.tpjava.vaisseaux.shared.GameEvent;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Effets visuels locaux : éclats, anneaux, traînées moteur, tremblement d'écran. */
public class ParticleEffectSystem {
    private static final int MAX_PARTICLES = 1500;
    private static final float MAX_SHAKE = 14f;

    private static class Particle {
        float x, y, vx, vy;
        float life, maxLife, size;
        Color color;
    }

    private static class RingEffect {
        float x, y, startRadius, endRadius;
        float life, maxLife;
        Color color;
    }

    private final List<Particle> particles = new ArrayList<>();
    private final List<RingEffect> rings = new ArrayList<>();
    private float shake;

    public void trigger(GameEvent event) {
        switch (event.type) {
            case GameEvent.TYPE_ROCK_SHATTER -> {
                spawnBurst(event.x, event.y, 22, 60f, 240f, 0.55f, 3.5f, new Color(1f, 0.65f, 0.25f, 1f));
                spawnRing(event.x, event.y, event.radius * 0.4f, event.radius * 2.1f, 0.35f, new Color(1f, 0.8f, 0.35f, 0.9f));
                addShake(event.radius * 0.12f);
            }
            case GameEvent.TYPE_SHIP_TELEPORT -> {
                spawnRing(event.x, event.y, 34f, 4f, 0.35f, Color.CYAN);
                spawnRing(event.x2, event.y2, 4f, 44f, 0.42f, Color.CYAN);
                spawnBurst(event.x, event.y, 12, 40f, 140f, 0.35f, 2.5f, Color.CYAN);
                spawnBurst(event.x2, event.y2, 16, 50f, 180f, 0.4f, 2.8f, new Color(0.5f, 0.95f, 1f, 1f));
                addShake(3f);
            }
            case GameEvent.TYPE_SHIP_HIT -> {
                spawnBurst(event.x, event.y, 18, 70f, 220f, 0.45f, 3.0f, new Color(1f, 0.3f, 0.3f, 1f));
                spawnRing(event.x, event.y, 8f, 38f, 0.3f, Color.RED);
                addShake(10f);
            }
            case GameEvent.TYPE_SHOT -> spawnBurst(event.x, event.y, 4, 20f, 80f, 0.14f, 2.0f, Color.YELLOW);
            case GameEvent.TYPE_POWERUP -> {
                spawnBurst(event.x, event.y, 16, 40f, 160f, 0.4f, 2.6f, new Color(0.4f, 1f, 0.7f, 1f));
                spawnRing(event.x, event.y, 8f, 42f, 0.4f, Color.CYAN);
            }
            default -> {}
        }
    }

    public void addShake(float amount) {
        shake = Math.min(MAX_SHAKE, shake + amount);
    }

    public float getShake() {
        return shake;
    }

    /** Traînée de flamme derrière un vaisseau qui propulse. */
    public void emitTrail(float x, float y, float angleDeg) {
        if (particles.size() >= MAX_PARTICLES) return;
        float rad = angleDeg * MathUtils.degreesToRadians;
        float back = rad + MathUtils.PI + MathUtils.random(-0.35f, 0.35f);
        float speed = MathUtils.random(40f, 110f);

        Particle p = new Particle();
        p.x = x - MathUtils.cos(rad) * 13f + MathUtils.random(-2f, 2f);
        p.y = y - MathUtils.sin(rad) * 13f + MathUtils.random(-2f, 2f);
        p.vx = MathUtils.cos(back) * speed;
        p.vy = MathUtils.sin(back) * speed;
        p.maxLife = MathUtils.random(0.25f, 0.45f);
        p.life = p.maxLife;
        p.size = 2.6f;
        p.color = new Color(1f, MathUtils.random(0.4f, 0.8f), 0.15f, 1f);
        particles.add(p);
    }

    public void update(float dt) {
        shake = Math.max(0f, shake - 40f * dt);

        Iterator<Particle> pIt = particles.iterator();
        while (pIt.hasNext()) {
            Particle p = pIt.next();
            p.life -= dt;
            if (p.life <= 0f) { pIt.remove(); continue; }
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.vx *= 0.97f;
            p.vy *= 0.97f;
        }

        Iterator<RingEffect> rIt = rings.iterator();
        while (rIt.hasNext()) {
            RingEffect r = rIt.next();
            r.life -= dt;
            if (r.life <= 0f) rIt.remove();
        }
    }

    public void render(ShapeRenderer sr) {
        // Mélange additif = effet "lumineux"
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE);

        sr.begin(ShapeRenderer.ShapeType.Filled);
        for (Particle p : particles) {
            float alpha = MathUtils.clamp(p.life / p.maxLife, 0f, 1f);
            float s = p.size * (0.4f + 0.6f * alpha);
            sr.setColor(p.color.r, p.color.g, p.color.b, alpha * 0.25f);
            sr.circle(p.x, p.y, s * 2.4f, 10); // halo
            sr.setColor(p.color.r, p.color.g, p.color.b, alpha);
            sr.circle(p.x, p.y, s, 8);
        }
        sr.end();

        sr.begin(ShapeRenderer.ShapeType.Line);
        for (RingEffect r : rings) {
            float t = 1f - MathUtils.clamp(r.life / r.maxLife, 0f, 1f);
            float radius = MathUtils.lerp(r.startRadius, r.endRadius, t);
            sr.setColor(r.color.r, r.color.g, r.color.b, 1f - t);
            sr.circle(r.x, r.y, radius, 24);
        }
        sr.end();

        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
    }

    private void spawnBurst(float x, float y, int count, float minSpeed, float maxSpeed, float maxLife, float size, Color color) {
        for (int i = 0; i < count && particles.size() < MAX_PARTICLES; i++) {
            float angle = MathUtils.random(0f, MathUtils.PI2);
            float speed = MathUtils.random(minSpeed, maxSpeed);
            Particle p = new Particle();
            p.x = x; p.y = y;
            p.vx = MathUtils.cos(angle) * speed;
            p.vy = MathUtils.sin(angle) * speed;
            p.maxLife = maxLife * MathUtils.random(0.7f, 1.15f);
            p.life = p.maxLife;
            p.size = size;
            p.color = color;
            particles.add(p);
        }
    }

    private void spawnRing(float x, float y, float startRadius, float endRadius, float maxLife, Color color) {
        RingEffect r = new RingEffect();
        r.x = x; r.y = y;
        r.startRadius = startRadius;
        r.endRadius = endRadius;
        r.maxLife = maxLife;
        r.life = maxLife;
        r.color = color;
        rings.add(r);
    }
}
