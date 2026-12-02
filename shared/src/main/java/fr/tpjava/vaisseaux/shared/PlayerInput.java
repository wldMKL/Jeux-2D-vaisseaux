package fr.tpjava.vaisseaux.shared;

public class PlayerInput {
    public boolean left;
    public boolean right;
    public boolean thrust;
    public boolean shoot;
    public boolean teleport;

    public byte toMask() {
        byte mask = 0;
        if (left) mask |= 1;
        if (right) mask |= 2;
        if (thrust) mask |= 4;
        if (shoot) mask |= 8;
        if (teleport) mask |= 16;
        return mask;
    }

    public static PlayerInput fromMask(byte mask) {
        PlayerInput input = new PlayerInput();
        input.left = (mask & 1) != 0;
        input.right = (mask & 2) != 0;
        input.thrust = (mask & 4) != 0;
        input.shoot = (mask & 8) != 0;
        input.teleport = (mask & 16) != 0;
        return input;
    }
}
