package net.vulkanmod.visuals.vk;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 2026-12-13: the visuals' SPIR-V on disk
 * (config/vulkananchor_spirv_cache.bin). VkContext keeps compiled SPIR-V for the game run only, so each launch compiled every post-process
 * program again with shaderc on the render thread as the first world opened (about a second of the join, measured with JFR); this file
 * gives the next launch the bytes. Entries are keyed by VkContext.spirvKey (the stage, the name and a SHA-256 of the whole source), so a
 * changed shader or define compiles again; the header holds FORMAT and the mod's version, and a file from another version is ignored.
 * Written through a temporary file, so a game killed mid-write keeps the last good file. Only the entries the run used are written.
 */
public final class SpirvCacheFile {
    static final Path PATH = Path.of("config", "vulkananchor_spirv_cache.bin");
    static final String FORMAT = "VASPIRV1";
    /** No more than this many entries or bytes are read (a damaged file reads as empty). */
    static final int MAX_ENTRIES = 4096, MAX_BYTES = 64 << 20;

    private SpirvCacheFile() {
    }

    /** The entries in in (key to SPIR-V bytes), empty when it is not a cache of this version. */
    static Map<String, byte[]> read(InputStream in, String version) throws IOException {
        Map<String, byte[]> out = new LinkedHashMap<>();
        DataInputStream data = new DataInputStream(in);
        byte[] magic = new byte[FORMAT.length()];
        data.readFully(magic);
        if (!FORMAT.equals(new String(magic, StandardCharsets.US_ASCII)) || !version.equals(data.readUTF())) return out;
        int count = data.readInt();
        if (count < 0 || count > MAX_ENTRIES) return out;
        long total = 0;
        for (int i = 0; i < count; i++) {
            String key = data.readUTF();
            int length = data.readInt();
            total += length;
            if (length <= 0 || length % 4 != 0 || total > MAX_BYTES) return new LinkedHashMap<>();
            byte[] code = new byte[length];
            data.readFully(code);
            out.put(key, code);
        }
        return out;
    }

    static void write(OutputStream out, String version, Map<String, byte[]> entries) throws IOException {
        DataOutputStream data = new DataOutputStream(out);
        data.write(FORMAT.getBytes(StandardCharsets.US_ASCII));
        data.writeUTF(version);
        data.writeInt(entries.size());
        for (Map.Entry<String, byte[]> e : entries.entrySet()) {
            data.writeUTF(e.getKey());
            data.writeInt(e.getValue().length);
            data.write(e.getValue());
        }
        data.flush();
    }

    /** The file's entries, empty when it is missing, unreadable or of another version. */
    static Map<String, byte[]> load(String version) {
        if (!Files.isRegularFile(PATH)) return Map.of();
        try (InputStream in = new java.io.BufferedInputStream(Files.newInputStream(PATH))) {
            return read(in, version);
        } catch (IOException | RuntimeException e) {
            net.vulkanmod.visuals.VisualsLog.warn("The SPIR-V cache was not read, the shaders compile: " + e);
            return Map.of();
        }
    }

    /** Writes entries on a background thread (through PATH.tmp). */
    static void saveInBackground(String version, Map<String, byte[]> entries) {
        Thread t = new Thread(() -> {
            try {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                write(bytes, version, entries);
                Path tmp = PATH.resolveSibling(PATH.getFileName() + ".tmp");
                Files.createDirectories(PATH.toAbsolutePath().getParent());
                Files.write(tmp, bytes.toByteArray());
                Files.move(tmp, PATH, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException | RuntimeException e) {
                net.vulkanmod.visuals.VisualsLog.warn("The SPIR-V cache was not written: " + e);
            }
        }, "Vulkan Anchor SPIR-V cache writer");
        t.setDaemon(true);
        t.start();
    }
}
