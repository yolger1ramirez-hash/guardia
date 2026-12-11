package com.yolger.guardia;

import com.yolger.guardia.client.AldeanoGuardiaRenderer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

public class TemplateModClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		EntityRendererRegistry.register(TemplateMod.ALDEANO_GUARDIA, AldeanoGuardiaRenderer::new);
	}
}
