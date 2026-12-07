package fr.tpjava.vaisseaux.shared;

public class PowerUpState {
    public static final int TYPE_SHIELD = 0;
    public static final int TYPE_TRIPLE = 1;
    public static final int TYPE_RAPID = 2;
    public static final int TYPE_REPAIR = 3;

    public int id;
    public int type;
    public float x;
    public float y;
    public float ttl;

    public PowerUpState copy() {
        PowerUpState copy = new PowerUpState();
        copy.id = id;
        copy.type = type;
        copy.x = x;
        copy.y = y;
        copy.ttl = ttl;
        return copy;
    }
}
