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

import com.melon.foolsEngine.api.APIBuilder;
import com.melon.foolsEngine.api.rendering.resource.*;
import com.melon.foolsEngine.api.rendering.shader.BuiltinShaders;
import com.melon.foolsEngine.api.rendering.shader.ShaderPass;
import com.melon.foolsEngine.api.rendering.resource.texture.Texture;
import com.melon.foolsEngine.core.ECS.basicComponents.*;
import com.melon.foolsEngine.core.bootstrap.EngineBoot;
import com.melon.foolsEngine.core.ECS.entity.EntityFactory;
import com.melon.foolsEngine.util.MeshImporter;
import com.melon.foolsEngine.util.FbxRotationRepair;
import com.melon.foolsEngine.util.logger.Logger;
import org.joml.Vector3f;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;

/** Visual smoke test using an external asset. Run with FOOLSENGINE_ANIMATION_ASSET set. */
public final class TestSkeletalAnimation {
    public static void main(String[] args) throws Exception {
        String asset = args.length == 0 ? System.getenv("FOOLSENGINE_ANIMATION_ASSET") : args[0];
        if (asset == null || asset.isBlank()) {
            throw new IllegalArgumentException("Set FOOLSENGINE_ANIMATION_ASSET to an animated model");
        }
        var model = MeshImporter.load(Path.of(asset));
        String motion = System.getenv("FOOLSENGINE_ANIMATION_MOTION");
        String bakeFps = System.getenv("FOOLSENGINE_FBX_BAKE_FPS");
        Double repairRate = bakeFps == null || bakeFps.isBlank() ? null : Double.valueOf(bakeFps);
        String ignored = System.getenv("FOOLSENGINE_ANIMATION_IGNORE_TRACK");
        Map<String, EntityFactory.Motion> motions = motion == null || motion.isBlank() ? Map.of()
                : Map.of("external", new EntityFactory.Motion(Path.of(motion), null,
                        ignored == null || ignored.isBlank() ? Set.of() : Set.of(ignored), repairRate));
        var api = APIBuilder.builder().OpenGL().create();
        var engine = EngineBoot.create(api, Math.max(64, model.parts().size() + 2), 32, 960, 720, false);
        var window = engine.mainWindow;
        EntityFactory.SpawnedCharacter character = null;
        var lighting = new LightEnvironment();
        BuiltinShaders shaders = null;
        Texture texture = null;
        try {
            shaders = BuiltinShaders.load(api);
            var material = new Material(shaders.main());
            texture = api.getTexture();
            Path imageFile = Files.createTempFile("foolsengine-animation-", ".png");
            try {
                var image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
                image.setRGB(0, 0, 0xfff0d8ae);
                ImageIO.write(image, "png", imageFile.toFile());
                texture.upload(imageFile);
            } finally {
                Files.deleteIfExists(imageFile);
            }
            material.set("textureSampler", texture);
            character = engine.entityFactory.spawnCharacter(model, material, null, motions);
            var clip = motions.isEmpty()
                    ? model.clips().stream().filter(c -> c.durationSeconds() > 0).findFirst().orElseThrow()
                    : character.clips().get("external");
            if (motions.isEmpty() && repairRate != null) clip = FbxRotationRepair.restoreBakedFrames(clip, repairRate);
            var entities = engine.entityManager;
            var min = new Vector3f(Float.POSITIVE_INFINITY);
            var max = new Vector3f(Float.NEGATIVE_INFINITY);
            var position = new Vector3f();
            for (var part : model.parts()) {
                float[] vertices = part.mesh().vertices();
                for (int i = 0; i < vertices.length; i += part.mesh().layout().stride()) {
                    part.transform().transformPosition(position.set(vertices[i], vertices[i + 1], vertices[i + 2]));
                    min.min(position);
                    max.max(position);
                }
            }
            float radius = Math.max(max.distance(min) * 0.5f, 0.01f);
            var center = new Vector3f(min).lerp(max, 0.5f);
            int camera = entities.createEntity();
            entities.bindComponent(camera, new TransformComponent(center.add(0, 0, 3.5f * radius)));
            entities.bindComponent(camera, new CameraComponent(40, radius * 0.01f));
            entities.bindComponent(entities.createEntity(), new RenderPassComponent(0, ShaderPass.core().build()));
            lighting.setAmbient(0.45f, 0.45f, 0.45f);
            lighting.add(Light.directional(new Vector3f(1), new Vector3f(0.5f, -1, -1)));
            engine.systemScheduler.getScene().setLighting(lighting);
            engine.systemScheduler.getScene().setBackGroundColor(0.15f, 0.18f, 0.22f, 1);
            if (motions.isEmpty()) character.player().play(clip, true);
            else character.play("external", true);
            window.setTitle("Skeletal animation — " + clip.name());
            window.show();
            int frameLimit = Integer.parseInt(System.getenv().getOrDefault("FOOLSENGINE_ANIMATION_FRAMES", "0"));
            for (int frame = 0; !window.shouldClose() && (frameLimit == 0 || frame < frameLimit); frame++) {
                engine.systemScheduler.update();
                if (engine.frame.getDrawCallCount() == 0) throw new IllegalStateException("No animation draw calls");
            }
        } finally {
            engine.systemScheduler.shutdown();
            if (character != null) character.close();
            if (texture != null) texture.close();
            if (shaders != null) shaders.close();
            lighting.destroy();
            api.getWindowsManager().destroyWindow(window, true);
        }
    }
}
