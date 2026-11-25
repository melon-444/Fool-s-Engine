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
package com.melon.foolsEngine.core.ECS.entity;

import com.melon.foolsEngine.api.rendering.animation.AnimationBinding;
import com.melon.foolsEngine.api.rendering.animation.AnimationClip;
import com.melon.foolsEngine.api.rendering.animation.AnimationPlayer;
import com.melon.foolsEngine.api.rendering.resource.Material;
import com.melon.foolsEngine.api.rendering.resource.Mesh;
import com.melon.foolsEngine.api.rendering.shader.ShaderPass;
import com.melon.foolsEngine.core.ECS.basicComponents.CameraComponent;
import com.melon.foolsEngine.core.ECS.basicComponents.LightComponent;
import com.melon.foolsEngine.core.ECS.basicComponents.LightEnvComponent;
import com.melon.foolsEngine.core.ECS.basicComponents.RenderPassComponent;
import com.melon.foolsEngine.core.ECS.basicComponents.RenderableComponent;
import com.melon.foolsEngine.core.ECS.basicComponents.SkeletalAnimationComponent;
import com.melon.foolsEngine.core.ECS.basicComponents.TransformComponent;
import com.melon.foolsEngine.core.FoolsEngine;
import com.melon.foolsEngine.api.util.FbxRotationRepair;
import com.melon.foolsEngine.api.util.MeshImporter;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public class EntityFactory {
    private final FoolsEngine Instance;

    public EntityFactory(FoolsEngine engine) {
        this.Instance = engine;
    }

    /** Selects one clip in an external file. A null clip name selects its first clip. */
    public record Motion(Path path, String clipName, Set<String> ignoredTracks, Double bakeFps) {
        public Motion {
            Objects.requireNonNull(path);
            ignoredTracks = Set.copyOf(ignoredTracks);
        }

        public Motion(Path path, Set<String> ignoredTracks) {
            this(path, null, ignoredTracks, null);
        }
    }

    /**
     * Spawns a skinned character with one shared transform and player across its parts.
     * Call with the graphics context current. The caller owns the supplied material.
     */
    public SpawnedCharacter spawnCharacter(Path modelPath, Material material, Vector3f position,
                                           Map<String, Motion> motions) {
        if (Instance.isServer) throw new IllegalStateException("Character mesh upload requires a client");
        return spawnCharacter(MeshImporter.load(modelPath), material, position, motions);
    }

    /** Reuses previously imported CPU model data. */
    public SpawnedCharacter spawnCharacter(MeshImporter.Model model, Material material, Vector3f position,
                                           Map<String, Motion> motions) {
        if (Instance.isServer) throw new IllegalStateException("Character mesh upload requires a client");
        Objects.requireNonNull(material);
        if (model.parts().stream().noneMatch(part -> part.skin() != null)) {
            throw new IllegalArgumentException("Character asset has no skinned parts");
        }
        LinkedHashMap<String, AnimationClip> clips = new LinkedHashMap<String, AnimationClip>();
        for (AnimationClip clip : model.clips()) clips.putIfAbsent(clip.name(), clip);
        for (Map.Entry<String, Motion> entry : motions.entrySet()) {
            String name = Objects.requireNonNull(entry.getKey());
            Motion motion = entry.getValue();
            MeshImporter.Model source = MeshImporter.loadAnimation(motion.path());
            AnimationClip clip = source.clips().stream()
                    .filter(candidate -> motion.clipName() == null || motion.clipName().equals(candidate.name()))
                    .findFirst().orElseThrow(() -> new IllegalArgumentException("Clip not found in " + motion.path()));
            if (motion.bakeFps() != null) clip = FbxRotationRepair.restoreBakedFrames(clip, motion.bakeFps());
            clips.put(name, AnimationBinding.bind(clip, source.skeleton(), model.skeleton(), motion.ignoredTracks()));
        }
        AnimationPlayer player = new AnimationPlayer(model.skeleton());
        TransformComponent transform = position == null ? new TransformComponent() : new TransformComponent(position);
        int[] ids = Instance.entityManager.createEntities(model.parts().size());
        ArrayList<Mesh> meshes = new ArrayList<Mesh>(ids.length);
        SpawnedCharacter character = new SpawnedCharacter(ids, meshes, transform, player, Map.copyOf(clips));
        try {
            for (int i = 0; i < ids.length; i++) {
                MeshImporter.Part part = model.parts().get(i);
                Mesh mesh = Instance.serviceFactory.getMesh();
                meshes.add(mesh);
                mesh.upload(part.mesh());
                Instance.entityManager.bindComponent(ids[i], transform);
                Instance.entityManager.bindComponent(ids[i], new RenderableComponent(mesh, material));
                Instance.entityManager.bindComponent(ids[i],
                        new SkeletalAnimationComponent(player, part.skin(), part.node()));
            }
            return character;
        } catch (RuntimeException | Error failure) {
            try {
                character.close();
            } catch (RuntimeException | Error cleanup) {
                failure.addSuppressed(cleanup);
            }
            throw failure;
        }
    }

    /** Owns the spawned entities and meshes. Close with the graphics context current. */
    public final class SpawnedCharacter implements AutoCloseable {
        private final int[] ids;
        private final List<Mesh> meshes;
        private final TransformComponent transform;
        private final AnimationPlayer player;
        private final Map<String, AnimationClip> clips;
        private boolean closed;

        private SpawnedCharacter(int[] ids, List<Mesh> meshes, TransformComponent transform,
                                 AnimationPlayer player, Map<String, AnimationClip> clips) {
            this.ids = ids;
            this.meshes = meshes;
            this.transform = transform;
            this.player = player;
            this.clips = clips;
        }

        public int[] entities() { return ids.clone(); }
        public TransformComponent transform() { return transform; }
        public AnimationPlayer player() { return player; }
        public Map<String, AnimationClip> clips() { return clips; }

        public void play(String name, boolean loop) {
            if (closed) throw new IllegalStateException("Character is closed");
            AnimationClip clip = clips.get(name);
            if (clip == null) throw new IllegalArgumentException("Unknown clip: " + name);
            player.play(clip, loop);
        }

        @Override
        public void close() {
            if (closed) return;
            closed = true;
            Throwable failure = null;
            for (int id : ids) {
                try {
                    if (Instance.entityManager.isAlive(id)) Instance.entityManager.destroyEntity(id);
                } catch (RuntimeException | Error cleanup) {
                    if (failure == null) failure = cleanup;
                    else if (failure != cleanup) failure.addSuppressed(cleanup);
                }
            }
            for (Mesh mesh : meshes) {
                try {
                    mesh.destroy();
                } catch (RuntimeException | Error cleanup) {
                    if (failure == null) failure = cleanup;
                    else if (failure != cleanup) failure.addSuppressed(cleanup);
                }
            }
            if (failure instanceof RuntimeException exception) throw exception;
            if (failure instanceof Error error) throw error;
        }
    }

    /** Create a model entity with Transform + Renderable. Rotation defaults to identity, scale to (1,1,1). */
    public int createModelEntity(Mesh mesh, Material material, Vector3f position) {
        return createModelEntity(mesh, material, position, null, null);
    }

    /** Create a model entity with Transform + Renderable. Rotation defaults to identity. */
    public int createModelEntity(Mesh mesh, Material material, Vector3f position, Vector3f scale) {
        return createModelEntity(mesh, material, position, null, scale);
    }

    /** Create a model entity with Transform + Renderable. */
    public int createModelEntity(Mesh mesh, Material material, Vector3f position, Quaternionf rotation, Vector3f scale) {
        final int entityID = Instance.entityManager.createEntity();

        if (scale == null) scale = new Vector3f(1, 1, 1);
        if (rotation == null) rotation = new Quaternionf();
        if (position == null) position = new Vector3f();

        Instance.entityManager.bindComponent(entityID, new TransformComponent(position, rotation, scale));

        if (mesh != null || material != null) {
            Instance.entityManager.bindComponent(entityID, new RenderableComponent(mesh, material));
        }

        return entityID;
    }

    /** Create a light entity with the given ECS Light component. */
    public int createLightEntity(LightComponent lightComp) {
        final int entityID = Instance.entityManager.createEntity();
        Instance.entityManager.bindComponent(entityID, lightComp);
        Instance.LOGGER.debug("Light Created,ID:%d,%s", entityID, lightComp);
        return entityID;
    }

    /**
     * Create an active camera entity and return its Transform for per-frame updates.
     * Consider it as a dot with a vector in the world(Input the normal transform to the return instead of its invert)
     * The Transform is bound to the entity — mutate it directly, then call markDirty().
     */
    public TransformComponent createCamera(Vector3f position) {
        final int entityID = Instance.entityManager.createEntity();
        TransformComponent transform = new TransformComponent(position);
        Instance.entityManager.bindComponent(entityID, transform);
        Instance.entityManager.bindComponent(entityID, new CameraComponent(Instance.FOV, Instance.Z_NEAR));
        return transform;
    }

    /** Create an orthographic camera entity. orthoSize is the vertical half-extent in world units. */
    public TransformComponent createOrthoCamera(Vector3f position, float orthoSize, float near, float far) {
        final int entityID = Instance.entityManager.createEntity();
        TransformComponent transform = new TransformComponent(position);
        Instance.entityManager.bindComponent(entityID, transform);
        Instance.entityManager.bindComponent(entityID,
                new CameraComponent(near, far, orthoSize));
        return transform;
    }

    /** Create a light environment entity and return its ID. Get the env via ComponentManager. */
    public int createLightEnvironment() {
        final int entityID = Instance.entityManager.createEntity();
        Instance.entityManager.bindComponent(entityID, new LightEnvComponent());
        return entityID;
    }

    /** Create an entity that adds a {@link ShaderPass} to the rendering pipeline. */
    public int createShaderPass(int order, ShaderPass pass) {
        final int entityID = Instance.entityManager.createEntity();
        Instance.entityManager.bindComponent(entityID, new RenderPassComponent(order, pass));
        return entityID;
    }
}
