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
package com.melon.foolsEngine.core.world;

import com.melon.foolsEngine.api.input.InputManager;
import com.melon.foolsEngine.api.rendering.render.GraphicsContext;
import com.melon.foolsEngine.api.rendering.render.RenderFrame;
import com.melon.foolsEngine.api.rendering.render.RenderScene;
import com.melon.foolsEngine.api.rendering.ui.UiInteraction;
import com.melon.foolsEngine.api.windows.Window;
import com.melon.foolsEngine.core.ECS.system.ClientSystem;
import com.melon.foolsEngine.core.ECS.system.ServerSystem;
import com.melon.foolsEngine.core.ECS.system.System;
import com.melon.foolsEngine.core.events.EventBus;
import com.melon.foolsEngine.core.events.builtInEvents.PostRenderEvent;
import com.melon.foolsEngine.core.events.builtInEvents.PreRenderEvent;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public class SystemScheduler {

    private static final long FIXED_DT_NS = 16_666_667L;
    private static final float FIXED_DT_S = FIXED_DT_NS * 1e-9f;
    private static final int MAX_FRAME_CATCHUP = 5;

    private record ServerEntry(ServerSystem<?> system, Object ctx) {}
    private record ServerWave(List<ServerEntry> entries) {}

    private final List<ClientSystem> clientSystems = new ArrayList<>();
    private final List<ServerEntry> serverEntries = new ArrayList<>();
    private final SystemManager systemManager;
    private List<System<?>> scheduledSystems = List.of();

    private List<ServerWave> serverPlan;
    private boolean serverPlanDirty = true;

    private final ExecutorService workerPool;
    private final RenderFrame frame;
    private final GraphicsContext ctx;
    private final boolean headless;

    private Runnable additionalRenderTask;

    private RenderScene sceneFront;
    private RenderScene sceneBack;
    private final UiInteraction uiInteraction = new UiInteraction();

    public UiInteraction uiInteraction() { return uiInteraction; }

    /** Dispatches a backend-provided window pointer snapshot. */
    public void updateUiPointer(Window.PointerState pointer) {
        updateUiPointer(pointer.x(), pointer.y(), pointer.primaryDown(), pointer.available());
    }

    /** Dispatches pointer input against the last rendered scene. */
    public void updateUiPointer(float x, float y, boolean primaryDown, boolean focused) {
        if (!headless) {
            uiInteraction.update(sceneFront.ui(), x, y, primaryDown, focused);
        }
    }

    private long accumulatorNs;
    private long lastFrameNs = java.lang.System.nanoTime();
    private final AtomicInteger simulationPauses = new AtomicInteger();
    private final AtomicInteger gameplayInputCaptures = new AtomicInteger();

    public interface MenuScope extends AutoCloseable {
        @Override void close();
    }

    /**
     * Stops client-hosted fixed-step simulation until all pause scopes close.
     * UI collection, rendering and window events keep running.
     */
    public MenuScope pauseLocalSimulation() {
        if (headless) {
            throw new IllegalStateException("Local menu pause requires a client scheduler");
        }
        return hold(simulationPauses);
    }

    public boolean isLocalSimulationPaused() {
        return simulationPauses.get() > 0;
    }

    /** Holds gameplay input while menu input continues. Gameplay code checks the flag before applying controls. */
    public MenuScope captureGameplayInput() {
        return hold(gameplayInputCaptures);
    }

    public boolean isGameplayInputCaptured() {
        return gameplayInputCaptures.get() > 0;
    }

    private static MenuScope hold(AtomicInteger count) {
        count.incrementAndGet();
        AtomicBoolean released = new java.util.concurrent.atomic.AtomicBoolean();
        return () -> {
            if (released.compareAndSet(false, true)) {
                count.decrementAndGet();
            }
        };
    }

    private boolean simulationWasPaused;

    public SystemScheduler(SystemManager systemManager) {
        this(null, null, systemManager);
    }

    public SystemScheduler(RenderFrame frame, GraphicsContext ctx, SystemManager systemManager) {
        this.systemManager = Objects.requireNonNull(systemManager, "systemManager");
        this.frame = frame;
        this.ctx = ctx;
        this.headless = (frame == null || ctx == null);

        int workers = Math.max(1, Runtime.getRuntime().availableProcessors() - 1);
        workerPool = Executors.newFixedThreadPool(workers, r -> {
            Thread t = new Thread(r, "FoolsEngine-Logic-" + r.hashCode() % 100);
            t.setDaemon(true);
            return t;
        });

        if (!headless) {
            sceneFront = new RenderScene();
            sceneBack = new RenderScene();
            sceneFront.setBackGroundColor(0.1f, 0.1f, 0.12f, 1.0f);
            sceneBack.setBackGroundColor(0.1f, 0.1f, 0.12f, 1.0f);
        }

    }

    private void refreshSchedule(List<System<?>> systems) {
        if (systems == scheduledSystems) return;
        clientSystems.clear();
        serverEntries.clear();
        for (System<?> system : systems) {
            if (system instanceof ClientSystem client) {
                clientSystems.add(client);
            } else if (system instanceof ServerSystem<?> server) {
                serverEntries.add(new ServerEntry(server, server.getContext()));
            }
        }
        clientSystems.sort(Comparator.comparingInt(ClientSystem::collectionOrder));
        scheduledSystems = systems;
        serverPlanDirty = true;
    }

    public boolean isHeadless() {
        return headless;
    }

    public void additionalRenderTask(Runnable task) {
        this.additionalRenderTask = task;
    }

    // ── ServerSystem DAG / Wave ──

    private void buildServerPlan() {
        List<ServerEntry> entries = List.copyOf(serverEntries);
        if (entries.isEmpty()) {
            serverPlan = List.of();
            serverPlanDirty = false;
            return;
        }

        int n = entries.size();
        Map<Class<?>, Integer> byClass = new HashMap<>();
        for (int i = 0; i < n; i++) byClass.put(entries.get(i).system.getClass(), i);

        int[] inDegree = new int[n];
        Map<Integer, Set<Integer>> reverse = new HashMap<>();
        for (int i = 0; i < n; i++) reverse.put(i, new HashSet<>());

        for (int i = 0; i < n; i++) {
            ServerSystem<?> s = entries.get(i).system;
            for (Class<? extends ServerSystem<?>> depClass : s.dependencies()) {
                Integer depIdx = byClass.get(depClass);
                if (depIdx == null) {
                    throw new IllegalStateException(
                        "ServerSystem " + s.getClass().getSimpleName()
                        + " depends on unregistered system: " + depClass.getSimpleName());
                }
                if (depIdx == i) {
                    throw new IllegalStateException(
                        "ServerSystem " + s.getClass().getSimpleName()
                        + " declares a self-dependency");
                }
                if (reverse.get(depIdx).add(i)) {
                    inDegree[i]++;
                }
            }
        }

        List<ServerWave> waves = new ArrayList<>();
        boolean[] placed = new boolean[n];
        int placedCount = 0;

        while (placedCount < n) {
            List<ServerEntry> wave = new ArrayList<>();
            List<Integer> justPlaced = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                if (!placed[i] && inDegree[i] == 0) {
                    wave.add(entries.get(i));
                    placed[i] = true;
                    placedCount++;
                    justPlaced.add(i);
                }
            }
            if (wave.isEmpty()) {
                StringBuilder sb = new StringBuilder("Circular dependency among ServerSystems:");
                for (int i = 0; i < n; i++) {
                    if (!placed[i]) {
                        sb.append("\n  ").append(entries.get(i).system.getClass().getSimpleName())
                          .append(" remaining in-degree=").append(inDegree[i]);
                    }
                }
                throw new IllegalStateException(sb.toString());
            }
            waves.add(new ServerWave(List.copyOf(wave)));
            for (int p : justPlaced) {
                for (int dependent : reverse.get(p)) {
                    inDegree[dependent]--;
                }
            }
        }

        this.serverPlan = List.copyOf(waves);
        this.serverPlanDirty = false;
    }

    // ── main update ──
    private InputManager inputManager;

    /** Opts into frame sampling and fixed-step button state. Call on the update thread. */
    public void manageInput(InputManager inputManager) {
        this.inputManager = inputManager;
    }

    public void update() {
        systemManager.beginUpdate();
        try {
            updateFrame();
        } finally {
            systemManager.endUpdate();
        }
    }

    private void updateFrame() {
        EventBus systemBus = EventBus.get("SystemBus");
        if (systemBus != null) systemBus.process();
        refreshSchedule(systemManager.beginRunningSystems());

        long now = java.lang.System.nanoTime();
        long elapsed = now - lastFrameNs;
        lastFrameNs = now;

        boolean paused = isLocalSimulationPaused();
        InputManager input = inputManager;
        if (input != null) input.sampleFrame(!paused && !isGameplayInputCaptured());
        if (paused) {
            accumulatorNs = 0;
        } else if (!simulationWasPaused) {
            accumulatorNs += Math.min(elapsed, FIXED_DT_NS * MAX_FRAME_CATCHUP);
        }
        simulationWasPaused = paused;

        while (accumulatorNs >= FIXED_DT_NS) {
            if (serverPlanDirty) buildServerPlan();
            if (input != null) input.beginFixedStep(!isGameplayInputCaptured());
            try {
                runServerWaves(FIXED_DT_S);
            } finally {
                if (input != null) input.endFixedStep();
            }
            accumulatorNs -= FIXED_DT_NS;
        }

        if (isHeadless()) return;

        float frameDt = elapsed * 1e-9f;
        for (ClientSystem cs : clientSystems) {
            cs.update(frameDt, sceneBack);
        }

        RenderScene tmp = sceneFront;
        sceneFront = sceneBack;
        sceneBack = tmp;

        sceneBack.clear();
        sceneBack.setLighting(sceneFront.getLighting());
        sceneBack.setTextureManager(sceneFront.getTextureManager());
        sceneBack.setBackGroundColor(
                sceneFront.getBgR(), sceneFront.getBgG(),
                sceneFront.getBgB(), sceneFront.getBgA());

        ctx.makeCurrent();

        if (systemBus != null) systemBus.emitNow(new PreRenderEvent(sceneFront));

        frame.render(sceneFront);

        if (systemBus != null) systemBus.emitNow(new PostRenderEvent(sceneFront));

        if (additionalRenderTask != null)
            additionalRenderTask.run();
        ctx.swapBuffers();
        ctx.pollEvents();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void runServerWaves(float dt) {
        if (serverPlan == null || serverPlan.isEmpty()) return;

        for (ServerWave wave : serverPlan) {
            List<Future<?>> futures = new ArrayList<>();
            for (ServerEntry entry : wave.entries()) {
                ServerSystem sys = entry.system;
                futures.add(workerPool.submit(() -> {
                    sys.update(dt, entry.ctx());
                }));
            }
            awaitWave(futures);
        }
    }

    private void awaitWave(List<Future<?>> futures) {
        Throwable failure = null;
        boolean interrupted = false;
        for (Future<?> future : futures) {
            for (;;) {
                try {
                    future.get();
                    break;
                } catch (InterruptedException exception) {
                    interrupted = true;
                    if (failure == null) failure = exception;
                } catch (ExecutionException exception) {
                    Throwable cause = exception.getCause();
                    if (failure == null) failure = cause;
                    else if (failure != cause) failure.addSuppressed(cause);
                    break;
                }
            }
        }
        if (interrupted) Thread.currentThread().interrupt();
        if (failure instanceof RuntimeException runtime) throw runtime;
        if (failure instanceof Error error) throw error;
        if (failure != null) throw new IllegalStateException("ServerSystem wave failed", failure);
    }

    public RenderScene getScene() {
        return sceneBack;
    }

    public void shutdown() {
        if (!systemManager.beginShutdown()) return;
        workerPool.shutdown();
        boolean contextCurrent = false;
        Throwable failure = null;
        try {
            if (!headless) {
                try {
                    ctx.makeCurrent();
                    contextCurrent = true;
                } catch (RuntimeException | Error cleanup) {
                    failure = cleanup;
                }
            }
            systemManager.stopAllSystems();
        } catch (RuntimeException | Error cleanup) {
            if (failure == null) failure = cleanup;
            else if (failure != cleanup) failure.addSuppressed(cleanup);
        } finally {
            scheduledSystems = List.of();
            serverPlan = List.of();
            clientSystems.clear();
            serverEntries.clear();
            if (contextCurrent) {
                try {
                    frame.close();
                } catch (RuntimeException | Error cleanup) {
                    if (failure == null) failure = cleanup;
                    else if (failure != cleanup) failure.addSuppressed(cleanup);
                }
            }
        }
        if (failure instanceof RuntimeException runtime) throw runtime;
        if (failure instanceof Error error) throw error;
    }
}
