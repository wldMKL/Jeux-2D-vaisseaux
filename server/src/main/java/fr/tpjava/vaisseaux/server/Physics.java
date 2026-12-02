package fr.tpjava.vaisseaux.server;

import fr.tpjava.vaisseaux.shared.GameConstants;

/** Collisions circulaires élastiques avec masses, compatibles avec le wrap de l'arène. */
final class Physics {
    private Physics() {}

    /**
     * Corps = {x, y, vx, vy, masse, rayon}.
     * @return -1 si pas de contact, 0 si contact sans impact (les corps s'éloignent déjà),
     *         sinon la vitesse d'impact (px/s) le long de la normale.
     */
    static float elasticCollision(float[] a, float[] b, float restitution) {
        float dx = b[0] - a[0];
        float dy = b[1] - a[1];
        float halfW = GameConstants.WORLD_WIDTH * 0.5f;
        float halfH = GameConstants.WORLD_HEIGHT * 0.5f;
        if (dx > halfW) dx -= GameConstants.WORLD_WIDTH; else if (dx < -halfW) dx += GameConstants.WORLD_WIDTH;
        if (dy > halfH) dy -= GameConstants.WORLD_HEIGHT; else if (dy < -halfH) dy += GameConstants.WORLD_HEIGHT;

        float minDist = a[5] + b[5];
        float dist2 = dx * dx + dy * dy;
        if (dist2 >= minDist * minDist) return -1f;

        float dist = (float) Math.sqrt(dist2);
        if (dist < 0.001f) { dx = 1f; dy = 0f; dist = 1f; }
        float nx = dx / dist;
        float ny = dy / dist;

        float invA = 1f / a[4];
        float invB = 1f / b[4];
        float invSum = invA + invB;

        // Séparation des corps, répartie selon la masse (le léger recule plus)
        float overlap = minDist - dist;
        a[0] -= nx * overlap * invA / invSum;
        a[1] -= ny * overlap * invA / invSum;
        b[0] += nx * overlap * invB / invSum;
        b[1] += ny * overlap * invB / invSum;

        float relN = (b[2] - a[2]) * nx + (b[3] - a[3]) * ny;
        if (relN > 0f) return 0f; // déjà en train de s'éloigner

        // Impulsion : j = -(1+e) * vRel·n / (1/mA + 1/mB)
        float j = -(1f + restitution) * relN / invSum;
        a[2] -= j * nx * invA;
        a[3] -= j * ny * invA;
        b[2] += j * nx * invB;
        b[3] += j * ny * invB;
        return -relN;
    }
}