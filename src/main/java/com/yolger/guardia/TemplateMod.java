package com.yolger.guardia;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.yolger.guardia.entity.AldeanoGuardiaEntity;
import java.util.Locale;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.commands.Commands;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class TemplateMod implements ModInitializer {
	public static final String MOD_ID = "guardia";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static final ResourceKey<EntityType<?>> ALDEANO_GUARDIA_KEY = ResourceKey.create(
		Registries.ENTITY_TYPE,
		Identifier.fromNamespaceAndPath(MOD_ID, "aldeano_guardia")
	);

	public static final EntityType<AldeanoGuardiaEntity> ALDEANO_GUARDIA = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ALDEANO_GUARDIA_KEY,
		EntityType.Builder.<AldeanoGuardiaEntity>of(AldeanoGuardiaEntity::new, MobCategory.CREATURE)
			.sized(0.6F, 1.95F)
			.clientTrackingRange(10)
			.build(ALDEANO_GUARDIA_KEY)
	);

	@Override
	public void onInitialize() {
		LOGGER.info("Inicializando mod Guardia...");
		FabricDefaultAttributeRegistry.register(ALDEANO_GUARDIA, AldeanoGuardiaEntity.createAttributes());

		// Reaccion inmediata cuando el dueno golpea a otra entidad
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamageTaken, damageTaken, blocked) -> {
			if (entity == null || !entity.isAlive() || entity.level().isClientSide()) {
				return;
			}
			if (source.getEntity() instanceof ServerPlayer atacante) {
				if (entity instanceof AldeanoGuardiaEntity g && g.esAmigoOPropiaFamilia(atacante)) {
					return;
				}
				var guardiasCercanos = atacante.level().getEntitiesOfClass(
					AldeanoGuardiaEntity.class,
					atacante.getBoundingBox().inflate(28.0D),
					g -> g.isAlive()
						&& atacante.getUUID().equals(g.getDuenoUuid())
						&& !g.estaQuieto()
						&& !g.esAmigoOPropiaFamilia(entity)
				);
				for (AldeanoGuardiaEntity guardia : guardiasCercanos) {
					guardia.equiparHerramienta("COMBATE");
					guardia.setTarget(entity);
				}
			}
		});

		// Escuchar ordenes por chat normal
		ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> {
			if (sender == null) {
				return;
			}
			String texto = message.signedContent().trim().toLowerCase(Locale.ROOT);
			if (texto.isEmpty()) {
				return;
			}
			enviarOrdenAGuardias(sender, texto);
		});

		// Comando /guardia <orden> por si el chat normal esta filtrado o quieres enviarlo como comando
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			dispatcher.register(
				Commands.literal("guardia")
					.then(Commands.argument("orden", StringArgumentType.greedyString())
						.executes(ctx -> {
							ServerPlayer sender = ctx.getSource().getPlayerOrException();
							String orden = StringArgumentType.getString(ctx, "orden").trim().toLowerCase(Locale.ROOT);
							enviarOrdenAGuardias(sender, orden);
							return 1;
						}))
			);
		});
	}

	private static void enviarOrdenAGuardias(ServerPlayer sender, String texto) {
		var guardias = sender.level().getEntitiesOfClass(
			AldeanoGuardiaEntity.class,
			sender.getBoundingBox().inflate(32.0D),
			g -> g.isAlive() && (g.getDuenoUuid() == null || sender.getUUID().equals(g.getDuenoUuid()))
		);

		if (guardias.isEmpty()) {
			return;
		}

		for (AldeanoGuardiaEntity guardia : guardias) {
			if (guardia.getDuenoUuid() == null) {
				guardia.setDueno(sender);
			}
			guardia.recibirOrdenChat(texto, sender);
		}
		sender.displayClientMessage(Component.literal("Orden enviada a tus guardias: " + texto), true);
	}
}
