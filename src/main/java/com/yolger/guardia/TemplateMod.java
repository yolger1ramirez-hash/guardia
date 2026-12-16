package com.yolger.guardia;

import com.yolger.guardia.entity.AldeanoGuardiaEntity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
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
	private static final Set<UUID> JUGADORES_CON_MANUAL = new HashSet<>();
	private static final Map<UUID, Integer> CONTADOR_GUARDIAS = new HashMap<>();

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
							var existentes = serverLevel.getEntitiesOfClass(
								AldeanoGuardiaEntity.class,
								player.getBoundingBox().inflate(256.0D),
								g -> g.getDueno() != null && g.getDueno().getUUID().equals(player.getUUID())
							);
							int numeroAsignado = CONTADOR_GUARDIAS.getOrDefault(player.getUUID(), existentes.size()) + 1;
							CONTADOR_GUARDIAS.put(player.getUUID(), numeroAsignado);
							guardia.setNumeroGuardia(numeroAsignado);

							boolean hayCapitan = existentes.stream().anyMatch(g -> g.getRangoMilitar().equals("CAPITAN"));
							boolean hayGeneral = existentes.stream().anyMatch(g -> g.getRangoMilitar().equals("GENERAL"));
							boolean haySubgeneral = existentes.stream().anyMatch(g -> g.getRangoMilitar().equals("SUBGENERAL"));

							String rangoAsignado;
							if (!hayCapitan) {
								rangoAsignado = "CAPITAN";
							} else if (!hayGeneral) {
								rangoAsignado = "GENERAL";
							} else if (!haySubgeneral) {
								rangoAsignado = "SUBGENERAL";
							} else {
								rangoAsignado = "SOLDADO";
							}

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

	public static ItemStack crearManualGuardia() {
		ItemStack libro = new ItemStack(Items.WRITTEN_BOOK);
		List<Filterable<Component>> paginas = new ArrayList<>();

		paginas.add(Filterable.passThrough(Component.literal(
			"=== MANUAL DEL GUARDIA ===\n\n" +
			"1. JERARQUIA MILITAR:\n" +
			"- 1ro: Capitan 1 (sale con armadura y espada de hierro)\n" +
			"- 2do: General 2\n" +
			"- 3ro: Subgeneral 3\n" +
			"- 4to+: Soldado 4+\n\n" +
			"Si cae un superior, el siguiente asciende automaticamente."
		)));

		paginas.add(Filterable.passThrough(Component.literal(
			"2. ORDENES DE COMBATE:\n" +
			"- sigueme : Te sigue y defiende.\n" +
			"- para : Vigila quieto en su sitio.\n" +
			"- formacion : Se forman en filas y columnas quietos.\n" +
			"- ven : Teletransporta tus guardias a tu lado (o usa Cuerno de Cabra).\n" +
			"- ataca <jugador> : Ataca al jugador indicado."
		)));

		paginas.add(Filterable.passThrough(Component.literal(
			"3. TRABAJO Y CANTIDADES:\n" +
			"- mina <mineral> : diamante, hierro, oro, carbon, piedra, tierra, obsidiana.\n" +
			"- mina 10 diamante : Mina esa cantidad exacta y avisa.\n" +
			"- tala 20 madera : Tala troncos hasta completar.\n" +
			"- caza : Caza animales y guarda carne/cuero."
		)));

		paginas.add(Filterable.passThrough(Component.literal(
			"4. ORDENES POR NUMERO O NOMBRE:\n" +
			"- Por numero: '4 mina 16 hierro' o '2 ven'\n" +
			"- Varios juntos: '1 3 4 tala 12 madera'\n" +
			"- Por nombre/rango: 'pedro mina diamante' o 'general ven'\n" +
			"- Sin prefijo: obedecen todos tus guardias."
		)));

		paginas.add(Filterable.passThrough(Component.literal(
			"5. CABALLOS Y MOCHILA:\n" +
			"- monta / baja : Montan o bajan de caballos cercanos.\n" +
			"- mochila (o Shift + clic derecho): Abre su inventario de 27 espacios.\n" +
			"- dame : Te entrega todo lo recolectado.\n" +
			"- Dales pan (hasta 64) para que se curen solos."
		)));

		paginas.add(Filterable.passThrough(Component.literal(
			"6. NIVELES (MAX NV. 30):\n" +
			"- Nv. 3: Velocidad I\n" +
			"- Nv. 5: Regeneracion + Inmune al fuego\n" +
			"- Nv. 8: Resistencia I\n" +
			"- Nv. 12: Fuerza I\n" +
			"- Nv. 20: Golpe Sismico\n" +
			"- Nv. 25: +5 corazones extra\n" +
			"- Nv. 30: Espada Legendaria (Capitan) o Armadura Proteccion III + Espinas III (Tropas)."
		)));

		libro.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
			Filterable.passThrough("Manual del Guardia"),
			"Yolger",
			0,
			paginas,
			true
		));
		return libro;
	}

	private static void entregarManualSiFalta(ServerPlayer player) {
		if (!JUGADORES_CON_MANUAL.contains(player.getUUID())) {
			JUGADORES_CON_MANUAL.add(player.getUUID());
			ItemStack manual = crearManualGuardia();
			if (!player.getInventory().add(manual)) {
				player.drop(manual, false);
			}
		}
	}

	private static boolean esOrdenValida(String texto) {
		String limpio = texto.replace(",", " ").trim().replaceAll("\\s+", " ");
		String[] partes = limpio.split(" ");
		for (String p : partes) {
			if (p.equals("mina") || p.equals("tala") || p.equals("talar") || p.equals("minar")
				|| p.equals("para") || p.equals("sigueme") || p.equals("dame") || p.equals("mochila")
				|| p.equals("monta") || p.equals("baja") || p.equals("ataca") || p.equals("ven")
				|| p.equals("formacion") || p.equals("caza")) {
				return true;
			}
		}
		return false;
	}

	@Override
	public void onInitialize() {
		FabricDefaultAttributeRegistry.register(ALDEANO_GUARDIA, AldeanoGuardiaEntity.createAttributes());
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> {
			entries.accept(ALDEANO_GUARDIA_SPAWN_EGG);
		});

		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			entregarManualSiFalta(handler.getPlayer());
		});

		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			entregarManualSiFalta(newPlayer);
		});

		UseItemCallback.EVENT.register((player, level, hand) -> {
			ItemStack stack = player.getItemInHand(hand);
			if (!level.isClientSide() && stack.is(Items.GOAT_HORN)) {
				var box = player.getBoundingBox().inflate(256.0D);
				var guardias = level.getEntitiesOfClass(
					AldeanoGuardiaEntity.class,
					box,
					g -> g.getDueno() != null && g.getDueno().getUUID().equals(player.getUUID())
				);
				if (!guardias.isEmpty()) {
					int indice = 0;
					for (AldeanoGuardiaEntity guardia : guardias) {
						guardia.acudirALlamada(player, indice++);
					}
					player.displayClientMessage(Component.literal("¡Cuerno sonado! Llamando a tus guardias..."), true);
				}
			}
			return InteractionResult.PASS;
		});

		ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> {
			String texto = message.signedContent().toLowerCase().trim();
			if (texto.equals("manual") || texto.equals("ayuda guardia")) {
				ItemStack manual = crearManualGuardia();
				if (!sender.getInventory().add(manual)) {
					sender.drop(manual, false);
				}
				sender.displayClientMessage(Component.literal("Has recibido el Manual del Guardia"), true);
				return;
			}

			if (!esOrdenValida(texto)) {
				return;
			}

			var box = sender.getBoundingBox().inflate(128.0D);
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
