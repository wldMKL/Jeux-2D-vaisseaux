package fr.tpjava.vaisseaux.shared;

public class BulletState {
    public int id;
    public int ownerId;
    public float x;
    public float y;
    public float vx;
    public float vy;

    public BulletState copy() {
        BulletState copy = new BulletState();
        copy.id = id;
        copy.ownerId = ownerId;
        copy.x = x;
        copy.y = y;
        copy.vx = vx;
        copy.vy = vy;
        return copy;
    }
}
