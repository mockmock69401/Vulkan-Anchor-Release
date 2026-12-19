package net.vulkanmod.compat;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;

/**
 * 2026-12-11: renames mod jars to .disabled once this game has exited, for jars the loader holds open (Fabric Loader on Windows, see
 * IncompatibleModDisabler.renameOrLeaveForExit). A hidden PowerShell waits for this process, then renames each jar as
 * IncompatibleModDisabler.rename does: name.jar.disabled, or name.jar.N.disabled when that exists, never overwriting.
 */
final class RenameAtExit {
    private static final Logger LOGGER = LogManager.getLogger("VulkanMod");

    private RenameAtExit() {
    }

    /** Starts the helper; false when it could not be started. */
    static boolean schedule(List<Path> jars) {
        try {
            String script = script(ProcessHandle.current().pid(), jars);
            String encoded = Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
            new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden", "-EncodedCommand", encoded)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            return true;
        } catch (Exception e) {
            LOGGER.error("Could not arrange the renames for when the game exits", e);
            return false;
        }
    }

    /** The helper's PowerShell: wait for the game's process, then rename each jar, retrying for ten seconds while it is still held. */
    static String script(long pid, List<Path> jars) {
        StringBuilder s = new StringBuilder();
        s.append("Wait-Process -Id ").append(pid).append(" -ErrorAction SilentlyContinue\n");
        s.append("foreach ($f in @(");
        for (int i = 0; i < jars.size(); i++) {
            if (i > 0) s.append(", ");
            s.append('\'').append(quoted(jars.get(i).toAbsolutePath().toString())).append('\'');
        }
        s.append(")) {\n");
        s.append("  for ($try = 0; $try -lt 20 -and (Test-Path -LiteralPath $f); $try++) {\n");
        s.append("    $t = \"$f.disabled\"; $n = 1\n");
        s.append("    while (Test-Path -LiteralPath $t) { $t = \"$f.$n.disabled\"; $n++ }\n");
        s.append("    try { Move-Item -LiteralPath $f -Destination $t -ErrorAction Stop } catch { Start-Sleep -Milliseconds 500 }\n");
        s.append("  }\n");
        s.append("}\n");
        return s.toString();
    }

    /**
     * Text for inside a single-quoted PowerShell string. 2026-12-19 (audit): PowerShell ends such a string at the curly single quotes
     * (U+2018 to U+201B) as well, so a folder named "Rin\u2019s Pack" broke the script and the conflicting mods were never renamed, and the
     * rest of such a name ran as commands. Each kind is escaped by writing it twice.
     */
    static String quoted(String text) {
        return text.replaceAll("['\\u2018\\u2019\\u201a\\u201b]", "$0$0");
    }
}
