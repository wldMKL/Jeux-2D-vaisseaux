package fr.tpjava.vaisseaux.client;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;
import fr.tpjava.vaisseaux.server.GameServer;
import fr.tpjava.vaisseaux.shared.GameConstants;

/**
 * Écran d'accueil permettant d'héberger une partie ou de rejoindre un serveur en réseau.
 */
public class MenuScreen extends ScreenAdapter {
    private final SpaceGame game;
    private final String initialStatus;

    private Stage stage;
    private Skin skin;
    private Label statusLabel;
    private TextField nameField;
    private TextField hostField;
    private TextField portField;

    public MenuScreen(SpaceGame game, String initialStatus) {
        this.game = game;
        this.initialStatus = initialStatus;
    }

    @Override
    public void show() {
        stage = new Stage(new FitViewport(GameConstants.WORLD_WIDTH, GameConstants.WORLD_HEIGHT));
        Gdx.input.setInputProcessor(stage);
        skin = buildProgrammaticSkin();

        Table root = new Table();
        root.setFillParent(true);
        stage.addActor(root);

        Label title = new Label("PROJET 7 : VAISSEAUX SPATIAUX", skin, "title");
        title.setAlignment(Align.center);

        Label subtitle = new Label("Multijoueur en reseau : propulsion, tirs, teleportation, rochers et bonus", skin);
        subtitle.setColor(Color.LIGHT_GRAY);

        nameField = new TextField("Pilote-" + MathUtils.random(10, 99), skin);
        hostField = new TextField("127.0.0.1", skin);
        portField = new TextField(String.valueOf(GameConstants.DEFAULT_PORT), skin);

        TextButton hostButton = new TextButton("Heberger & Jouer", skin);
        TextButton joinButton = new TextButton("Rejoindre le serveur", skin);

        statusLabel = new Label(initialStatus != null ? initialStatus : "", skin);
        statusLabel.setColor(Color.SALMON);
        statusLabel.setAlignment(Align.center);

        Label controlsLabel = new Label(
                "Controles : [W / Z / Haut] Propulsion   [A / Q / D / Gauche / Droite] Rotation\n"
                        + "[Espace] Tirer   [T / Shift] Teleporter   [Echap] Retour au menu",
                skin
        );
        controlsLabel.setAlignment(Align.center);
        controlsLabel.setColor(new Color(0.65f, 0.85f, 1f, 1f));

        hostButton.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                launchHostAndConnect();
            }
        });

        joinButton.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                String host = hostField.getText().trim();
                connectTo(host.isEmpty() ? "127.0.0.1" : host);
            }
        });

        root.add(title).colspan(2).padBottom(8).row();
        root.add(subtitle).colspan(2).padBottom(32).row();

        root.add(new Label("Pseudo :", skin)).right().padRight(12).padBottom(10);
        root.add(nameField).width(280).height(38).padBottom(10).row();

        root.add(new Label("IP Serveur :", skin)).right().padRight(12).padBottom(10);
        root.add(hostField).width(280).height(38).padBottom(10).row();

        root.add(new Label("Port :", skin)).right().padRight(12).padBottom(24);
        root.add(portField).width(280).height(38).padBottom(24).row();

        Table buttonRow = new Table();
        buttonRow.add(hostButton).width(220).height(46).padRight(16);
        buttonRow.add(joinButton).width(220).height(46);
        root.add(buttonRow).colspan(2).padBottom(20).row();

        root.add(statusLabel).colspan(2).padBottom(28).row();
        root.add(controlsLabel).colspan(2);
    }

    private void launchHostAndConnect() {
        int port = parsePort();
        if (port <= 0) return;

        try {
            game.stopEmbeddedServer();
            GameServer server = new GameServer(port);
            server.start();
            game.setEmbeddedServer(server);
            connectTo("127.0.0.1");
        } catch (java.net.BindException e) {
            statusLabel.setText("Le port " + port + " est deja utilise : clique sur 'Rejoindre le serveur' ou change de port.");
        } catch (Exception e) {
            statusLabel.setText("Impossible de demarrer le serveur : " + e.getMessage());
        }
    }

    private void connectTo(String host) {
        int port = parsePort();
        if (port <= 0) return;

        String playerName = nameField.getText().trim();
        if (playerName.isEmpty()) {
            playerName = "Pilote";
        }

        NetworkClient client = new NetworkClient();
        try {
            client.connect(host, port, playerName);
            game.setScreen(new GameScreen(game, client));
        } catch (Exception e) {
            statusLabel.setText("Connexion impossible (" + host + ":" + port + ") : " + e.getMessage());
            game.stopEmbeddedServer();
        }
    }

    private int parsePort() {
        try {
            int port = Integer.parseInt(portField.getText().trim());
            if (port < 1 || port > 65535) throw new NumberFormatException();
            return port;
        } catch (NumberFormatException e) {
            statusLabel.setText("Port invalide (1 - 65535).");
            return -1;
        }
    }

    private Skin buildProgrammaticSkin() {
        Skin s = new Skin();
        Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pixmap.setColor(Color.WHITE);
        pixmap.fill();
        Texture whiteTex = new Texture(pixmap);
        pixmap.dispose();
        s.add("white", whiteTex);

        BitmapFont font = new BitmapFont();
        font.getData().setScale(1.1f);
        s.add("default-font", font);

        BitmapFont titleFont = new BitmapFont();
        titleFont.getData().setScale(2.1f);
        s.add("title-font", titleFont);

        s.add("default", new Label.LabelStyle(font, Color.WHITE));
        s.add("title", new Label.LabelStyle(titleFont, Color.CYAN));

        TextField.TextFieldStyle tfStyle = new TextField.TextFieldStyle();
        tfStyle.font = font;
        tfStyle.fontColor = Color.WHITE;
        tfStyle.background = s.newDrawable("white", new Color(0.14f, 0.17f, 0.25f, 1f));
        tfStyle.focusedBackground = s.newDrawable("white", new Color(0.20f, 0.26f, 0.38f, 1f));
        tfStyle.cursor = s.newDrawable("white", Color.CYAN);
        tfStyle.selection = s.newDrawable("white", new Color(0.2f, 0.5f, 0.8f, 0.6f));
        s.add("default", tfStyle);

        TextButton.TextButtonStyle btnStyle = new TextButton.TextButtonStyle();
        btnStyle.font = font;
        btnStyle.fontColor = Color.WHITE;
        btnStyle.up = s.newDrawable("white", new Color(0.16f, 0.38f, 0.62f, 1f));
        btnStyle.over = s.newDrawable("white", new Color(0.22f, 0.50f, 0.78f, 1f));
        btnStyle.down = s.newDrawable("white", new Color(0.12f, 0.28f, 0.46f, 1f));
        s.add("default", btnStyle);

        return s;
    }

    @Override
    public void render(float delta) {
        ScreenUtils.clear(0.03f, 0.04f, 0.09f, 1f);
        stage.act(delta);
        stage.draw();
    }

    @Override
    public void resize(int width, int height) {
        stage.getViewport().update(width, height, true);
    }

    @Override
    public void dispose() {
        if (stage != null) stage.dispose();
        if (skin != null) skin.dispose();
    }
}
