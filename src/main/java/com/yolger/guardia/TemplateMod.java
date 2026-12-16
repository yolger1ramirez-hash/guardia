package com.yolger.guardia;

import com.yolger.guardia.entity.AldeanoGuardiaEntity;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.context.UseOnContext;

public class TemplateMod implements ModInitializer {
	public static final String MOD_ID = "guardia";

	public static final ResourceKey<EntityType<?>> ALDEANO_GUARDIA_KEY = ResourceKey.create(
		Registries.ENTITY_TYPE,
		Identifier.fromNamespaceAndPath(MOD_ID, "aldeano_guardia")
	);

	public static final EntityType<AldeanoGuardiaEntity> ALDEANO_GUARDIA = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ALDEANO_GUARDIA_KEY,
		EntityType.Builder.of(AldeanoGuardiaEntity::new, MobCategory.CREATURE)
			.sized(0.6F, 1.95F)
			.build(ALDEANO_GUARDIA_KEY)
	);

	public static final ResourceKey<Item> ALDEANO_GUARDIA_EGG_KEY = ResourceKey.create(
		Registries.ITEM,
		Identifier.fromNamespaceAndPath(MOD_ID, "aldeano_guardia_spawn_egg")
	);

	public static final Item ALDEANO_GUARDIA_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ALDEANO_GUARDIA_EGG_KEY,
		new SpawnEggItem(new Item.Properties().setId(ALDEANO_GUARDIA_EGG_KEY).spawnEgg(ALDEANO_GUARDIA)) {
			@Override
			public InteractionResult useOn(UseOnContext context) {
				var level = context.getLevel();
				var pos = context.getClickedPos().relative(context.getClickedFace());
				var player = context.getPlayer();
				if (!level.isClientSide() && level instanceof ServerLevel serverLevel) {
					AldeanoGuardiaEntity guardia = ALDEANO_GUARDIA.create(serverLevel, null, pos, EntitySpawnReason.SPAWN_ITEM_USE, true, false);
					if (guardia != null) {
						if (player != null) {
							guardia.setDueno(player);
						}
						serverLevel.addFreshEntity(guardia);
						if (player == null || !player.getAbilities().instabuild) {
							context.getItemInHand().shrink(1);
						}
					}
				}
				return InteractionResult.SUCCESS;
			}
		}
	);

	@Override
	public void onInitialize() {
		FabricDefaultAttributeRegistry.register(ALDEANO_GUARDIA, AldeanoGuardiaEntity.createAttributes());
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> {
			entries.accept(ALDEANO_GUARDIA_SPAWN_EGG);
		});

		ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> {
			String texto = message.signedContent().toLowerCase().trim();
			if (!texto.startsWith("mina ")
				&& !texto.startsWith("tala")
				&& !texto.startsWith("ataca ")
				&& !texto.equals("para")
				&& !texto.equals("sigueme")
				&& !texto.equals("dame")
				&& !texto.equals("mochila")
				&& !texto.equals("monta")
				&& !texto.equals("baja")) {
				return;
			}
			var box = sender.getBoundingBox().inflate(100.0D);
			var guardias = sender.level().getEntitiesOfClass(
				AldeanoGuardiaEntity.class,
				box,
				g -> g.getDueno() != null && g.getDueno().getUUID().equals(sender.getUUID())
			);
			for (AldeanoGuardiaEntity guardia : guardias) {
				guardia.recibirOrdenChat(texto, sender);
			}
		});
	}
}
