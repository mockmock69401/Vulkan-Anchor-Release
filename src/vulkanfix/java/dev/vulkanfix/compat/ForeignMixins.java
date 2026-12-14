package dev.vulkanfix.compat;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.extensibility.IMixinConfig;
import org.spongepowered.asm.mixin.transformer.Config;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;

/**
 * Another mod's mixin that cannot load without a mod this renderer turns off, taken out of that mod's mixin config before Mixin
 * reads it. 2026-12-14: Accessories (Fabric) always
 * applies sodium.MPOATVConstructingVertexConsumerMixin_SodiumImpl, which makes its MPOATVConstructingVertexConsumer implement
 * Sodium's VertexBufferWriter, and IncompatibleModDisabler turns Sodium off, so that class could not be defined and the first
 * accessory drawn crashed the game. Without Sodium nothing calls that interface: the consumer draws through vanilla's path.
 * Mixin selects every pending config (each plugin's onLoad, VulkanfixMixinPlugin's among them) before it prepares any (reads its
 * mixin lists), so a config not yet prepared is changed here: one still waiting in Mixins.getConfigs(), or one selected in this
 * pass (MixinProcessor's pendingConfigs). A mixin is dropped only while the class it needs is missing.
 */
public final class ForeignMixins {
    //slf4j, as the other early vulkanfix code: Initializer would load the game's classes during Mixin's config selection
    private static final Logger LOGGER = LoggerFactory.getLogger("vulkanfix");
    /** A mixin of config (relative to its package, as the config lists it) that needs requiredClass. */
    record Drop(String config, String mixin, String requiredClass) {
    }

    static final List<Drop> DROPS = List.of(
            new Drop("accessories-fabric.mixins.json", "sodium.MPOATVConstructingVertexConsumerMixin_SodiumImpl",
                    "net.caffeinemc.mods.sodium.api.vertex.buffer.VertexBufferWriter"));
    private static final String[] LISTS = {"mixinClasses", "mixinClassesClient", "mixinClassesServer"};

    private ForeignMixins() {
    }

    /** The entries of config's mixin list to take out: those listed in drops whose required class is missing. */
    static List<String> toDrop(String config, List<String> mixins, List<Drop> drops, Predicate<String> classPresent) {
        List<String> out = new ArrayList<>();
        if (mixins == null) return out;
        for (Drop d : drops) {
            if (d.config().equals(config) && mixins.contains(d.mixin()) && !classPresent.test(d.requiredClass())) out.add(d.mixin());
        }
        return out;
    }

    /** VulkanfixMixinPlugin.onLoad: the configs not yet prepared lose the mixins they cannot load. Never throws. */
    public static void apply() {
        //-Dvulkanfix.keepForeignMixins=true leaves every config as its mod wrote it (to compare)
        if (Boolean.getBoolean("vulkanfix.keepForeignMixins")) return;
        try {
            ClassLoader loader = ForeignMixins.class.getClassLoader();
            Predicate<String> present = name -> loader.getResource(name.replace('.', '/') + ".class") != null;
            List<Object> configs = new ArrayList<>();
            for (Config handle : Mixins.getConfigs()) configs.add(handle.getConfig());
            configs.addAll(pendingConfigs());
            for (Object config : configs) drop(config, present);
        } catch (Throwable t) {
            LOGGER.warn("Could not check other mods' mixin configs for mixins that need a disabled mod", t);
        }
    }

    private static void drop(Object config, Predicate<String> present) throws ReflectiveOperationException {
        //MixinConfig is package-private: its name through the public interface
        String name = ((IMixinConfig) config).getName();
        for (String list : LISTS) {
            Field f = config.getClass().getDeclaredField(list);
            f.setAccessible(true);
            @SuppressWarnings("unchecked")
            List<String> mixins = (List<String>) f.get(config);
            List<String> gone = toDrop(name, mixins, DROPS, present);
            if (gone.isEmpty()) continue;
            List<String> kept = new ArrayList<>(mixins);
            kept.removeAll(gone);
            f.set(config, kept);
            LOGGER.info("Mixin config {}: left out {} (the class it needs is not loaded)", name, gone);
        }
    }

    /** The configs Mixin selected in this pass and has not prepared yet (MixinTransformer.processor.pendingConfigs). */
    private static Collection<?> pendingConfigs() throws ReflectiveOperationException {
        Object transformer = MixinEnvironment.getCurrentEnvironment().getActiveTransformer();
        if (transformer == null) return List.of();
        Field p = transformer.getClass().getDeclaredField("processor");
        p.setAccessible(true);
        Object processor = p.get(transformer);
        Field pending = processor.getClass().getDeclaredField("pendingConfigs");
        pending.setAccessible(true);
        return new ArrayList<>((Collection<?>) pending.get(processor));
    }
}
