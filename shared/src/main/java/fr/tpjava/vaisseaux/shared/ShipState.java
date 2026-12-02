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
}
