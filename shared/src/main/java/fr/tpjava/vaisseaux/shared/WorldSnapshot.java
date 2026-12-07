package fr.tpjava.vaisseaux.shared;

import java.util.ArrayList;
import java.util.List;

public class WorldSnapshot {
    public long tick;
    public final List<ShipState> ships = new ArrayList<>();
    public final List<RockState> rocks = new ArrayList<>();
    public final List<BulletState> bullets = new ArrayList<>();
    public final List<PowerUpState> powerUps = new ArrayList<>();
    public final List<GameEvent> events = new ArrayList<>();
}
