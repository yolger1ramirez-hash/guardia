package com.yolger.guardia;

import com.yolger.guardia.client.AldeanoGuardiaRenderer;
import com.yolger.guardia.client.LegionOscuraRenderer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

public class TemplateModClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		EntityRendererRegistry.register(TemplateMod.ALDEANO_GUARDIA, AldeanoGuardiaRenderer::new);
		EntityRendererRegistry.register(TemplateMod.CAPITAN_OSCURO, ctx -> new LegionOscuraRenderer<>(ctx, "textures/entity/capitan_oscuro.png"));
		EntityRendererRegistry.register(TemplateMod.SOLDADO_OSCURO, ctx -> new LegionOscuraRenderer<>(ctx, "textures/entity/soldado_oscuro.png"));
	}
}
