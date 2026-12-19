package net.vulkanmod.visuals.shaderpack;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 2026-12-19: Complementary Reimagined with Euphoria Patches took 147 s to load, nearly
 * all of it in one pattern of renameReserved that read every run of blank lines again from each of its lines, for 35 names. The
 * preprocessor leaves tens of thousands of blank lines in a stage; they are dropped, and the patterns stay on their line.
 */
class PackBlankLinesTest {
    @Test
    void blankLinesAreDroppedAndTheRestIsKept() {
        assertEquals("a\n  b\nc", PackPreprocessor.foldBlankLines("\n\na\n \t\n\r\n  b\n\n\nc"));
        assertEquals("", PackPreprocessor.foldBlankLines("\n\n \n"));
        assertEquals("", PackPreprocessor.foldBlankLines(""));
        assertEquals("x;\n", PackPreprocessor.foldBlankLines("x;\n\n"));
    }

    @Test
    void thePreprocessorGivesNoBlankLines() throws Exception {
        String src = "#version 130\n" + "#ifdef NEVER\nfloat never;\n#endif\n\n// note\n".repeat(50) + "void main() {\n\n}\n";
        PackPreprocessor.Result r = PackPreprocessor.preprocess(src, "test.fsh", new LinkedHashMap<>(Map.of()));
        assertEquals(130, r.version());
        assertTrue(r.text().lines().noneMatch(String::isBlank), r.text());
        assertTrue(r.text().contains("main"));
    }

    /** The pattern alone, on a stage as the preprocessor gave it: 30 s and more before. */
    @Test
    void aStageOfBlankLinesIsRenamedAtOnce() {
        String blank = "\n".repeat(60000);
        String text = blank + "float inverse(float x) {\n return 1.0/x;\n}\n" + blank + "vec3\ntanh (vec3 v) { return v; }\n float y = trunc(inverse(2.0));" + blank;
        String out = assertTimeoutPreemptively(Duration.ofSeconds(10), () -> PackGlslTranslator.renameReserved(text, 120));
        assertTrue(out.contains("float hz_fn_inverse(float x)") && out.contains("trunc(hz_fn_inverse(2.0))"), "a function of the pack's own is renamed");
        assertTrue(out.contains("vec3\nhz_fn_tanh (vec3 v)"), "its type on the line above too");
        assertFalse(out.contains("hz_fn_trunc"), "a built-in only called stays");
    }
}
