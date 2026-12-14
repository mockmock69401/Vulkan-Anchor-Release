package dev.vulkanfix.mixin.customitemattributes;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 2026-12-13: Custom Item Attributes answers every item's attribute modifiers (each stack and slot, through Fabric API's
 * ModifyItemAttributeModifiersCallback) by walking its whole config (Prominence's 106 overrides) and, for each entry, parsing a new
 * ResourceLocation and looking it up in the item registry (ItemProperty.getItem). The first search builds the creative search tree from
 * every item's tooltip, which asks for the modifiers of every slot, so that walk ran millions of times: 70% of the freeze in JFR. An
 * entry's item is now looked up once and kept while its id stays the same (a config reload makes new entries). An id not found yet
 * (air) is looked up again next time, as before. The fields are transient: the mod reads and writes this class with Gson, which
 * failed on an Item field.
 */
@Pseudo
@Mixin(targets = "elocindev.customitemattributes.api.ItemProperty", remap = false)
public abstract class ItemPropertyItemMixin {
    @Shadow(remap = false)
    public String item;

    @Unique
    private transient String vulkanfix$itemId;
    @Unique
    private transient Item vulkanfix$item;

    @Inject(method = "getItem", at = @At("HEAD"), cancellable = true, remap = false)
    private void vulkanfix$cachedItem(CallbackInfoReturnable<Item> cir) {
        String id = this.item;
        if (id == null) return;
        Item kept = this.vulkanfix$item;
        if (kept != null && id.equals(this.vulkanfix$itemId)) {
            cir.setReturnValue(kept);
            return;
        }
        ResourceLocation location = ResourceLocation.tryParse(id);
        if (location == null) return;//the mod's own path reports it as before
        Item found = BuiltInRegistries.ITEM.get(location);
        if (found != Items.AIR) {
            this.vulkanfix$itemId = id;
            this.vulkanfix$item = found;
        }
        cir.setReturnValue(found);
    }
}
