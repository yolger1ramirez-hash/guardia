package com.yolger.guardia;

import com.yolger.guardia.entity.AldeanoGuardiaEntity;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.component.WrittenBookContent;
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
							var existentes = serverLevel.getEntitiesOfClass(
								AldeanoGuardiaEntity.class,
								player.getBoundingBox().inflate(256.0D),
								g -> g.isAlive() && g.getDueno() != null && g.getDueno().getUUID().equals(player.getUUID())
							);
							int cantidad = existentes.size();
							String rangoAsignado;
							if (cantidad == 0) {
								rangoAsignado = "CAPITAN";
							} else if (cantidad == 1) {
								rangoAsignado = "GENERAL";
							} else if (cantidad == 2) {
								rangoAsignado = "SUBGENERAL";
							} else {
								rangoAsignado = "SOLDADO";
							}

							guardia.setDueno(player);
							guardia.setRangoMilitar(rangoAsignado);

							if (rangoAsignado.equals("CAPITAN")) {
								guardia.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
								guardia.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
								guardia.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
								guardia.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
								guardia.equiparArmaInicial(new ItemStack(Items.IRON_SWORD));
							}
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

	private static ItemStack crearLibroManual() {
		ItemStack libro = new ItemStack(Items.WRITTEN_BOOK);
		List<Filterable<Component>> paginas = List.of(
			Filterable.passThrough(Component.literal(
				"MANUAL DE GUARDIAS\n" +
				"==================\n\n" +
				"Jerarquia al invocar:\n" +
				"1ro: Capitan (Full Hierro)\n" +
				"2do: General\n" +
				"3ro: Subgeneral\n" +
				"4to+: Soldado\n\n" +
				"Clic derecho con armas, armadura, herramientas, escudo o pan (hasta 64)."
			)),
			Filterable.passThrough(Component.literal(
				"ORDENES DE CHAT (1/2)\n" +
				"====================\n\n" +
				"- sigueme: Te sigue\n" +
				"- para: Se detiene\n" +
				"- ven: Se teletransporta\n" +
				"- formacion: Escolta\n" +
				"- mochila: Abre mochila\n" +
				"- dame: Suelta mochila\n" +
				"- monta / baja: Caballo"
			)),
			Filterable.passThrough(Component.literal(
				"ORDENES DE CHAT (2/2)\n" +
				"====================\n\n" +
				"- ataca <jugador>\n" +
				"- caza: Caza animales\n" +
				"- tala madera\n" +
				"- mina diamante\n" +
				"- mina hierro / oro\n" +
				"- mina carbon / piedra\n" +
				"- mina tierra / obsidiana"
			)),
			Filterable.passThrough(Component.literal(
				"NIVELES Y HABILIDADES\n" +
				"====================\n\n" +
				"- Nv. 3: Velocidad I\n" +
				"- Nv. 5: Regen + Fuego\n" +
				"- Nv. 8: Resistencia I\n" +
				"- Nv. 12: Fuerza I\n" +
				"- Nv. 20: Golpe Sismico\n" +
				"- Nv. 25: +5 Corazones"
			)),
			Filterable.passThrough(Component.literal(
				"RANGO MAXIMO (NV. 30)\n" +
				"====================\n\n" +
				"- Capitan: Recibe Espada de Netherite Filo 10, Empuje 2, Aspecto Igneo 2.\n" +
				"- Demas rangos: Su armadura se encanta con Proteccion 3 y Espinas 3."
			)),
			Filterable.passThrough(Component.literal(
				"EXTRAS TACTICOS\n" +
				"====================\n\n" +
				"- Shift + Clic derecho: Abre mochila de 27 slots.\n" +
				"- Cuerno de Cabra: Llama a todos tus guardias.\n" +
				"- Etiqueta (Name Tag): Cambia su nombre."
			))
		);

		libro.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
			Filterable.passThrough("Manual del Guardia"),
			"Yolger",
			0,
			paginas,
			true
		));
		return libro;
	}

	@Override
	public void onInitialize() {
		FabricDefaultAttributeRegistry.register(ALDEANO_GUARDIA, AldeanoGuardiaEntity.createAttributes());
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> {
			entries.accept(ALDEANO_GUARDIA_SPAWN_EGG);
		});

		// Entregar manual al entrar por primera vez al mundo/servidor
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			ServerPlayer player = handler.getPlayer();
			if (!player.getTags().contains("guardia_manual_entregado")) {
				player.addTag("guardia_manual_entregado");
				ItemStack manual = crearLibroManual();
				if (!player.getInventory().add(manual)) {
					player.drop(manual, false);
				}
			}
		});

		// Llamada instantánea con Cuerno de Cabra
		UseItemCallback.EVENT.register((player, level, hand) -> {
			ItemStack stack = player.getItemInHand(hand);
			if (!level.isClientSide() && stack.is(Items.GOAT_HORN)) {
				var guardias = level.getEntitiesOfClass(
					AldeanoGuardiaEntity.class,
					player.getBoundingBox().inflate(256.0D),
					g -> g.isAlive() && g.getDueno() != null && g.getDueno().getUUID().equals(player.getUUID())
				);
				if (!guardias.isEmpty()) {
					int indice = 0;
					for (AldeanoGuardiaEntity guardia : guardias) {
						guardia.acudirALlamada(player, indice++);
					}
					player.displayClientMessage(Component.literal("¡Has llamado a tus " + guardias.size() + " guardias!"), true);
				}
			}
			return InteractionResult.PASS;
		});

		ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> {
			String texto = message.signedContent().toLowerCase().trim();
			if (texto.equals("manual") || texto.equals("ayuda guardia")) {
				ItemStack manual = crearLibroManual();
				if (!sender.getInventory().add(manual)) {
					sender.drop(manual, false);
				}
				sender.displayClientMessage(Component.literal("Manual del Guardia entregado en tu inventario"), true);
				return;
			}
			if (!texto.startsWith("mina ")
				&& !texto.startsWith("tala")
				&& !texto.startsWith("ataca ")
				&& !texto.equals("para")
				&& !texto.equals("sigueme")
				&& !texto.equals("dame")
				&& !texto.equals("mochila")
				&& !texto.equals("monta")
				&& !texto.equals("baja")
				&& !texto.equals("ven")
				&& !texto.equals("formacion")
				&& !texto.equals("caza")) {
				return;
			}
			var box = sender.getBoundingBox().inflate(256.0D);
			var guardias = sender.level().getEntitiesOfClass(
				AldeanoGuardiaEntity.class,
				box,
				g -> g.getDueno() != null && g.getDueno().getUUID().equals(sender.getUUID())
			);
			int indice = 0;
			for (AldeanoGuardiaEntity guardia : guardias) {
				guardia.recibirOrdenChat(texto, sender, indice++);
			}
		});
	}
}
