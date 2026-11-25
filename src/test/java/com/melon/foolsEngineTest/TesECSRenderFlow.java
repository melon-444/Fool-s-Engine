// foolsEngine - A custom 3D game engine in Java
// Copyright (C) 2026  melon_444
//
// This program is free software: you can redistribute it and/or modify
// it under the terms of the GNU General Public License as published by
// the Free Software Foundation, either version 3 of the License, or
// (at your option) any later version.
//
// This program is distributed in the hope that it will be useful,
// but WITHOUT ANY WARRANTY; without even the implied warranty of
// MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
// GNU General Public License for more details.
//
// You should have received a copy of the GNU General Public License
// along with this program.  If not, see <https://www.gnu.org/licenses/>.
package com.melon.foolsEngineTest;

import com.melon.foolsEngine.api.rendering.ui.UiDrawList;
import com.melon.foolsEngine.api.util.CursorMode;
import com.melon.foolsEngine.api.util.MeshImporter;
import com.melon.foolsEngine.api.util.SignalType;
import com.melon.foolsEngine.api.util.SparseSet;
import com.melon.foolsEngine.core.ECS.basicComponents.UiComponent;

import com.melon.foolsEngine.api.input.*;
import com.melon.foolsEngine.api.rendering.render.RenderFrame;
import com.melon.foolsEngine.api.rendering.render.RenderScene;
import com.melon.foolsEngine.api.rendering.render.RenderTarget;
import com.melon.foolsEngine.api.rendering.shader.ShaderPass;
import com.melon.foolsEngine.api.rendering.resource.*;
import com.melon.foolsEngine.api.rendering.resource.texture.Texture;
import com.melon.foolsEngine.api.rendering.resource.texture.TextureManager;
import com.melon.foolsEngine.api.rendering.shader.BuiltinShaders;
import com.melon.foolsEngine.api.rendering.shader.ShaderProgram;
import com.melon.foolsEngine.api.windows.Window;
import com.melon.foolsEngine.api.windows.WindowsManager;
import com.melon.foolsEngine.core.ECS.basicComponents.*;
import com.melon.foolsEngine.core.ECS.system.ServerSystem;
import com.melon.foolsEngine.core.FoolsEngine;
import com.melon.foolsEngine.core.ECS.system.ShadowPassCollector;
import com.melon.foolsEngine.core.annotation.EventBusSubscriber;
import com.melon.foolsEngine.core.bootstrap.EngineBoot;
import com.melon.foolsEngine.core.events.Event;
import com.melon.foolsEngine.core.world.SystemScheduler;
import com.melon.foolsEngine.backend.OpenGL.imgui.ImGuiDebugOverlay;
import com.melon.foolsEngine.api.util.logger.LogLevel;
import com.melon.foolsEngine.api.util.logger.Logger;
import org.joml.*;
import org.joml.Math;

import java.nio.file.Path;
import java.util.HashMap;

@EventBusSubscriber
public class TesECSRenderFlow {
    static FoolsEngine foolsEngine;
    private static final int SHADOW_MAP_SIZE = Integer.getInteger("foolsEngine.test.shadowMapSize", 2048);
    private static final int MAX_SHADOW_LAYERS = LightEnvironment.DEFAULT_MAX_LIGHTS;
    private static final float SPOT_SHADOW_NEAR = 0.1f;

    private static final Logger TESTLOGGER = new Logger();

    private static final class LookDirUpdateEvent extends Event {
        public final Vector3f lookDir;
        public LookDirUpdateEvent(Vector3f lookDir) {
            this.lookDir = new  Vector3f(lookDir);
        }
    }

    private static final class CameraMovementSystem extends ServerSystem<Void> {

        private final Window win = INSTANCE.mainWindow;
        private final InputManager input;
        private final Action moveForward   = Action.of(SignalType.BUTTON);
        private final Action moveBackward  = Action.of(SignalType.BUTTON);
        private final Action moveLeft      = Action.of(SignalType.BUTTON);
        private final Action moveRight     = Action.of(SignalType.BUTTON);
        private final Action moveUp        = Action.of(SignalType.BUTTON);
        private final Action moveDown      = Action.of(SignalType.BUTTON);
        private final Action lookDelta     = Action.of(SignalType.AXIS_2DDel);

        private final SparseSet<TransformComponent> camTrans;
        private final SparseSet<CameraComponent> cameras;

        private float yaw;
        private float pitch;

        private static final float MOVE_SPEED = 5.0f;
        private static final float LOOK_SENSITIVITY = 1.0f;

        private final Vector3f worldUp   = new Vector3f(0, 1, 0);
        private final Vector3f lookDir   = new Vector3f();
        private final Vector3f right     = new Vector3f();
        private final Vector3f tmpMove   = new Vector3f();

        {
            requiredComponents.add(CameraComponent.class);
            requiredComponents.add(TransformComponent.class);
        }

        CameraMovementSystem(FoolsEngine engine) {
            super(engine, null);
            input = getService(InputManager.class);
            cameras = getSparseSet(CameraComponent.class);
            camTrans = getSparseSet(TransformComponent.class);
            input.bind(input.getKeyboard(), FoolsEngineKeyCode.W,      moveForward);
            input.bind(input.getKeyboard(), FoolsEngineKeyCode.S,      moveBackward);
            input.bind(input.getKeyboard(), FoolsEngineKeyCode.A,      moveLeft);
            input.bind(input.getKeyboard(), FoolsEngineKeyCode.D,      moveRight);
            input.bind(input.getKeyboard(), FoolsEngineKeyCode.SPACE,       moveUp);
            input.bind(input.getKeyboard(), FoolsEngineKeyCode.LEFT_SHIFT,  moveDown);
            input.bind(input.getMouse(),    FoolsEngineKeyCode.CURSOR, lookDelta);
        }

        @Override
        public void update(float dt, Void unused) {
            TransformComponent ctx = null;
            for(int entity:entities){
                CameraComponent camera = cameras.get(entity);
                TransformComponent trans = camTrans.get(entity);
                if(camera.isMainCam) {
                    ctx = trans;
                    break;
                }
            }
            if(ctx == null) throw new NullPointerException("TransformComponent is null.");

            Vector2f mouseDelta = win.getCursorMode() == CursorMode.DISABLED
                    ? input.getFixedActionAxis2DDelta(lookDelta)
                    : new Vector2f(0.0f);
            boolean transformChanged = false;
            if (mouseDelta.lengthSquared() > 0.0f) {
                yaw   -= mouseDelta.x * LOOK_SENSITIVITY;
                pitch -= mouseDelta.y * LOOK_SENSITIVITY;
                pitch = Math.min(89.5f, Math.max(-89.5f, pitch));

                ctx.getRotation().identity();
                ctx.getRotation().rotateY(Math.toRadians(yaw));
                ctx.getRotation().rotateX(Math.toRadians(pitch));
                transformChanged = true;
            }

            lookDir.set(
                    -(float) Math.sin(Math.toRadians(yaw)) * Math.cos(Math.toRadians(pitch)),
                    Math.sin(Math.toRadians(pitch)),
                    -(float) Math.cos(Math.toRadians(yaw)) * Math.cos(Math.toRadians(pitch))
            ).normalize();

            TesECSRenderFlow.lookDir.set(lookDir);

            right.set(lookDir).cross(worldUp).normalize();

            tmpMove.set(0);
            if (input.isFixedActionDown(moveForward))  tmpMove.add(lookDir);
            if (input.isFixedActionDown(moveBackward)) tmpMove.sub(lookDir);
            if (input.isFixedActionDown(moveRight))    tmpMove.add(right);
            if (input.isFixedActionDown(moveLeft))     tmpMove.sub(right);
            if (input.isFixedActionDown(moveUp))       tmpMove.add(worldUp);
            if (input.isFixedActionDown(moveDown))     tmpMove.sub(worldUp);

            if (tmpMove.lengthSquared() > 1e-12f) {
                tmpMove.normalize().mul(MOVE_SPEED * dt);
                ctx.getPosition().add(tmpMove);
                transformChanged = true;
            }
            if (transformChanged) {
                ctx.markDirty();
            }
        }
    }

    public static void main(String[] args) {
        Thread engineThread = new Thread(() -> {run(args);});
        engineThread.setName("EngineMain");
        engineThread.start();
    }

    private static Vector3f lookDir = new Vector3f(0.0f, 0.0f, 0.0f);

    public static void run(String[] args) {
        foolsEngine = EngineBoot.create(20000000, 100, 2560, 1600, false, LogLevel.DEBUG);

        WindowsManager manager = foolsEngine.serviceFactory.getWindowsManager();
        Window win = foolsEngine.mainWindow;
        win.setTitle("TesECSRenderFlow - B: Toggle Whiteboard");
        win.setSize(2048, 1536);

        Mesh dragonMesh = foolsEngine.serviceFactory.getMesh();
        dragonMesh.upload(MeshImporter.load(Path.of("src/test/resources/shaders/model/dragon.obj"))
                .parts().getFirst().mesh());

        BuiltinShaders builtinShaders =
                BuiltinShaders.load(foolsEngine.serviceFactory);
        ShaderProgram shader = builtinShaders.main();
        ShaderProgram depthShader = builtinShaders.shadowDepth();
        Material depthMaterial = new Material(depthShader);

        Material material = new Material(shader);
        Texture texture = foolsEngine.serviceFactory.getTexture();
        texture.upload(Path.of("src/test/resources/textures/test2.png"));
        material.set("textureSampler", texture);

        TextureManager textureManager = foolsEngine.serviceFactory.createTextureManager(256, 256, 64);
        Texture arrayTexture = textureManager.upload(Path.of("src/test/resources/textures/test2.png"));
        Material arrayMaterial = new Material(shader);
        arrayMaterial.set("textureSampler", arrayTexture);

        Vector3f origin = new Vector3f(0, 0, 5);
        float modelTop = dragonMesh.getAABB()[4];
        var white = UiDrawList.Color.WHITE;
        var statusWidgets = new HashMap<Integer, UiComponent>();
        var statusFrame = java.util.List.of(
                new UiDrawList.Quad(-24, -12, 48, 1, white, 0),
                new UiDrawList.Quad(-24, -1, 48, 1, white, 0),
                new UiDrawList.Quad(-24, -11, 1, 10, white, 0),
                new UiDrawList.Quad(23, -11, 1, 10, white, 0));
        for (int i = 0; i < 10; i++) {
            for (int j = 0; j < 10; j++) {
                for(int k=0;k<10;k++){
                    Material mat = (i % 2 == 0) ? arrayMaterial : material;
                    Vector3f pos = new Vector3f(origin).add(3 * i, 5*k, 2 * j);
                    int entity = foolsEngine.entityFactory.createModelEntity(
                            dragonMesh, mat, pos, new Quaternionf(), new Vector3f(0.1f, 0.1f, 0.1f));
                    var status = new UiComponent(statusFrame.getFirst());
                    status.setQuads(statusFrame);
                    status.followTransform = true;
                    status.offsetY = modelTop;
                    status.hitId = entity;
                    status.hitBounds = new UiDrawList.Quad(-24, -12, 48, 12, white, 0);
                    statusWidgets.put(entity, status);
                    foolsEngine.entityManager.bindComponent(entity, status);
                }
            }
        }

        java.util.List<Integer> lightEntities = new java.util.ArrayList<>();

        Vector3f cameraPos = new Vector3f(0, 0, 12);
        TransformComponent cameraTransform = foolsEngine.entityFactory.createCamera(cameraPos);

        win.show();
        RenderFrame frame = foolsEngine.frame;
        foolsEngine.entityFactory.createShaderPass(
                0,
                ShaderPass.core()
                        .colorOps(
                                ShaderPass.LoadOp.CLEAR,
                                ShaderPass.StoreOp.STORE)
                        .depthOps(
                                ShaderPass.LoadOp.CLEAR,
                                ShaderPass.StoreOp.STORE)
                        .build());


        var imGuiRenderer = foolsEngine.serviceFactory.createImGuiLayer(win);
        ImGuiDebugOverlay debugOverlay = new ImGuiDebugOverlay();

        foolsEngine.systemManager.registerSystem(ShadowPassCollector.class);
        int lightEnvEntity = foolsEngine.entityFactory.createLightEnvironment();
        LightEnvironment lightEnv = ((LightEnvComponent)foolsEngine.componentManager.getComponentMap().get(LightEnvComponent.class).get(lightEnvEntity)).env;
        lightEnv.setAmbient(0.08f, 0.08f, 0.08f);
        lightEnv.setShadowMapSize(SHADOW_MAP_SIZE);

        RenderTarget shadowArray = foolsEngine.serviceFactory.createRenderTarget(
                SHADOW_MAP_SIZE, SHADOW_MAP_SIZE, RenderTarget.TARGET_DEPTH, MAX_SHADOW_LAYERS);
        lightEnv.enableShadows(shadowArray, depthMaterial, MAX_SHADOW_LAYERS);

        int textureMgrEntity = foolsEngine.entityManager.createEntity();
        foolsEngine.entityManager.bindComponent(textureMgrEntity,
                new TextureManagerComponent(textureManager));

        SystemScheduler scheduler = foolsEngine.systemScheduler;
        RenderScene scene = scheduler.getScene();
        scene.setBackGroundColor(lightEnv.getAmbient().x, lightEnv.getAmbient().y, lightEnv.getAmbient().z, 1.0f);

        InputManager input = foolsEngine.serviceFactory.createInputManager(win);
        scheduler.manageInput(input);
        win.setCursorMode(CursorMode.DISABLED);

        Action spawnDirLight = Action.of(SignalType.BUTTON);
        Action spawnPointLight = Action.of(SignalType.BUTTON);
        Action spawnSpotLight = Action.of(SignalType.BUTTON);
        Action clearLights = Action.of(SignalType.BUTTON);
        Action ambientUp = Action.of(SignalType.BUTTON);
        Action ambientDown = Action.of(SignalType.BUTTON);
        Action exit = Action.of(SignalType.BUTTON);
        Action spawnShadowDirLight = Action.of(SignalType.BUTTON);
        Action spawnShadowSpotLight = Action.of(SignalType.BUTTON);
        Action switchMouseMode = Action.of(SignalType.BUTTON);
        Action switchDebugWindow = Action.of(SignalType.BUTTON);
        Action switchFullscreen = Action.of(SignalType.BUTTON);
        Action toggleWhiteboard = Action.of(SignalType.BUTTON);

        input.bind(input.getKeyboard(), FoolsEngineKeyCode.J, ambientUp);
        input.bind(input.getKeyboard(), FoolsEngineKeyCode.K, ambientDown);

        input.bind(input.getKeyboard(), FoolsEngineKeyCode.P, spawnDirLight);
        input.bind(input.getKeyboard(), FoolsEngineKeyCode.O, spawnPointLight);
        input.bind(input.getKeyboard(), FoolsEngineKeyCode.I, spawnSpotLight);
        input.bind(input.getKeyboard(), FoolsEngineKeyCode.L, clearLights);
        input.bind(input.getKeyboard(), FoolsEngineKeyCode.COMMA, spawnShadowDirLight);
        input.bind(input.getKeyboard(), FoolsEngineKeyCode.N, spawnShadowSpotLight);
        input.bind(input.getKeyboard(), FoolsEngineKeyCode.ESC, exit);

        input.bind(input.getKeyboard(), FoolsEngineKeyCode.C, switchDebugWindow);
        input.bind(input.getKeyboard(), FoolsEngineKeyCode.F11, switchFullscreen);
        input.bind(input.getKeyboard(), FoolsEngineKeyCode.B, toggleWhiteboard);

        input.bind(input.getMouse(), FoolsEngineKeyCode.MOUSE_RIGHT, switchMouseMode);

        foolsEngine.registerService(InputManager.class, input);
        foolsEngine.systemManager.registerSystem(CameraMovementSystem.class);

        boolean renderDebug = false;
        boolean showWhiteboard = false;
        String closeWhiteboard = "close-whiteboard";
        Integer selectedStatus = null;
        var ui = scheduler.uiInteraction();
        var board = new UiDrawList.Quad(24, 24, 320, 180, white, 100);
        var closeButton = new UiDrawList.Quad(308, 32, 28, 28, white, 101);
        var selectedFrame = statusFrame.stream().map(quad -> new UiDrawList.Quad(
                quad.x(), quad.y(), quad.width(), quad.height(),
                new UiDrawList.Color(0.2f, 1, 0.4f, 1), quad.layer())).toList();

        java.util.Random rng = new java.util.Random();
        long lastTime = System.nanoTime();

        while (!win.shouldClose()) {
            long currentTime = System.nanoTime();
            float deltaTime = (currentTime - lastTime) / 1e9f;
            lastTime = currentTime;

            long updateStartNs = System.nanoTime();
            if (showWhiteboard) {
                var draw = scheduler.getScene().ui();
                draw.submit(board);
                draw.blockPointer(board);
                float shade = ui.isPressed(closeWhiteboard) ? 0.3f : ui.isHovered(closeWhiteboard) ? 0.55f : 0.78f;
                draw.rectangle(308, 32, 28, 28, new UiDrawList.Color(shade, shade, shade, 1), 101);
                draw.rectangle(315, 45, 14, 2, white, 102);
                draw.hitRegion(closeWhiteboard, closeButton);
            }
            scheduler.update();
            long updateElapsedNs = System.nanoTime() - updateStartNs;
            float updateTimeMs = updateElapsedNs / 1e6f;
            foolsEngine.LOGGER.trace("renderStart:%d, renderTimeMs:%f",updateStartNs, updateTimeMs);
            scheduler.updateUiPointer(win.getPointerState());
            if (ui.isClicked(closeWhiteboard)) {
                showWhiteboard = false;
            }
            if (ui.hit() instanceof Integer target && ui.isClicked(target)) {
                if (selectedStatus != null) statusWidgets.get(selectedStatus).setQuads(statusFrame);
                selectedStatus = target;
                statusWidgets.get(target).setQuads(selectedFrame);
            }
            if (input.isActionPressed(toggleWhiteboard)) {
                showWhiteboard = !showWhiteboard;
                if (showWhiteboard) win.setCursorMode(CursorMode.NORMAL);
            }

            if (renderDebug) {
                scheduler.additionalRenderTask(() -> {
                    imGuiRenderer.beginFrame();
                    Vector3f cp = cameraTransform.getPosition();
                    debugOverlay.render(scene, deltaTime, updateTimeMs,
                            cp, 0, 0, frame.getDrawCallCount());
                    imGuiRenderer.endFrame();
                });
            } else {
                scheduler.additionalRenderTask(() -> {});
            }

            if (input.isActionDown(exit)) {
                break;
            }
            //TESTLOGGER.trace(lookDir.toString());
            if (input.isActionPressed(spawnDirLight)) {
                Vector3f color = new Vector3f(rng.nextFloat(), rng.nextFloat(), rng.nextFloat());
                lightEntities.add(foolsEngine.entityFactory.createLightEntity(
                        new LightComponent(color, new Vector3f(lookDir))));
            }
            if (input.isActionPressed(spawnPointLight)) {
                Vector3f color = new Vector3f(rng.nextFloat(), rng.nextFloat(), rng.nextFloat());
                lightEntities.add(foolsEngine.entityFactory.createLightEntity(
                        new LightComponent(color, new Vector3f(lookDir),
                                new Vector3f(cameraTransform.getPosition()))));
            }
            if (input.isActionPressed(spawnSpotLight)) {
                Vector3f color = new Vector3f(rng.nextFloat(), rng.nextFloat(), rng.nextFloat());
                lightEntities.add(foolsEngine.entityFactory.createLightEntity(
                        new LightComponent(color, new Vector3f(lookDir),
                                new Vector3f(cameraTransform.getPosition()), 10f, 10f)));
            }
            if (input.isActionPressed(clearLights)) {
                for (int eid : lightEntities) {
                    foolsEngine.entityManager.destroyEntity(eid);
                }
                lightEntities.clear();
                lightEnv.clear();
            }
            if (input.isActionPressed(ambientUp)) {
                lightEnv.getAmbient().mul(1.1f);
                scene.setBackGroundColor(lightEnv.getAmbient().x, lightEnv.getAmbient().y, lightEnv.getAmbient().z, 1.0f);
            }
            if (input.isActionPressed(ambientDown)) {
                lightEnv.getAmbient().mul(0.9f);
                scene.setBackGroundColor(lightEnv.getAmbient().x, lightEnv.getAmbient().y, lightEnv.getAmbient().z, 1.0f);
            }
            if (input.isActionPressed(spawnShadowDirLight)) {
                Vector3f color = new Vector3f(rng.nextFloat(), rng.nextFloat(), rng.nextFloat());
                LightComponent LightComp =
                        new LightComponent(color, new Vector3f(lookDir));
                LightComp.castsShadow = true;
                lightEntities.add(foolsEngine.entityFactory.createLightEntity(LightComp));
            }
            if (input.isActionPressed(spawnShadowSpotLight)) {
                Vector3f color = new Vector3f(rng.nextFloat(), rng.nextFloat(), rng.nextFloat());
                LightComponent LightComp =
                        new LightComponent(color, new Vector3f(lookDir),
                                new Vector3f(cameraTransform.getPosition()), 10f, 10f);
                LightComp.castsShadow = true;
                LightComp.shadowNear = SPOT_SHADOW_NEAR;
                LightComp.intensity = 2.0f;
                lightEntities.add(foolsEngine.entityFactory.createLightEntity(LightComp));
            }
            if (input.isActionPressed(switchMouseMode)) {
                if (win.getCursorMode() == CursorMode.DISABLED)
                    win.setCursorMode(CursorMode.NORMAL);
                else
                    win.setCursorMode(CursorMode.DISABLED);
            }

            if (input.isActionPressed(switchDebugWindow)) {
                renderDebug = !renderDebug;
            }

            if (input.isActionPressed(switchFullscreen)) {
                win.setFullscreen(!win.isFullscreen());
                input.getMouse().flushDeltas();
            }

        }

        imGuiRenderer.close();
        shader.destroy();
        depthShader.destroy();
        lightEnv.destroy();
        scheduler.shutdown();
        manager.destroyWindow(win, true);
    }

}
