package com.yolger.guardia;

import com.yolger.guardia.entity.AldeanoGuardiaEntity;
import com.yolger.guardia.entity.CapitanOscuroEntity;
import com.yolger.guardia.entity.SoldadoOscuroEntity;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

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

	public static final ResourceKey<EntityType<?>> CAPITAN_OSCURO_KEY = ResourceKey.create(
		Registries.ENTITY_TYPE,
		Identifier.fromNamespaceAndPath(MOD_ID, "capitan_oscuro")
	);

	public static final EntityType<CapitanOscuroEntity> CAPITAN_OSCURO = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		CAPITAN_OSCURO_KEY,
		EntityType.Builder.of(CapitanOscuroEntity::new, MobCategory.MONSTER)
			.sized(0.65F, 2.05F)
			.build(CAPITAN_OSCURO_KEY)
	);

	public static final ResourceKey<EntityType<?>> SOLDADO_OSCURO_KEY = ResourceKey.create(
		Registries.ENTITY_TYPE,
		Identifier.fromNamespaceAndPath(MOD_ID, "soldado_oscuro")
	);

	public static final EntityType<SoldadoOscuroEntity> SOLDADO_OSCURO = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		SOLDADO_OSCURO_KEY,
		EntityType.Builder.of(SoldadoOscuroEntity::new, MobCategory.MONSTER)
			.sized(0.6F, 1.95F)
			.build(SOLDADO_OSCURO_KEY)
	);

	public static final ResourceKey<Item> HUEVO_GUARDIA_KEY = ResourceKey.create(
		Registries.ITEM,
		Identifier.fromNamespaceAndPath(MOD_ID, "huevo_aldeano_guardia")
	);

	public static final Item HUEVO_ALDEANO_GUARDIA = Registry.register(
		BuiltInRegistries.ITEM,
		HUEVO_GUARDIA_KEY,
		new SpawnEggItem(new Item.Properties().setId(HUEVO_GUARDIA_KEY).spawnEgg(ALDEANO_GUARDIA))
	);

	public static final ResourceKey<Item> HUEVO_CAPITAN_OSCURO_KEY = ResourceKey.create(
		Registries.ITEM,
		Identifier.fromNamespaceAndPath(MOD_ID, "huevo_capitan_oscuro")
	);

	public static final Item HUEVO_CAPITAN_OSCURO = Registry.register(
		BuiltInRegistries.ITEM,
		HUEVO_CAPITAN_OSCURO_KEY,
		new SpawnEggItem(new Item.Properties().setId(HUEVO_CAPITAN_OSCURO_KEY).spawnEgg(CAPITAN_OSCURO))
	);

	public static final ResourceKey<Item> HUEVO_SOLDADO_OSCURO_KEY = ResourceKey.create(
		Registries.ITEM,
		Identifier.fromNamespaceAndPath(MOD_ID, "huevo_soldado_oscuro")
	);

	public static final Item HUEVO_SOLDADO_OSCURO = Registry.register(
		BuiltInRegistries.ITEM,
		HUEVO_SOLDADO_OSCURO_KEY,
		new SpawnEggItem(new Item.Properties().setId(HUEVO_SOLDADO_OSCURO_KEY).spawnEgg(SOLDADO_OSCURO))
	);

	private static final Set<UUID> JUGADORES_CON_MANUAL = new HashSet<>();
	private static final Map<UUID, Integer> CONTADOR_GUARDIAS = new HashMap<>();

	@Override
	public void onInitialize() {
		FabricDefaultAttributeRegistry.register(ALDEANO_GUARDIA, AldeanoGuardiaEntity.crearAtributos());
		FabricDefaultAttributeRegistry.register(CAPITAN_OSCURO, CapitanOscuroEntity.crearAtributos());
		FabricDefaultAttributeRegistry.register(SOLDADO_OSCURO, SoldadoOscuroEntity.crearAtributos());

		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> {
			entries.accept(HUEVO_ALDEANO_GUARDIA);
			entries.accept(HUEVO_CAPITAN_OSCURO);
			entries.accept(HUEVO_SOLDADO_OSCURO);
		});

		ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
			if (entity instanceof ServerPlayer player) {
				if (!JUGADORES_CON_MANUAL.contains(player.getUUID()) && !tieneManualEnInventario(player)) {
					entregarManualGuardia(player);
					JUGADORES_CON_MANUAL.add(player.getUUID());
				}
			}
		});

		UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
			if (!world.isClientSide() && hand == InteractionHand.MAIN_HAND) {
				ItemStack stack = player.getItemInHand(hand);
				if (stack.is(HUEVO_ALDEANO_GUARDIA) && world instanceof ServerLevel serverLevel) {
					BlockPos pos = hitResult.getBlockPos().relative(hitResult.getDirection());
					AldeanoGuardiaEntity guardia = ALDEANO_GUARDIA.create(serverLevel, EntitySpawnReason.SPAWN_ITEM_USE);
					if (guardia != null) {
						guardia.snapTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, player.getYRot(), 0.0F);
						guardia.setDueno(player);

						int numeroAsignado = obtenerSiguienteNumeroGuardia(serverLevel, player);
						String rangoAsignado = determinarRangoPorCantidad(serverLevel, player);
						guardia.setNumeroGuardia(numeroAsignado);
						guardia.setRangoMilitar(rangoAsignado);

						if ("CAPITAN".equals(rangoAsignado)) {
							guardia.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
							guardia.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
							guardia.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
							guardia.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
							guardia.equiparArmaInicial(new ItemStack(Items.IRON_SWORD));
						}

						serverLevel.addFreshEntity(guardia);
						if (!player.getAbilities().instabuild) {
							stack.shrink(1);
						}
						return InteractionResult.SUCCESS;
					}
				}
			}
			return InteractionResult.PASS;
		});

		UseItemCallback.EVENT.register((player, world, hand) -> {
			ItemStack stack = player.getItemInHand(hand);
			if (!world.isClientSide() && stack.is(Items.GOAT_HORN) && world instanceof ServerLevel serverLevel) {
				AABB area = player.getBoundingBox().inflate(256.0D);
				List<AldeanoGuardiaEntity> guardias = serverLevel.getEntitiesOfClass(
					AldeanoGuardiaEntity.class,
					area,
					g -> g.isAlive() && g.getDueno() != null && g.getDueno().getUUID().equals(player.getUUID())
				);
				if (!guardias.isEmpty()) {
					int indice = 0;
					for (AldeanoGuardiaEntity guardia : guardias) {
						guardia.acudirALlamada(player, indice++);
					}
					player.displayClientMessage(Component.literal("§6[Escuadrón] §f¡Tus " + guardias.size() + " guardias acudieron al llamado del cuerno!"), true);
				}
			}
			return InteractionResult.PASS;
		});

		ServerTickEvents.END_WORLD_TICK.register(world -> {
			if (world.dimension() == Level.END && world.getGameTime() % 10L == 0L) {
				verificarRitualVacioEnd(world);
			}
		});

		ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> {
			String texto = message.signedContent().trim();
			String lower = texto.toLowerCase();

			if (lower.equals("manual") || lower.equals("ayuda guardia")) {
				entregarManualGuardia(sender);
				return;
			}

			if (esOrdenValidaDeGuardia(lower)) {
				ServerLevel level = (ServerLevel) sender.level();
				AABB area = sender.getBoundingBox().inflate(256.0D);
				List<AldeanoGuardiaEntity> guardias = level.getEntitiesOfClass(
					AldeanoGuardiaEntity.class,
					area,
					g -> g.isAlive() && g.getDueno() != null && g.getDueno().getUUID().equals(sender.getUUID())
				);
				int indice = 0;
				for (AldeanoGuardiaEntity guardia : guardias) {
					guardia.recibirOrdenChat(texto, sender, indice++);
				}
			}
		});
	}

	private static void verificarRitualVacioEnd(ServerLevel endLevel) {
		if (!endLevel.getDragons().isEmpty()) {
			return;
		}
		List<ItemEntity> ofrendas = endLevel.getEntitiesOfClass(
			ItemEntity.class,
			new AABB(-256.0D, -64.0D, -256.0D, 256.0D, 0.0D, 256.0D),
			item -> item.isAlive() && item.getY() < 0.0D && item.getItem().is(Items.DIAMOND_BLOCK)
		);
		if (ofrendas.isEmpty()) {
			return;
		}
		List<CapitanOscuroEntity> jefesActivos = endLevel.getEntitiesOfClass(
			CapitanOscuroEntity.class,
			new AABB(-512.0D, -64.0D, -512.0D, 512.0D, 320.0D, 512.0D),
			CapitanOscuroEntity::isAlive
		);
		if (!jefesActivos.isEmpty()) {
			return;
		}

		ItemEntity ofrenda = ofrendas.get(0);
		ofrenda.discard();

		int spawnX = 0;
		int spawnZ = 16;
		int spawnY = endLevel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawnX, spawnZ);
		if (spawnY < 50) {
			spawnY = 65;
		}

		CapitanOscuroEntity jefe = CAPITAN_OSCURO.create(endLevel, EntitySpawnReason.EVENT);
		if (jefe != null) {
			jefe.snapTo(spawnX + 0.5D, spawnY, spawnZ + 0.5D, 180.0F, 0.0F);
			endLevel.addFreshEntity(jefe);
			endLevel.playSound(null, spawnX, spawnY, spawnZ, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 2.0F, 0.8F);
			for (ServerPlayer player : endLevel.players()) {
				player.displayClientMessage(
					Component.literal("§4§l[RITUAL DEL VACÍO] §c¡El Capitán Oscuro ha emergido en el End con su legión de 50 soldados!"),
					false
				);
			}
		}
	}

	private static boolean esOrdenValidaDeGuardia(String lower) {
		String[] palabrasClave = {
			"mina ", "tala", "ataca ", "para", "sigueme", "sígueme",
			"dame", "mochila", "monta", "baja", "ven", "formacion", "formación", "caza"
		};
		for (String clave : palabrasClave) {
			if (lower.startsWith(clave.trim()) || lower.contains(" " + clave.trim())) {
				return true;
			}
		}
		return false;
	}

	private static int obtenerSiguienteNumeroGuardia(ServerLevel level, Player owner) {
		int actual = CONTADOR_GUARDIAS.getOrDefault(owner.getUUID(), 0);
		AABB area = owner.getBoundingBox().inflate(512.0D);
		List<AldeanoGuardiaEntity> existentes = level.getEntitiesOfClass(
			AldeanoGuardiaEntity.class,
			area,
			g -> g.isAlive() && g.getDueno() != null && g.getDueno().getUUID().equals(owner.getUUID())
		);
		for (AldeanoGuardiaEntity g : existentes) {
			if (g.getNumeroGuardia() > actual) {
				actual = g.getNumeroGuardia();
			}
		}
		int siguiente = actual + 1;
		CONTADOR_GUARDIAS.put(owner.getUUID(), siguiente);
		return siguiente;
	}

	private static String determinarRangoPorCantidad(ServerLevel level, Player owner) {
		AABB area = owner.getBoundingBox().inflate(512.0D);
		List<AldeanoGuardiaEntity> existentes = level.getEntitiesOfClass(
			AldeanoGuardiaEntity.class,
			area,
			g -> g.isAlive() && g.getDueno() != null && g.getDueno().getUUID().equals(owner.getUUID())
		);
		boolean hayCapitan = false;
		boolean hayGeneral = false;
		boolean haySubgeneral = false;
		for (AldeanoGuardiaEntity g : existentes) {
			String r = g.getRangoMilitar();
			if ("CAPITAN".equals(r)) hayCapitan = true;
			else if ("GENERAL".equals(r)) hayGeneral = true;
			else if ("SUBGENERAL".equals(r)) haySubgeneral = true;
		}
		if (!hayCapitan) return "CAPITAN";
		if (!hayGeneral) return "GENERAL";
		if (!haySubgeneral) return "SUBGENERAL";
		return "SOLDADO";
	}

	private static boolean tieneManualEnInventario(ServerPlayer player) {
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			ItemStack st = player.getInventory().getItem(i);
			if (st.is(Items.WRITTEN_BOOK)) {
				WrittenBookContent content = st.get(DataComponents.WRITTEN_BOOK_CONTENT);
				if (content != null && "Manual del Guardia".equals(content.title().raw())) {
					return true;
				}
			}
		}
		return false;
	}

	public static void entregarManualGuardia(ServerPlayer player) {
		ItemStack libro = new ItemStack(Items.WRITTEN_BOOK);
		List<Filterable<Component>> paginas = new ArrayList<>();

		paginas.add(Filterable.passThrough(Component.literal(
			"§lMANUAL DEL GUARDIA\n\n" +
			"§0¡Bienvenido, Comandante!\n" +
			"Usa el Huevo de Guardia para reclutar tu ejército:\n" +
			"- 1ro: Capitán (Full Hierro)\n" +
			"- 2do: General\n" +
			"- 3ro: Subgeneral\n" +
			"- 4to+: Soldados\n\n" +
			"Escribe 'manual' en el chat si pierdes este libro."
		)));

		paginas.add(Filterable.passThrough(Component.literal(
			"§lÓRDENES DE COMBATE\n\n" +
			"§0- sigueme: Te escoltan\n" +
			"- para: Se quedan quietos\n" +
			"- formacion: Filas y columnas firmes\n" +
			"- ven (o Cuerno de Cabra): Vienen al instante\n" +
			"- ataca <jugador>: Atacan al jugador indicado\n" +
			"- caza: Cazan animales"
		)));

		paginas.add(Filterable.passThrough(Component.literal(
			"§lMINERÍA Y TALA\n\n" +
			"§0- mina diamante / hierro / oro / carbon / obsidiana / piedra\n" +
			"- tala madera\n\n" +
			"Cantidades exactas:\n" +
			"- mina 10 diamante\n" +
			"- tala 20 madera\n\n" +
			"Buscan hasta 64 bloques y quitan sus pilares."
		)));

		paginas.add(Filterable.passThrough(Component.literal(
			"§lÓRDENES POR NÚMERO O NOMBRE\n\n" +
			"§0Manda a uno o varios guardias a la vez:\n" +
			"- 1 3 4 tala 12 madera\n" +
			"- 2 mina 16 hierro\n" +
			"- pedro ven\n" +
			"- general formacion"
		)));

		paginas.add(Filterable.passThrough(Component.literal(
			"§lMOCHILA Y MONTURAS\n\n" +
			"§0- mochila: Abre su inventario de 27 espacios\n" +
			"- dame: Suelta lo que recogió\n" +
			"- monta / baja: Montan caballos cercanos\n\n" +
			"Dales pan, armas, escudos, ballestas o armadura con clic derecho."
		)));

		paginas.add(Filterable.passThrough(Component.literal(
			"§lNIVELES (1 AL 30)\n\n" +
			"§0Suben XP peleando y picando minerales.\n" +
			"- Nv. 3: Velocidad I\n" +
			"- Nv. 5: Regen + Ignífugo\n" +
			"- Nv. 8: Resistencia I\n" +
			"- Nv. 12: Fuerza I\n" +
			"- Nv. 20: Golpe Sísmico\n" +
			"- Nv. 30: Espada Legendaria (Capitán) o Armadura Encantada (Tropas)"
		)));

		paginas.add(Filterable.passThrough(Component.literal(
			"§lJEFE DEL END\n\n" +
			"§0Tras derrotar a la Ender Dragona, lanza un Bloque de Diamante al vacío del End (Y < 0) para invocar al Capitán Oscuro y su legión de 50 soldados."
		)));

		WrittenBookContent contenido = new WrittenBookContent(
			Filterable.passThrough("Manual del Guardia"),
			"Comandante Yolger",
			0,
			paginas,
			true
		);

		libro.set(DataComponents.WRITTEN_BOOK_CONTENT, contenido);
		if (!player.getInventory().add(libro)) {
			player.drop(libro, false);
		}
	}
}
