package dev.vulkanfix.compat;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 2026-12-14 (crash wearing a trinket on Prominence II: Accessories' Sodium mixin with Sodium turned off): another mod's mixin that
 * needs a missing class is left out of its config, only while that class is missing, and Mixin still keeps the fields read.
 */
class ForeignMixinsTest {
    private static final String CONFIG = "accessories-fabric.mixins.json";
    private static final String SODIUM_MIXIN = "sodium.MPOATVConstructingVertexConsumerMixin_SodiumImpl";

    @Test
    void accessoriesSodiumMixinIsDroppedOnlyWithoutSodium() {
        List<String> client = List.of(SODIUM_MIXIN);
        assertEquals(List.of(SODIUM_MIXIN), ForeignMixins.toDrop(CONFIG, client, ForeignMixins.DROPS, name -> false));
        assertEquals(List.of(), ForeignMixins.toDrop(CONFIG, client, ForeignMixins.DROPS, name -> true), "Sodium there: kept");
        assertEquals(List.of(), ForeignMixins.toDrop("other.mixins.json", client, ForeignMixins.DROPS, name -> false), "another config");
        assertEquals(List.of(), ForeignMixins.toDrop(CONFIG, List.of("LivingEntityMixin"), ForeignMixins.DROPS, name -> false));
        assertEquals(List.of(), ForeignMixins.toDrop(CONFIG, null, ForeignMixins.DROPS, name -> false), "a list the config leaves out");
        assertTrue(ForeignMixins.DROPS.stream().anyMatch(d -> d.requiredClass().equals("net.caffeinemc.mods.sodium.api.vertex.buffer.VertexBufferWriter")));
    }

    @Test
    void mixinStillHasTheFieldsRead() throws Exception {
        Class<?> config = Class.forName("org.spongepowered.asm.mixin.transformer.MixinConfig");
        for (String f : new String[]{"mixinClasses", "mixinClassesClient", "mixinClassesServer"}) {
            assertEquals(List.class, config.getDeclaredField(f).getType(), f);
        }
        assertTrue(org.spongepowered.asm.mixin.extensibility.IMixinConfig.class.isAssignableFrom(config), "MixinConfig is an IMixinConfig");
        Class<?> transformer = Class.forName("org.spongepowered.asm.mixin.transformer.MixinTransformer");
        Class<?> processor = transformer.getDeclaredField("processor").getType();
        assertEquals(List.class, processor.getDeclaredField("pendingConfigs").getType());
    }

    @Test
    void applyNeverThrows() {
        assertDoesNotThrow(ForeignMixins::apply);
    }
}
