package net.vulkanmod.vulkan.shader.parser;

import com.mojang.blaze3d.vertex.VertexFormat;
import net.vulkanmod.vulkan.shader.descriptor.ImageDescriptor;
import net.vulkanmod.vulkan.shader.descriptor.UBO;

import java.util.*;

public class GlslConverter {

    ShaderStage shaderStage;
    private State state;

    private UniformParser uniformParser;
    private InputOutputParser inOutParser;

    private String vshConverted;
    private String fshConverted;

    private VertexFormat format;

    public void setFormat(VertexFormat format) {
        this.format = format;
    }

    /**
     * 2026-12-12 (Blur, in Prominence II: its fade_in_blur.fsh names a variable "sample", and the menus lost their blur and shade): words
     * that GLSL 150 leaves free but the converted shader's version 450 reserves. Used as names in a mod's shader they are renamed
     * (RESERVED_PREFIX) in both stages alike; a uniform keeps its name (the game sets it by that name), so a word that names a uniform is
     * left as it is.
     */
    static final List<String> RESERVED_SINCE_150 = List.of("sample", "patch", "subroutine", "precise", "buffer", "shared", "coherent",
            "volatile", "restrict", "readonly", "writeonly", "atomic_uint");
    static final String RESERVED_PREFIX = "va_";

    /** vertShader and fragShader with RESERVED_SINCE_150's words renamed where they are names (not uniforms'). */
    static String[] renameReserved(String vertShader, String fragShader) {
        String both = vertShader + "\n" + fragShader;
        for (String word : RESERVED_SINCE_150) {
            java.util.regex.Pattern use = java.util.regex.Pattern.compile("\\b" + word + "\\b");
            if (!use.matcher(both).find()) continue;
            if (java.util.regex.Pattern.compile("(?m)^\\s*uniform\\b[^;]*\\b" + word + "\\b").matcher(both).find()) continue;
            String to = java.util.regex.Matcher.quoteReplacement(RESERVED_PREFIX + word);
            vertShader = use.matcher(vertShader).replaceAll(to);
            fragShader = use.matcher(fragShader).replaceAll(to);
            both = vertShader + "\n" + fragShader;
        }
        return new String[]{vertShader, fragShader};
    }

    public void process(String vertShader, String fragShader) {
        String[] renamed = renameReserved(vertShader, fragShader);
        vertShader = renamed[0];
        fragShader = renamed[1];
        this.uniformParser = new UniformParser(this);
        this.inOutParser = new InputOutputParser(this);
        this.inOutParser.setFormat(this.format);

        StringBuilder vshOut = new StringBuilder();
        StringBuilder fshOut = new StringBuilder();

        this.setShaderStage(ShaderStage.Vertex);

        String[] lines = vertShader.split("\n");

        var iterator = Arrays.stream(lines).iterator();

        while (iterator.hasNext()) {
            String line = iterator.next();

            String parsedLine = this.parseLine(line);
            if (parsedLine != null) {
                vshOut.append(parsedLine);
                vshOut.append("\n");
            }

        }

        vshOut.insert(0, this.inOutParser.createInOutCode());

        this.setShaderStage(ShaderStage.Fragment);

        lines = fragShader.split("\n");

        iterator = Arrays.stream(lines).iterator();

        while (iterator.hasNext()) {
            String line = iterator.next();

            String parsedLine = this.parseLine(line);
            if (parsedLine != null) {
                fshOut.append(parsedLine);
                fshOut.append("\n");
            }
        }

        fshOut.insert(0, this.inOutParser.createInOutCode());

        String uniformBlock = this.uniformParser.createUniformsCode();
        vshOut.insert(0, uniformBlock);
        fshOut.insert(0, uniformBlock);

        String samplersVertCode = this.uniformParser.createSamplersCode(ShaderStage.Vertex);
        String samplersFragCode = this.uniformParser.createSamplersCode(ShaderStage.Fragment);

        vshOut.insert(0, samplersVertCode);
        fshOut.insert(0, samplersFragCode);

        vshOut.insert(0, "#version 450\n\n");
        fshOut.insert(0, "#version 450\n\n");

        this.vshConverted = vshOut.toString();
        this.fshConverted = fshOut.toString();

    }

    private String parseLine(String line) {

        StringTokenizer tokenizer = new StringTokenizer(line);

        if (!tokenizer.hasMoreTokens())
            return "\n";

        String token = tokenizer.nextToken();

        switch (token) {
            case "uniform" -> this.state = State.MATCHING_UNIFORM;
            case "in", "out" -> this.state = State.MATCHING_IN_OUT;
            //"flat out int cannonPower;" (Create Big Cannons): an interpolation qualifier before the direction (Reforged 0.3.5)
            case "flat", "smooth", "noperspective", "centroid" -> this.state = State.MATCHING_IN_OUT;
            case "#version" -> {
                return null;
            }
            case "#moj_import" -> {
                if (tokenizer.countTokens() != 1) {
                    throw new IllegalArgumentException("Token count != 1");
                }

                String importPath = tokenizer.nextToken();
                if (importPath.startsWith("<") && importPath.endsWith(">")) {
                    importPath = "\"" + importPath.substring(1, importPath.length() - 1) + "\"";
                }

                return String.format("#include %s", importPath);
            }

            default -> {
                return CodeParser.parseCodeLine(line);
            }
        }

        if (tokenizer.countTokens() < 2) {
            throw new IllegalArgumentException("Less than 3 tokens present");
        }

        feedToken(token);

        while (tokenizer.hasMoreTokens()) {
            token = tokenizer.nextToken();

            feedToken(token);
        }

        return null;
    }

    private void feedToken(String token) {
        switch (this.state) {
            case MATCHING_UNIFORM -> this.uniformParser.parseToken(token);
            case MATCHING_IN_OUT -> this.inOutParser.parseToken(token);
        }
    }

    private void setShaderStage(ShaderStage shaderStage) {
        this.shaderStage = shaderStage;
        this.uniformParser.setCurrentUniforms(this.shaderStage);
        this.inOutParser.setShaderStage(this.shaderStage);
    }

    public UBO getUBO() {
        return this.uniformParser.getUbo();
    }

    public List<ImageDescriptor> getSamplerList() {
        return this.uniformParser.getSamplers();
    }

    public String getVshConverted() {
        return vshConverted;
    }

    public String getFshConverted() {
        return fshConverted;
    }

    enum ShaderStage {
        Vertex,
        Fragment
    }

    enum State {
        MATCHING_UNIFORM,
        MATCHING_IN_OUT
    }
}

