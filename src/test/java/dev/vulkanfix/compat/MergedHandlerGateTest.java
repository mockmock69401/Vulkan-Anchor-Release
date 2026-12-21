package dev.vulkanfix.compat;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** 2026-12-21: the gate put at the start of Spell Blade Next's merged afterimage handler (MergedHandlerGate, SpellbladeMagusScan). */
class MergedHandlerGateTest {
    public static final class Gate {
        public static boolean skipping;

        public static boolean skip() {
            return skipping;
        }
    }

    private static final String TARGET = "dev/vulkanfix/compat/GatedTarget";
    private static final String GATE = "dev/vulkanfix/compat/MergedHandlerGateTest$Gate";

    /** A LevelRenderer stand-in: a merged handler that counts its runs, one of the same name from another mixin, one unmerged. */
    private static ClassNode target() {
        ClassNode c = new ClassNode();
        c.version = Opcodes.V17;
        c.access = Opcodes.ACC_PUBLIC;
        c.name = TARGET;
        c.superName = "java/lang/Object";
        c.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "runs", "I", null, 0));
        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        c.methods.add(init);
        c.methods.add(handler("handler$plo000$spellbladenext$renderCleann", MergedHandlerGate.SPELLBLADE_MIXIN));
        c.methods.add(handler("handler$zzz000$other$renderCleann", "com.other.mixin.RenderMixin"));
        c.methods.add(handler("renderCleann$renderCleann", null));
        return c;
    }

    private static MethodNode handler(String name, String mixin) {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, name, "(FJ)V", null, null);
        m.instructions.add(new FieldInsnNode(Opcodes.GETSTATIC, TARGET, "runs", "I"));
        m.instructions.add(new InsnNode(Opcodes.ICONST_1));
        m.instructions.add(new InsnNode(Opcodes.IADD));
        m.instructions.add(new FieldInsnNode(Opcodes.PUTSTATIC, TARGET, "runs", "I"));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        if (mixin != null) {
            AnnotationNode merged = new AnnotationNode(MergedHandlerGate.MIXIN_MERGED);
            merged.values = new ArrayList<>(List.of("mixin", mixin, "priority", 1000));
            m.invisibleAnnotations = new ArrayList<>(List.of(merged));
        }
        return m;
    }

    @Test
    void gatesOnlyTheHandlerMergedFromSpellblade() throws Exception {
        ClassNode c = target();
        assertEquals(1, MergedHandlerGate.gate(c, MergedHandlerGate.SPELLBLADE_MIXIN, MergedHandlerGate.SPELLBLADE_HANDLER, GATE));
        //applied twice (a second carrier pass), it stays one gate
        assertEquals(0, MergedHandlerGate.gate(c, MergedHandlerGate.SPELLBLADE_MIXIN, MergedHandlerGate.SPELLBLADE_HANDLER, GATE));

        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS | ClassWriter.COMPUTE_FRAMES);
        c.accept(w);
        byte[] bytes = w.toByteArray();
        Class<?> k = new ClassLoader(getClass().getClassLoader()) {
            Class<?> define() {
                return defineClass(TARGET.replace('/', '.'), bytes, 0, bytes.length);
            }
        }.define();
        Object o = k.getConstructor().newInstance();
        var runs = k.getField("runs");
        var gated = k.getMethod("handler$plo000$spellbladenext$renderCleann", float.class, long.class);
        var other = k.getMethod("handler$zzz000$other$renderCleann", float.class, long.class);

        Gate.skipping = false;
        gated.invoke(o, 0.5F, 0L);
        assertEquals(1, runs.getInt(null));
        Gate.skipping = true;
        gated.invoke(o, 0.5F, 0L);
        assertEquals(1, runs.getInt(null));
        other.invoke(o, 0.5F, 0L);
        assertEquals(2, runs.getInt(null));
        Gate.skipping = false;
        gated.invoke(o, 0.5F, 0L);
        assertEquals(3, runs.getInt(null));
    }

    /** A mob of the test: counts its NBT writes (More Mob Variants' renderer hooks call these by their intermediary names). */
    public static final class Mob {
        public int writes;

        public Tag method_5647(Tag tag) {
            writes++;
            tag.keys++;
            return tag;
        }

        public void method_5652(Tag tag) {
            writes++;
            tag.keys += 10;
        }
    }

    public static final class Tag {
        public int keys;
    }

    /** MobVariantNbt's stand-in: answers without asking the mob. */
    public static final class Sink {
        public static int saves, additionals;

        public static Object save(Object entity, Object tag) {
            saves++;
            ((Tag) tag).keys += 100;
            return tag;
        }

        public static void saveAdditional(Object entity, Object tag) {
            additionals++;
            ((Tag) tag).keys += 1000;
        }
    }

    private static final String MOB = "dev/vulkanfix/compat/MergedHandlerGateTest$Mob", TAG = "dev/vulkanfix/compat/MergedHandlerGateTest$Tag";

    /** A renderer stand-in: a merged hook from More Mob Variants writing the mob both ways, and the same code from another mod. */
    private static ClassNode renderer() {
        ClassNode c = new ClassNode();
        c.version = Opcodes.V17;
        c.access = Opcodes.ACC_PUBLIC;
        c.name = "dev/vulkanfix/compat/NbtTarget";
        c.superName = "java/lang/Object";
        c.methods.add(hook("handler$kfb000$moremobvariants$onGetTexture", "com.github.nyuppo.mixin.CowRendererMixin"));
        c.methods.add(hook("handler$aaa000$other$onGetTexture", "com.other.mixin.CowRendererMixin"));
        return c;
    }

    /** static int hook(Mob mob): Tag t = new Tag(); mob.method_5647(t).keys; then mob.method_5652(t); return t.keys */
    private static MethodNode hook(String name, String mixin) {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, name, "(L" + MOB + ";)I", null, null);
        var i = m.instructions;
        i.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.NEW, TAG));
        i.add(new InsnNode(Opcodes.DUP));
        i.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, TAG, "<init>", "()V", false));
        i.add(new VarInsnNode(Opcodes.ASTORE, 1));
        i.add(new VarInsnNode(Opcodes.ALOAD, 0));
        i.add(new VarInsnNode(Opcodes.ALOAD, 1));
        i.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, MOB, "method_5647", "(L" + TAG + ";)L" + TAG + ";", false));
        i.add(new InsnNode(Opcodes.POP));
        i.add(new VarInsnNode(Opcodes.ALOAD, 0));
        i.add(new VarInsnNode(Opcodes.ALOAD, 1));
        i.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, MOB, "method_5652", "(L" + TAG + ";)V", false));
        i.add(new VarInsnNode(Opcodes.ALOAD, 1));
        i.add(new FieldInsnNode(Opcodes.GETFIELD, TAG, "keys", "I"));
        i.add(new InsnNode(Opcodes.IRETURN));
        AnnotationNode merged = new AnnotationNode(MergedHandlerGate.MIXIN_MERGED);
        merged.values = new ArrayList<>(List.of("mixin", mixin, "priority", 1000));
        m.invisibleAnnotations = new ArrayList<>(List.of(merged));
        return m;
    }

    @Test
    void mobVariantWritesGoToTheSinkOnlyInItsHooks() throws Exception {
        ClassNode c = renderer();
        int rewritten = MergedHandlerGate.redirectNbtCalls(c, MergedHandlerGate.mergedFromPackage(MergedHandlerGate.MOB_VARIANTS_MIXINS),
                "dev/vulkanfix/compat/MergedHandlerGateTest$Sink");
        assertEquals(2, rewritten);
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS | ClassWriter.COMPUTE_FRAMES);
        c.accept(w);
        byte[] bytes = w.toByteArray();
        Class<?> k = new ClassLoader(getClass().getClassLoader()) {
            Class<?> define() {
                return defineClass("dev.vulkanfix.compat.NbtTarget", bytes, 0, bytes.length);
            }
        }.define();
        Mob mob = new Mob();
        Sink.saves = Sink.additionals = 0;
        assertEquals(1100, k.getMethod("handler$kfb000$moremobvariants$onGetTexture", Mob.class).invoke(null, mob));
        assertEquals(0, mob.writes);
        assertEquals(1, Sink.saves);
        assertEquals(1, Sink.additionals);
        //another mod's hook keeps its own calls
        assertEquals(11, k.getMethod("handler$aaa000$other$onGetTexture", Mob.class).invoke(null, mob));
        assertEquals(2, mob.writes);
    }
}
