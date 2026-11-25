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
package com.melon.foolsEngine.util;

import com.melon.foolsEngine.api.util.MeshImporter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class MeshImporterTest {
    @Test
    void importsObjAndPlyThroughTheSameEntryPoint(@TempDir Path dir) throws Exception {
        Path obj = Files.writeString(dir.resolve("triangle.obj"), """
                v 0 0 0
                v 1 0 0
                v 0 1 0
                f 1 2 3
                """);
        Path ply = Files.writeString(dir.resolve("triangle.ply"), """
                ply
                format ascii 1.0
                element vertex 3
                property float x
                property float y
                property float z
                element face 1
                property list uchar int vertex_indices
                end_header
                0 0 0
                1 0 0
                0 1 0
                3 0 1 2
                """);
        for (Path path : new Path[]{obj, ply}) {
            var model = MeshImporter.load(path);
            assertEquals(1, model.parts().size());
            assertEquals(3, model.parts().getFirst().mesh().indices().length);
            assertTrue(model.parts().getFirst().boneNames().isEmpty());
            assertTrue(model.animations().isEmpty());
        }
    }
}
