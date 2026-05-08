package com.badrouabid.game;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Animation;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.github.czyzby.websocket.WebSocket;
import com.github.czyzby.websocket.WebSocketListener;
import com.github.czyzby.websocket.WebSockets;

public class Main extends ApplicationAdapter {

    private static final float MIN_VIRTUAL_WIDTH = 800;
    private static final float MIN_VIRTUAL_HEIGHT = 480;

    // Animación y Texturas
    Animation<TextureRegion> slimeCaminar;
    Texture slimeSheet;
    float stateTime;
    boolean mirandoIzquierda = false;
    boolean moviendose = false;
    Texture textureFondo;
    TextureRegion regionFondo;

    // Posición y Comunicación
    float posicionMapaX = 0;
    float posicionMapaY = 0;
    float lastSentX, lastSentY;
    float timeSinceLastSend = 0f;
    WebSocket ws;

    SpriteBatch spriteBatch;
    OrthographicCamera camera;
    Viewport viewport;

    // Joystick Virtual
    private Rectangle leftRect, rightRect, upRect, downRect;
    private Vector3 touchPos = new Vector3();
    // IDs únicos para evitar conflictos
    private static final int IDLE = 0, LEFT = 1, RIGHT = 2, UP = 3, DOWN = 4;
    private boolean faceRight = true;
    @Override
    public void create() {
        spriteBatch = new SpriteBatch();
        camera = new OrthographicCamera();
        viewport = new ExtendViewport(MIN_VIRTUAL_WIDTH, MIN_VIRTUAL_HEIGHT, camera);

        // Definición de zonas del Joystick basadas en el tamaño virtual
        leftRect  = new Rectangle(0, 0, MIN_VIRTUAL_WIDTH * 0.3f, MIN_VIRTUAL_HEIGHT);
        rightRect = new Rectangle(MIN_VIRTUAL_WIDTH * 0.7f, 0, MIN_VIRTUAL_WIDTH * 0.3f, MIN_VIRTUAL_HEIGHT);
        upRect    = new Rectangle(MIN_VIRTUAL_WIDTH * 0.3f, MIN_VIRTUAL_HEIGHT * 0.5f, MIN_VIRTUAL_WIDTH * 0.4f, MIN_VIRTUAL_HEIGHT * 0.5f);
        downRect  = new Rectangle(MIN_VIRTUAL_WIDTH * 0.3f, 0, MIN_VIRTUAL_WIDTH * 0.4f, MIN_VIRTUAL_HEIGHT * 0.5f);

        // Carga de texturas
        textureFondo = new Texture(Gdx.files.internal("forest-map.jpg"));
        textureFondo.setWrap(Texture.TextureWrap.MirroredRepeat, Texture.TextureWrap.MirroredRepeat);
        regionFondo = new TextureRegion(textureFondo);
        slimeSheet = new Texture(Gdx.files.internal("Slime.png"));

        // Configuración Animación Slime
        int anchoFrame = slimeSheet.getWidth() / 5;
        int altoFrame = slimeSheet.getHeight() / 2;
        TextureRegion[][] tmp = TextureRegion.split(slimeSheet, anchoFrame, altoFrame);
        TextureRegion[] framesCaminar = new TextureRegion[5];
        for(int i=0; i<5; i++) framesCaminar[i] = tmp[1][i];

        slimeCaminar = new Animation<TextureRegion>(0.08f, framesCaminar);

        // Conexión WebSocket
        connectSocket();
    }

    private void connectSocket() {

        String host = "localhost";

        if (Gdx.app.getType() == Application.ApplicationType.Android) {
            host = "10.0.2.2";
        }

        ws = WebSockets.newSocket(
            WebSockets.toWebSocketUrl(host, 8888)
        );

        ws.setSendGracefully(false);

        ws.addListener(new MyWSListener());
        ws.connect();
    }

    @Override
    public void render() {
        Gdx.gl.glClearColor(0, 0, 0, 1);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);

        handleInput();
        updateLogic();
        draw();
    }

    private void handleInput() {
        float delta = Gdx.graphics.getDeltaTime();
        float velocidad = 200 * delta;
        moviendose = false;

        // 1. Control por Teclado
        if (Gdx.input.isKeyPressed(Input.Keys.RIGHT)) move(velocidad, 0, false);
        else if (Gdx.input.isKeyPressed(Input.Keys.LEFT)) move(-velocidad, 0, true);

        if (Gdx.input.isKeyPressed(Input.Keys.UP)) move(0, -velocidad, mirandoIzquierda);
        else if (Gdx.input.isKeyPressed(Input.Keys.DOWN)) move(0, velocidad, mirandoIzquierda);

        // 2. Control por Joystick Virtual (Pantalla táctil)
        for (int i = 0; i < 5; i++) {
            if (Gdx.input.isTouched(i)) {
                touchPos.set(Gdx.input.getX(i), Gdx.input.getY(i), 0);
                viewport.unproject(touchPos);

                if (leftRect.contains(touchPos.x, touchPos.y)) move(-velocidad, 0, true);
                if (rightRect.contains(touchPos.x, touchPos.y)) move(velocidad, 0, false);
                if (upRect.contains(touchPos.x, touchPos.y)) move(0, -velocidad, mirandoIzquierda);
                if (downRect.contains(touchPos.x, touchPos.y)) move(0, velocidad, mirandoIzquierda);
            }
        }
    }

    private void move(float x, float y, boolean izq) {
        posicionMapaX += x;
        posicionMapaY += y;
        mirandoIzquierda = izq;
        moviendose = true;
    }

    private void updateLogic() {
        float delta = Gdx.graphics.getDeltaTime();

        if (moviendose) stateTime += delta;
        else stateTime = 0f;

        timeSinceLastSend += delta;

        // Envío de posición al servidor (WebSocket)
        boolean moved = Math.abs(posicionMapaX - lastSentX) > 1f || Math.abs(posicionMapaY - lastSentY) > 1f;
        if (moved || timeSinceLastSend >= 1.0f) {
            if (ws != null && ws.isOpen()) {
                String jsonPos = "{\"x\":" + (int)posicionMapaX + ", \"y\":" + (int)posicionMapaY + "}";
                ws.send(jsonPos);
            }
            lastSentX = posicionMapaX;
            lastSentY = posicionMapaY;
            timeSinceLastSend = 0;
        }
    }

    private void draw() {
        float anchoMundo = viewport.getWorldWidth();
        float altoMundo = viewport.getWorldHeight();
        regionFondo.setRegion((int)posicionMapaX, (int)posicionMapaY, (int)anchoMundo, (int)altoMundo);

        camera.update();
        spriteBatch.setProjectionMatrix(camera.combined);
        spriteBatch.begin();

        // Fondo
        spriteBatch.draw(regionFondo, 0, 0, anchoMundo, altoMundo);

        // Slime
        TextureRegion currentFrame = slimeCaminar.getKeyFrame(stateTime, true);
        float origenX = currentFrame.getRegionWidth() / 2f;
        float origenY = currentFrame.getRegionHeight() / 2f;
        float escalaX = mirandoIzquierda ? -3.0f : 3.0f;

        spriteBatch.draw(currentFrame,
            (anchoMundo / 2f) - origenX, (altoMundo / 2f) - origenY,
            origenX, origenY,
            currentFrame.getRegionWidth(), currentFrame.getRegionHeight(),
            escalaX, 3.0f, 0);

        spriteBatch.end();
    }

    @Override
    public void resize(int width, int height) {
        viewport.update(width, height, true);
    }

    @Override
    public void dispose() {
        spriteBatch.dispose();
        slimeSheet.dispose();
        textureFondo.dispose();
        if (ws != null) ws.close();
    }
}

class MyWSListener implements WebSocketListener {

    @Override
    public boolean onOpen(WebSocket webSocket) {
        System.out.println("Opening...");
        return false;
    }

    @Override
    public boolean onClose(WebSocket webSocket, int closeCode, String reason) {
        System.out.println("Closing...");
        return false;
    }

    @Override
    public boolean onMessage(WebSocket webSocket, String packet) {
        System.out.println("Message:"+packet);
        return false;
    }

    @Override
    public boolean onMessage(WebSocket webSocket, byte[] packet) {
        System.out.println("Message:"+packet);
        return false;
    }

    @Override
    public boolean onError(WebSocket webSocket, Throwable error) {
        System.out.println("ERROR:"+error.toString());
        return false;
    }
}

