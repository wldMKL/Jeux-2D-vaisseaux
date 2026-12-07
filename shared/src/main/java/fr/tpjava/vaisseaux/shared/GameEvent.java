package fr.tpjava.vaisseaux.shared;

public class GameEvent {
    public static final byte TYPE_ROCK_SHATTER = 1;
    public static final byte TYPE_SHIP_TELEPORT = 2;
    public static final byte TYPE_SHIP_HIT = 3;
    public static final byte TYPE_SHOT = 4;
    public static final byte TYPE_POWERUP = 5;

    public byte type;
    public float x;
    public float y;
    public float x2;
    public float y2;
    public float radius;
    public int entityId;

    public GameEvent() {}

    public GameEvent(byte type, float x, float y, float x2, float y2, float radius, int entityId) {
        this.type = type;
        this.x = x;
        this.y = y;
        this.x2 = x2;
        this.y2 = y2;
        this.radius = radius;
        this.entityId = entityId;
    }
}
