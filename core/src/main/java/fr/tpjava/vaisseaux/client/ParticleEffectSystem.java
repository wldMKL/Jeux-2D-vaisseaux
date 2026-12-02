package fr.tpjava.vaisseaux.client;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import fr.tpjava.vaisseaux.shared.GameEvent;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Effets visuels locaux (éclatement de rochers, anneaux de téléportation, étincelles).
 */
public class ParticleEffectSystem {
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

    public void trigger(GameEvent event) {
        switch (event.type) {
            case GameEvent.TYPE_ROCK_SHATTER -> {
                spawnBurst(event.x, event.y, 22, 60f, 240f, 0.55f, 3.5f, new Color(1f, 0.65f, 0.25f, 1f));
                spawnRing(event.x, event.y, event.radius * 0.4f, event.radius * 2.1f, 0.35f, new Color(1f, 0.8f, 0.35f, 0.9f));
            }
            case GameEvent.TYPE_SHIP_TELEPORT -> {
                // Anneau rétractant au départ + anneau expansif à l'arrivée
                spawnRing(event.x, event.y, 34f, 4f, 0.35f, Color.CYAN);
                spawnRing(event.x2, event.y2, 4f, 44f, 0.42f, Color.CYAN);
                spawnBurst(event.x, event.y, 12, 40f, 140f, 0.35f, 2.5f, Color.CYAN);
                spawnBurst(event.x2, event.y2, 16, 50f, 180f, 0.4f, 2.8f, new Color(0.5f, 0.95f, 1f, 1f));
            }
            case GameEvent.TYPE_SHIP_HIT -> {
                spawnBurst(event.x, event.y, 18, 70f, 220f, 0.45f, 3.0f, new Color(1f, 0.3f, 0.3f, 1f));
                spawnRing(event.x, event.y, 8f, 38f, 0.3f, Color.RED);
            }
            case GameEvent.TYPE_SHOT -> {
                spawnBurst(event.x, event.y, 4, 20f, 80f, 0.14f, 2.0f, Color.YELLOW);
            }
            default -> {}
        }
    }

    public void update(float dt) {
        Iterator<Particle> pIt = particles.iterator();
        while (pIt.hasNext()) {
            Particle p = pIt.next();
            p.life -= dt;
            if (p.life <= 0f) {
                pIt.remove();
                continue;
            }
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.vx *= 0.97f;
            p.vy *= 0.97f;
        }

        Iterator<RingEffect> rIt = rings.iterator();
        while (rIt.hasNext()) {
            RingEffect r = rIt.next();
            r.life -= dt;
            if (r.life <= 0f) {
                rIt.remove();
            }
        }
    }

    public void render(ShapeRenderer sr) {
        sr.begin(ShapeRenderer.ShapeType.Filled);
        for (Particle p : particles) {
            float alpha = MathUtils.clamp(p.life / p.maxLife, 0f, 1f);
            sr.setColor(p.color.r, p.color.g, p.color.b, alpha);
            sr.circle(p.x, p.y, p.size * (0.4f + 0.6f * alpha));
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
    }

    private void spawnBurst(float x, float y, int count, float minSpeed, float maxSpeed, float maxLife, float size, Color color) {
        for (int i = 0; i < count; i++) {
            float angle = MathUtils.random(0f, MathUtils.PI2);
            float speed = MathUtils.random(minSpeed, maxSpeed);
            Particle p = new Particle();
            p.x = x;
            p.y = y;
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
        r.x = x;
        r.y = y;
        r.startRadius = startRadius;
        r.endRadius = endRadius;
        r.maxLife = maxLife;
        r.life = maxLife;
        r.color = color;
        rings.add(r);
    }
}
