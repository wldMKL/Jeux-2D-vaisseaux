# Projet n° 7 : Jeu de vaisseaux spatiaux (Java / LibGDX)

Jeu d'arcade 2D multijoueur en réseau réalisé avec **LibGDX** et des **sockets TCP Java** (`java.net`).

## Fonctionnalités
- **Multijoueur en réseau** : architecture client-serveur autoritaire à 60 Hz (serveur dédié *headless* ou hébergé directement depuis le menu d'un client).
- **Propulsion & rotation** : physique avec inertie, poussée directionnelle et *screen wrapping*.
- **Tir** : projectiles lasers capables de faire éclater les rochers et d'endommager les vaisseaux adverses.
- **Téléportation** : déplacement instantané vers une position libre avec effet visuel et temps de recharge.
- **Rochers qui défilent & collisions** : les rochers traversent l'arène et **éclatent** en fragments plus petits lors d'une collision avec un vaisseau ou un tir.
- **Power-ups** : bouclier, triple tir, tir rapide et réparation apparaissent périodiquement.
- **Collisions entre vaisseaux** : rebond élastique, avec dégâts si l'impact est trop violent.

## Architecture Gradle
- `shared/` : modèle d'état (`ShipState`, `RockState`, `BulletState`, `PowerUpState`, `GameEvent`) et protocole binaire (`NetworkProtocol`).
- `server/` : simulation autoritaire (`GameSimulation`), serveur TCP (`GameServer`) et lanceur headless (`ServerMain`).
- `core/` : client LibGDX (`SpaceGame`, `MenuScreen`, `GameScreen`, `NetworkClient`, `ParticleEffectSystem`).
- `lwjgl3/` : lanceur desktop LWJGL3 (`Lwjgl3Launcher`).

## Lancer le projet (Windows PowerShell)

Si `JAVA_HOME` n'est pas défini dans le terminal :
```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-24"
```

### Lancer un client (qui peut aussi héberger la partie)
```powershell
.\gradlew.bat :lwjgl3:run
```
Pour tester en multijoueur sur le même PC :
1. Lancez une première fenêtre avec `.\gradlew.bat :lwjgl3:run` et cliquez sur **Heberger & Jouer**.
2. Lancez une deuxième fenêtre avec `.\gradlew.bat :lwjgl3:run` et cliquez sur **Rejoindre le serveur** (`127.0.0.1:27015`).

### Lancer le serveur dédié seul (optionnel)
```powershell
.\gradlew.bat :server:run
```

### Exécuter les tests
```powershell
.\gradlew.bat test
```

## Contrôles
- `W` / `Z` / `↑` : Propulsion
- `A` / `Q` / `←` et `D` / `→` : Rotation gauche / droite
- `Espace` : Tirer
- `T` ou `Shift` : Téléportation
- `Echap` : Retour au menu
