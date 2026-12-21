package dev.vulkanfix.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** 2026-12-21: More Mob Variants' NBT of a mob, written once a client tick (MobVariantNbt). */
class MobVariantNbtTest {
    @AfterEach
    void forget() {
        MobVariantNbt.forget();
    }

    @Test
    void aMobIsWrittenOnceATickAndEachCallerGetsItsEntries() {
        Map<Object, CompoundTag> cache = new IdentityHashMap<>();
        Object cow = new Object(), pig = new Object();
        AtomicInteger writes = new AtomicInteger();
        String[] variant = {"moremobvariants:ashen"};
        for (int frame = 0; frame < 6; frame++) {
            CompoundTag out = new CompoundTag();
            MobVariantNbt.copyInto(MobVariantNbt.kept(cache, cow, k -> {
                writes.incrementAndGet();
                k.putString("VariantID", variant[0]);
                k.put("Attributes", new ListTag());
            }), out);
            assertEquals("moremobvariants:ashen", out.getString("VariantID"));
            assertTrue(out.contains("Attributes"));
        }
        assertEquals(1, writes.get());
        //another mob has its own entry
        CompoundTag other = MobVariantNbt.kept(cache, pig, k -> k.putString("VariantID", "moremobvariants:spotted"));
        assertEquals("moremobvariants:spotted", other.getString("VariantID"));
        //the next tick writes the mob again
        cache.clear();
        variant[0] = "moremobvariants:dark";
        CompoundTag out = new CompoundTag();
        MobVariantNbt.copyInto(MobVariantNbt.kept(cache, cow, k -> {
            writes.incrementAndGet();
            k.putString("VariantID", variant[0]);
        }), out);
        assertEquals("moremobvariants:dark", out.getString("VariantID"));
        assertEquals(2, writes.get());
    }

    @Test
    void copyKeepsTheCallersOwnEntries() {
        CompoundTag from = new CompoundTag();
        from.putString("VariantID", "a");
        CompoundTag to = new CompoundTag();
        to.putInt("Mine", 3);
        MobVariantNbt.copyInto(from, to);
        assertEquals(3, to.getInt("Mine"));
        assertEquals("a", to.getString("VariantID"));
        assertEquals(1, from.size());
    }
}
