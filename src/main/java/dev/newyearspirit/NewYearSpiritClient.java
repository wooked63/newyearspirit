package dev.newyearspirit;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

public class NewYearSpiritClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(NewYearSpirit.GRINCH, GrinchRenderer::new);
    }
}
