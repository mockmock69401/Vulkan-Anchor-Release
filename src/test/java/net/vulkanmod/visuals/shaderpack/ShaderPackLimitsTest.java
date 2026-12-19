package net.vulkanmod.visuals.shaderpack;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 2026-12-19 (audit): a small pack cannot unpack, or expand through its includes, into the game's whole heap. */
class ShaderPackLimitsTest {
    @TempDir
    Path dir;

    @Test
    void aPackThatUnpacksPastTheLimitIsRefused() throws IOException {
        // A small limit: the real one takes more than the test's heap has
        long limit = 1 << 20;
        byte[] half = new byte[(int) (limit / 2)];
        Path zip = this.dir.resolve("bomb.zip");
        Path folder = Files.createDirectories(this.dir.resolve("bomb/shaders"));
        // Over the limit together, not one by one
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip))) {
            for (String name : new String[]{"a.bin", "b.bin", "c.bin"}) {
                out.putNextEntry(new ZipEntry("shaders/" + name));
                out.write(half);
                out.closeEntry();
                Files.write(folder.resolve(name), half);
            }
        }
        assertTrue(Files.size(zip) < limit / 100);
        for (Path pack : new Path[]{zip, folder.getParent()}) {
            IOException e = assertThrows(IOException.class, () -> ShaderPack.open(pack, limit));
            assertTrue(e.getMessage().contains("larger than"), e.getMessage());
            assertEquals(limit / 2, ShaderPack.open(pack, limit * 3 / 2).readBytes("a.bin").length);
        }
        assertEquals(256L << 20, ShaderPack.MAX_BYTES);
    }

    @Test
    void theLimitItselfIsAllowed() throws IOException {
        byte[] four = {1, 2, 3, 4};
        assertArrayEquals(four, ShaderPack.readAtMost(new java.io.ByteArrayInputStream(four), 4, this.dir));
        assertThrows(IOException.class, () -> ShaderPack.readAtMost(new java.io.ByteArrayInputStream(four), 3, this.dir));
        assertEquals(0, ShaderPack.readAtMost(java.io.InputStream.nullInputStream(), 0, this.dir).length);
    }

    @Test
    void aFolderIsReadWhole() throws IOException {
        Files.createDirectories(this.dir.resolve("pack/shaders/lib"));
        Files.writeString(this.dir.resolve("pack/shaders/lib/a.glsl"), "float a;");
        assertEquals("float a;", ShaderPack.open(this.dir.resolve("pack")).read("lib/a.glsl").orElseThrow());
    }

    @Test
    void includesThatDoubleAtEveryLevelAreRefused() {
        Map<String, String> files = new HashMap<>();
        for (int i = 0; i < 30; i++) files.put("f" + i + ".glsl", "#include \"f" + (i + 1) + ".glsl\"\n#include \"f" + (i + 1) + ".glsl\"\n");
        files.put("f30.glsl", "");
        ShaderPack pack = ShaderPack.of("p", files);
        PackPreprocessor.PackException e = assertThrows(PackPreprocessor.PackException.class, () -> PackPreprocessor.expand(pack, "f0.glsl"));
        assertTrue(e.getMessage().contains("expand to more than"), e.getMessage());
    }
}
