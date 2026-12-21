package dev.vulkanfix.compat;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * 2026-12-21 (Prominence II; Experimental > Mod Compatibility): puts a gate at the start of another mod's injector handler after Mixin
 * merged it into its target: "if (Gate.skip()) return;". A mixin cannot target a method another mixin merged (its name carries a
 * per-run id, handler$plo000$spellbladenext$renderCleann), so the handler is found in the target's ClassNode by the mixin it came from
 * (Mixin's @MixinMerged) and its name's end. Only void handlers; Mixin writes the class with COMPUTE_FRAMES, so no frame is added.
 */
public final class MergedHandlerGate {
    static final String MIXIN_MERGED = "Lorg/spongepowered/asm/mixin/transformer/meta/MixinMerged;";

    /** Spell Blade Next's afterimage handler, gated by SpellbladeMagusScan.skip(). */
    public static final String SPELLBLADE_MIXIN = "com.spellbladenext.mixin.RenderMixin";
    public static final String SPELLBLADE_HANDLER = "$renderCleann";
    public static final String SPELLBLADE_GATE = "net/vulkanmod/compat/SpellbladeMagusScan";

    /** More Mob Variants' renderer hooks, whose NBT writes go to MobVariantNbt. */
    public static final String MOB_VARIANTS_MIXINS = "com.github.nyuppo.mixin.";
    /** Entity.saveWithoutId and addAdditionalSaveData by their names at run time: Fabric (intermediary), Forge (SRG), and the dev names. */
    static final Set<String> SAVE_WITHOUT_ID = Set.of("method_5647", "m_20240_", "saveWithoutId"),
            ADD_ADDITIONAL = Set.of("method_5652", "m_7380_", "addAdditionalSaveData");

    private MergedHandlerGate() {
    }

    /**
     * In every method of target that which accepts, each call of an entity's saveWithoutId(tag) becomes MobVariantNbt.save(entity, tag)
     * (its answer cast back to the tag's type), and each addAdditionalSaveData(tag) MobVariantNbt.saveAdditional(entity, tag). The stack
     * takes and leaves the same values. The number of calls rewritten.
     */
    public static int redirectNbtCalls(ClassNode target, Predicate<MethodNode> which, String owner) {
        int rewritten = 0;
        for (MethodNode m : target.methods) {
            if (!which.test(m)) continue;
            for (var insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (!(insn instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKEVIRTUAL) continue;
                Type[] args = Type.getArgumentTypes(call.desc);
                if (args.length != 1 || args[0].getSort() != Type.OBJECT) continue;
                Type ret = Type.getReturnType(call.desc);
                MethodInsnNode replacement;
                if (SAVE_WITHOUT_ID.contains(call.name) && ret.equals(args[0])) {
                    replacement = new MethodInsnNode(Opcodes.INVOKESTATIC, owner, MobVariantNbt.SAVE,
                            "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", false);
                    m.instructions.insert(call, new TypeInsnNode(Opcodes.CHECKCAST, ret.getInternalName()));
                } else if (ADD_ADDITIONAL.contains(call.name) && ret == Type.VOID_TYPE) {
                    replacement = new MethodInsnNode(Opcodes.INVOKESTATIC, owner, MobVariantNbt.SAVE_ADDITIONAL,
                            "(Ljava/lang/Object;Ljava/lang/Object;)V", false);
                } else {
                    continue;
                }
                m.instructions.set(call, replacement);
                insn = replacement;
                rewritten++;
            }
        }
        return rewritten;
    }

    /** Methods merged from a mixin whose class name starts with prefix. */
    public static Predicate<MethodNode> mergedFromPackage(String prefix) {
        return m -> mixinOf(m.invisibleAnnotations, prefix) || mixinOf(m.visibleAnnotations, prefix);
    }

    private static boolean mixinOf(List<AnnotationNode> annotations, String prefix) {
        if (annotations == null) return false;
        for (AnnotationNode a : annotations) {
            if (!MIXIN_MERGED.equals(a.desc) || a.values == null) continue;
            for (int i = 0; i + 1 < a.values.size(); i += 2) {
                if ("mixin".equals(a.values.get(i)) && a.values.get(i + 1) instanceof String s && s.startsWith(prefix)) return true;
            }
        }
        return false;
    }

    /**
     * Gates every void method of target merged from mixin whose name ends with nameEnd: at its start, gateOwner.skip()Z, and a return
     * when it says true. The number of methods gated.
     */
    public static int gate(ClassNode target, String mixin, String nameEnd, String gateOwner) {
        int gated = 0;
        for (MethodNode m : target.methods) {
            if (!m.name.endsWith(nameEnd) || Type.getReturnType(m.desc) != Type.VOID_TYPE || !mergedFrom(m, mixin)) continue;
            if (alreadyGated(m, gateOwner)) continue;
            InsnList head = new InsnList();
            LabelNode run = new LabelNode();
            head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, gateOwner, "skip", "()Z", false));
            head.add(new JumpInsnNode(Opcodes.IFEQ, run));
            head.add(new InsnNode(Opcodes.RETURN));
            head.add(run);
            m.instructions.insert(head);
            gated++;
        }
        return gated;
    }

    /** Whether m carries @MixinMerged(mixin = mixin). */
    static boolean mergedFrom(MethodNode m, String mixin) {
        return hasMixin(m.invisibleAnnotations, mixin) || hasMixin(m.visibleAnnotations, mixin);
    }

    private static boolean hasMixin(List<AnnotationNode> annotations, String mixin) {
        if (annotations == null) return false;
        for (AnnotationNode a : annotations) {
            if (!MIXIN_MERGED.equals(a.desc) || a.values == null) continue;
            for (int i = 0; i + 1 < a.values.size(); i += 2) {
                if ("mixin".equals(a.values.get(i)) && mixin.equals(a.values.get(i + 1))) return true;
            }
        }
        return false;
    }

    private static boolean alreadyGated(MethodNode m, String gateOwner) {
        for (var insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn instanceof MethodInsnNode call) return call.owner.equals(gateOwner) && call.name.equals("skip");
            if (insn.getOpcode() >= 0) return false;
        }
        return false;
    }
}
