package fr.tpjava.vaisseaux.shared;

public class ShipState {
    public int id;
    public String name = "Pilote";
    public float x;
    public float y;
    public float vx;
    public float vy;
    public float angle; // en degrés, 0 = droite (+X)
    public boolean thrusting;
    public boolean alive = true;
    public int hp = GameConstants.SHIP_MAX_HP;
    public int score;
    public float invulnerableTimer;
    public float teleportCooldown;
    public int colorIndex;
    public float shieldTimer;
    public float tripleTimer;
    public float rapidTimer;
    public float respawnTimer;

    public ShipState copy() {
        ShipState copy = new ShipState();
        copy.id = id;
        copy.name = name;
        copy.x = x;
        copy.y = y;
        copy.vx = vx;
        copy.vy = vy;
        copy.angle = angle;
        copy.thrusting = thrusting;
        copy.alive = alive;
        copy.hp = hp;
        copy.score = score;
        copy.invulnerableTimer = invulnerableTimer;
        copy.teleportCooldown = teleportCooldown;
        copy.colorIndex = colorIndex;
        copy.shieldTimer = shieldTimer;
        copy.tripleTimer = tripleTimer;
        copy.rapidTimer = rapidTimer;
        copy.respawnTimer = respawnTimer;
        return copy;
    }
}
