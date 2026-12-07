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
        float dx = wrapDelta(b[0] - a[0], GameConstants.WORLD_WIDTH);
        float dy = wrapDelta(b[1] - a[1], GameConstants.WORLD_HEIGHT);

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

    static boolean circlesOverlap(float x1, float y1, float r1, float x2, float y2, float r2) {
        float minDist = r1 + r2;
        return wrappedDst2(x1, y1, x2, y2) <= minDist * minDist;
    }

    static float wrappedDst2(float x1, float y1, float x2, float y2) {
        float dx = wrapDelta(x2 - x1, GameConstants.WORLD_WIDTH);
        float dy = wrapDelta(y2 - y1, GameConstants.WORLD_HEIGHT);
        return dx * dx + dy * dy;
    }

    static float wrapDelta(float delta, float size) {
        float half = size * 0.5f;
        if (delta > half) {
            return delta - size;
        }
        if (delta < -half) {
            return delta + size;
        }
        return delta;
    }
}