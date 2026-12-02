package fr.tpjava.vaisseaux.shared;

/**
 * Constantes de simulation et de réseau partagées entre client et serveur.
 */
public final class GameConstants {
    private GameConstants() {}

    public static final float WORLD_WIDTH = 1280f;
    public static final float WORLD_HEIGHT = 720f;
    public static final int DEFAULT_PORT = 27015;
    public static final int TICK_RATE = 60;

    // Vaisseau
    public static final float SHIP_RADIUS = 16f;
    public static final float SHIP_THRUST = 420f;
    public static final float SHIP_MAX_SPEED = 450f;
    public static final float SHIP_DAMPING = 0.65f; // freinage doux par seconde
    public static final float SHIP_ROTATION_SPEED = 240f; // degrés par seconde
    public static final int SHIP_MAX_HP = 3;
    public static final float SHIP_RESPAWN_TIME = 2.0f;
    public static final float SHIP_INVULN_TIME = 2.0f;

    // Tir
    public static final float BULLET_SPEED = 700f;
    public static final float BULLET_RADIUS = 4f;
    public static final float BULLET_TTL = 1.25f;
    public static final float FIRE_COOLDOWN = 0.22f;

    // Téléportation
    public static final float TELEPORT_COOLDOWN = 3.0f;

    // Rochers
    public static final int INITIAL_ROCK_COUNT = 8;
    public static final int MAX_ROCK_COUNT = 16;
    public static final float ROCK_SPAWN_INTERVAL = 2.5f;
    public static final float ROCK_RADIUS_LARGE = 42f;
    public static final float ROCK_RADIUS_MEDIUM = 25f;
    public static final float ROCK_RADIUS_SMALL = 14f;
}
