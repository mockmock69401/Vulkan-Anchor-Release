package net.vulkanmod.visuals.dh;

import com.seibel.distanthorizons.api.interfaces.render.renderDef.IDhApiBlockTextureAtlas;

import java.nio.ByteBuffer;

/**
 * DH 3.4.1's block texture atlas, as the fork takes it: nowhere, LODs are drawn in their colours (DhRenderDefinition
 * .getTextureAtlasWrapper). A class of its own so that only DH 3.4.1 and later, which have IDhApiBlockTextureAtlas, load it.
 */
final class DhNoAtlas implements IDhApiBlockTextureAtlas {
    private static final DhNoAtlas INSTANCE = new DhNoAtlas();

    private DhNoAtlas() {
    }

    static IDhApiBlockTextureAtlas get() {
        return INSTANCE;
    }

    @Override
    public void writeToTexture(ByteBuffer pixels, int x, int y, int width, int height) {
    }

    @Override
    public void tryCreateOrResize(int width, int height) {
    }

    @Override
    public void beforeWriteToTexture() {
    }

    @Override
    public void afterWriteToTexture() {
    }
}
