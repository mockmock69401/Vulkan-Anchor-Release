package dev.vulkanfix.compat;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.vulkanfix.mixin.mobvariants.EntityNbtAccessor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.vulkanmod.loader.Loader;
import net.vulkanmod.visuals.config.VisualsConfig;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 2026-12-21 (Prominence II's overworld; Experimental > Mod Compatibility): More Mob Variants picks a mob's
 * texture by writing the whole mob to NBT (Entity.saveWithoutId or addAdditionalSaveData, attributes, brain and every mod's components)
 * and reading its VariantID, in 11 renderer hooks and 3 layers of its own, for every mob drawn, every frame: 12 to 19 % of the render
 * thread with 80 animals around (JFR, verify-runs prom-final1), and the garbage behind the G1 pauses.
 *
 * <p>With the switch on, those calls come here (MergedHandlerGate.redirectNbtCalls). On the render thread a mob is written once a client
 * tick and the same tag's entries are put into the caller's: the hooks only read them. The cache is emptied at the start of each client
 * tick, so a change reaches the picture at the next tick at the latest (0.05 s), as a variant arriving between ticks would anyway on the
 * frame after. Other threads, and the switch off, write the mob as before.</p>
 */
public final class MobVariantNbt {
    /** The class the rewritten calls go to, and its methods (each (Object entity, Object tag)). */
    public static final String OWNER = "dev/vulkanfix/compat/MobVariantNbt";
    public static final String SAVE = "save", SAVE_ADDITIONAL = "saveAdditional";

    //Render thread only
    private static final Map<Object, CompoundTag> WHOLE = new IdentityHashMap<>(), ADDITIONAL = new IdentityHashMap<>();
    private static boolean listening;

    private MobVariantNbt() {
    }

    /** The switch (Experimental > Mod Compatibility). */
    public static boolean enabled() {
        VisualsConfig c = VisualsConfig.get();
        return c != null && c.compatMobVariantNbt;
    }

    /** In place of entity.saveWithoutId(tag). */
    public static Object save(Object entity, Object tag) {
        Entity e = (Entity) entity;
        CompoundTag out = (CompoundTag) tag;
        if (!enabled() || !RenderSystem.isOnRenderThread()) return e.saveWithoutId(out);
        listen();
        copyInto(kept(WHOLE, e, k -> e.saveWithoutId(k)), out);
        return out;
    }

    /** In place of entity.addAdditionalSaveData(tag). */
    public static void saveAdditional(Object entity, Object tag) {
        Entity e = (Entity) entity;
        CompoundTag out = (CompoundTag) tag;
        if (!enabled() || !RenderSystem.isOnRenderThread()) {
            ((EntityNbtAccessor) e).vulkanfix$addAdditionalSaveData(out);
            return;
        }
        listen();
        copyInto(kept(ADDITIONAL, e, k -> ((EntityNbtAccessor) e).vulkanfix$addAdditionalSaveData(k)), out);
    }

    /** This tick's tag of entity in cache, written by write the first time it is asked for. */
    static CompoundTag kept(Map<Object, CompoundTag> cache, Object entity, Consumer<CompoundTag> write) {
        CompoundTag kept = cache.get(entity);
        if (kept == null) {
            kept = new CompoundTag();
            write.accept(kept);
            cache.put(entity, kept);
        }
        return kept;
    }

    private static void listen() {
        if (!listening) {
            listening = true;
            Loader.onClientTickStart(MobVariantNbt::forget);
        }
    }

    /** Every kept tag goes (the start of each client tick). */
    static void forget() {
        WHOLE.clear();
        ADDITIONAL.clear();
    }

    /** from's entries put into to, the same tags (read only by the hooks). */
    static void copyInto(CompoundTag from, CompoundTag to) {
        for (String key : from.getAllKeys()) to.put(key, from.get(key));
    }
}
