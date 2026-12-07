package fr.tpjava.vaisseaux.shared;

public class RockState {
    public int id;
    public float x;
    public float y;
    public float vx;
    public float vy;
    public float angle;
    public float angularSpeed;
    public float radius;
    public int sizeTier; // 3 = grand, 2 = moyen, 1 = petit
    public int shapeSeed;

    public RockState copy() {
        RockState copy = new RockState();
        copy.id = id;
        copy.x = x;
        copy.y = y;
        copy.vx = vx;
        copy.vy = vy;
        copy.angle = angle;
        copy.angularSpeed = angularSpeed;
        copy.radius = radius;
        copy.sizeTier = sizeTier;
        copy.shapeSeed = shapeSeed;
        return copy;
    }
}
