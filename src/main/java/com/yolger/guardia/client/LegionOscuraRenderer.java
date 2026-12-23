package com.yolger.guardia.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Mob;

public class LegionOscuraRenderer<T extends Mob> extends HumanoidMobRenderer<T, HumanoidRenderState, HumanoidModel<HumanoidRenderState>> {
	private final Identifier textura;
	private final boolean ocultarCapaCasco;

	public LegionOscuraRenderer(EntityRendererProvider.Context context, String rutaTextura) {
		super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
		this.textura = Identifier.fromNamespaceAndPath("guardia", rutaTextura);
		this.ocultarCapaCasco = rutaTextura.contains("soldado_oscuro");
		this.addLayer(new HumanoidArmorLayer<>(
			this,
			ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, context.getModelSet(), HumanoidModel::new),
			context.getEquipmentRenderer()
		));
	}

	@Override
	public HumanoidRenderState createRenderState() {
		return new HumanoidRenderState();
	}

	@Override
	public void extractRenderState(T entity, HumanoidRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		if (this.ocultarCapaCasco) {
			this.model.hat.visible = false;
		}
	}

	@Override
	public Identifier getTextureLocation(HumanoidRenderState state) {
		return this.textura;
	}
}
