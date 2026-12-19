package com.yolger.guardia;

import com.yolger.guardia.entity.AldeanoGuardiaEntity;
import com.yolger.guardia.entity.CapitanOscuroEntity;
import com.yolger.guardia.entity.SoldadoOscuroEntity;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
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
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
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
import net.minecraft.world.phys.AABB;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public class TemplateMod implements ModInitializer {
	public static final String MOD_ID = "guardia";

	public static final ResourceKey<EntityType<?>> GUARDIA_KEY = ResourceKey.create(
		Registries.ENTITY_TYPE,
		Identifier.fromNamespaceAndPath(MOD_ID, "aldeano_guardia")
	);
	public static final ResourceKey<EntityType<?>> CAPITAN_OSCURO_KEY = ResourceKey.create(
		Registries.ENTITY_TYPE,
		Identifier.fromNamespaceAndPath(MOD_ID, "capitan_oscuro")
	);
	public static final ResourceKey<EntityType<?>> SOLDADO_OSCURO_KEY = ResourceKey.create(
		Registries.ENTITY_TYPE,
		Identifier.fromNamespaceAndPath(MOD_ID, "soldado_oscuro")
	);

	public static final EntityType<AldeanoGuardiaEntity> ALDEANO_GUARDIA = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		GUARDIA_KEY,
		EntityType.Builder.of(AldeanoGuardiaEntity::new, MobCategory.CREATURE)
			.sized(0.6F, 1.95F)
			.clientTrackingRange(10)
			.build(GUARDIA_KEY)
	);

	public static final EntityType<CapitanOscuroEntity> CAPITAN_OSCURO = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		CAPITAN_OSCURO_KEY,
		EntityType.Builder.of(CapitanOscuroEntity::new, MobCategory.MONSTER)
			.sized(0.65F, 2.0F)
			.clientTrackingRange(12)
			.build(CAPITAN_OSCURO_KEY)
	);

	public static final EntityType<SoldadoOscuroEntity> SOLDADO_OSCURO = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		SOLDADO_OSCURO_KEY,
		EntityType.Builder.of(SoldadoOscuroEntity::new, MobCategory.MONSTER)
			.sized(0.6F, 1.95F)
			.clientTrackingRange(10)
			.build(SOLDADO_OSCURO_KEY)
	);

	public static final ResourceKey<Item> HUEVO_GUARDIA_KEY = ResourceKey.create(
		Registries.ITEM,
		Identifier.fromNamespaceAndPath(MOD_ID, "aldeano_guardia_spawn_egg")
	);
	public static final ResourceKey<Item> HUEVO_CAPITAN_OSCURO_KEY = ResourceKey.create(
		Registries.ITEM,
		Identifier.fromNamespaceAndPath(MOD_ID, "capitan_oscuro_spawn_egg")
	);
	public static final ResourceKey<Item> HUEVO_SOLDADO_OSCURO_KEY = ResourceKey.create(
		Registries.ITEM,
		Identifier.fromNamespaceAndPath(MOD_ID, "soldado_oscuro_spawn_egg")
	);

	public static final Item HUEVO_GUARDIA = Registry.register(
		BuiltInRegistries.ITEM,
		HUEVO_GUARDIA_KEY,
		new SpawnEggItem(new Item.Properties().setId(HUEVO_GUARDIA_KEY).spawnEgg(ALDEANO_GUARDIA))
	);
	public static final Item HUEVO_CAPITAN_OSCURO = Registry.register(
		BuiltInRegistries.ITEM,
		HUEVO_CAPITAN_OSCURO_KEY,
		new SpawnEggItem(new Item.Properties().setId(HUEVO_CAPITAN_OSCURO_KEY).spawnEgg(CAPITAN_OSCURO))
	);
	public static final Item HUEVO_SOLDADO_OSCURO = Registry.register(
		BuiltInRegistries.ITEM,
		HUEVO_SOLDADO_OSCURO_KEY,
		new SpawnEggItem(new Item.Properties().setId(HUEVO_SOLDADO_OSCURO_KEY).spawnEgg(SOLDADO_OSCURO))
	);

	private static final String[] NOMBRES_DISPONIBLES = new String[] {
		"Mateo", "Lucas", "Diego", "Valeria", "Elena", "Carlos", "Sofia", "Gael", "Hector", "Bruno",
		"Hugo", "Alvaro", "Dante", "Leon", "Marco", "Ivan", "Sebastian", "Nicolas", "Adrian", "Gabriel",
		"Camila", "Lucia", "Martina", "Sara", "Daniel", "Alejandro", "Pablo", "Rodrigo", "Martin", "Tomas",
		"Samuel", "Benjamin", "Julian", "Emilio", "Joaquin", "Rafael", "Andres", "Fernando", "Ricardo", "Jorge",
		"Axel", "Dylan", "Leo", "Thiago", "Liam", "Noah", "Valentina", "Isabella", "Victoria", "Renata"
	};

	private static final Set<UUID> JUGADORES_CON_MANUAL = new HashSet<>();
	private static final Random RANDOM = new Random();
	private static int tickRitualEnd = 0;

	@Override
	public void onInitialize() {
		FabricDefaultAttributeRegistry.register(ALDEANO_GUARDIA, AldeanoGuardiaEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(CAPITAN_OSCURO, CapitanOscuroEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(SOLDADO_OSCURO, SoldadoOscuroEntity.createAttributes());

		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> {
			entries.accept(HUEVO_GUARDIA);
			entries.accept(HUEVO_CAPITAN_OSCURO);
			entries.accept(HUEVO_SOLDADO_OSCURO);
		});

		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if (!JUGADORES_CON_MANUAL.contains(player.getUUID())) {
					JUGADORES_CON_MANUAL.add(player.getUUID());
					if (!tieneManualEnInventario(player)) {
						player.getInventory().add(crearLibroManual());
						player.displayClientMessage(Component.literal("§6[Mod Guardia] §fHas recibido el §eManual del Guardia§f en tu inventario."), false);
					}
				}
			}

			tickRitualEnd++;
			if (tickRitualEnd >= 10) {
				tickRitualEnd = 0;
				ServerLevel endLevel = server.getLevel(Level.END);
				if (endLevel != null && endLevel.getDragons().isEmpty()) {
					procesarRitualVacioEnd(endLevel);
				}
			}
		});

		ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> {
			String raw = message.signedContent();
			if (raw == null || raw.isBlank()) return;
			String norm = normalizarTexto(raw);

			if (norm.equals("manual") || norm.equals("ayuda guardia") || norm.equals("libro guardia")) {
				sender.getServer().execute(() -> {
					sender.getInventory().add(crearLibroManual());
					sender.displayClientMessage(Component.literal("§6[Mod Guardia] §fManual del Guardia entregado."), false);
				});
				return;
			}

			sender.getServer().execute(() -> {
				List<AldeanoGuardiaEntity> misGuardias = obtenerGuardiasDeDueno(sender);
				for (AldeanoGuardiaEntity guardia : misGuardias) {
					guardia.procesarMensajeJugador(sender, raw, norm);
				}
			});
		});

		UseItemCallback.EVENT.register((player, world, hand) -> {
			ItemStack stack = player.getItemInHand(hand);
			if (!world.isClientSide() && world instanceof ServerLevel serverLevel) {
				if (stack.is(HUEVO_GUARDIA)) {
					if (player instanceof ServerPlayer sp) {
						configurarNuevoGuardia(serverLevel, sp);
					}
				} else if (stack.is(Items.GOAT_HORN)) {
					if (player instanceof ServerPlayer sp) {
						List<AldeanoGuardiaEntity> misGuardias = obtenerGuardiasDeDueno(sp);
						for (AldeanoGuardiaEntity guardia : misGuardias) {
							guardia.acudirALlamadaCuerno(player);
						}
						if (!misGuardias.isEmpty()) {
							player.displayClientMessage(Component.literal("§6[Cuerno] §f¡Tus guardias han acudido a tu llamada!"), false);
						}
					}
				}
			}
			return InteractionResult.PASS;
		});
	}

	private static void configurarNuevoGuardia(ServerLevel serverLevel, ServerPlayer dueno) {
		serverLevel.getServer().execute(() -> {
			AABB caja = dueno.getBoundingBox().inflate(8.0D);
			List<AldeanoGuardiaEntity> cercanos = serverLevel.getEntitiesOfClass(
				AldeanoGuardiaEntity.class,
				caja,
				g -> g.isAlive() && g.getDuenoUUID() == null
			);
			if (cercanos.isEmpty()) return;

			AldeanoGuardiaEntity nuevo = cercanos.get(0);
			List<AldeanoGuardiaEntity> existentes = obtenerGuardiasDeDueno(dueno);

			Set<String> nombresUsados = new HashSet<>();
			boolean hayCapitan = false;
			boolean hayGeneral = false;
			boolean haySubgeneral = false;
			int maxNum = 0;

			for (AldeanoGuardiaEntity g : existentes) {
				nombresUsados.add(normalizarTexto(g.getNombrePropio()));
				String r = g.getRangoMilitar();
				if ("CAPITAN".equals(r)) hayCapitan = true;
				else if ("GENERAL".equals(r)) hayGeneral = true;
				else if ("SUBGENERAL".equals(r)) haySubgeneral = true;
				if (g.getNumeroGuardia() > maxNum) maxNum = g.getNumeroGuardia();
			}

			String rango = "SOLDADO";
			if (!hayCapitan) rango = "CAPITAN";
			else if (!hayGeneral) rango = "GENERAL";
			else if (!haySubgeneral) rango = "SUBGENERAL";

			String nombreElegido = elegirNombreUnico(nombresUsados, maxNum + 1);
			nuevo.inicializarGuardia(dueno, rango, maxNum + 1, nombreElegido);
		});
	}

	private static String elegirNombreUnico(Set<String> usados, int numeroFallback) {
		List<String> libres = new ArrayList<>();
		for (String candidato : NOMBRES_DISPONIBLES) {
			if (!usados.contains(normalizarTexto(candidato))) {
				libres.add(candidato);
			}
		}
		if (!libres.isEmpty()) {
			return libres.get(RANDOM.nextInt(libres.size()));
		}
		String base = NOMBRES_DISPONIBLES[RANDOM.nextInt(NOMBRES_DISPONIBLES.length)];
		return base + " " + numeroFallback;
	}

	public static List<AldeanoGuardiaEntity> obtenerGuardiasDeDueno(ServerPlayer dueno) {
		List<AldeanoGuardiaEntity> resultado = new ArrayList<>();
		if (dueno == null || dueno.getServer() == null) return resultado;
		UUID ownerId = dueno.getUUID();
		for (ServerLevel nivel : dueno.getServer().getAllLevels()) {
			for (Entity entidad : nivel.getAllEntities()) {
				if (entidad instanceof AldeanoGuardiaEntity guardia && guardia.isAlive() && ownerId.equals(guardia.getDuenoUUID())) {
					resultado.add(guardia);
				}
			}
		}
		return resultado;
	}

	private static void procesarRitualVacioEnd(ServerLevel endLevel) {
		List<ItemEntity> ofrendas = new ArrayList<>();
		for (Entity entidad : endLevel.getAllEntities()) {
			if (entidad instanceof ItemEntity itemEntity && itemEntity.isAlive() && itemEntity.getY() < 0.0D) {
				if (itemEntity.getItem().is(Items.DIAMOND_BLOCK)) {
					ofrendas.add(itemEntity);
				}
			}
		}
		if (ofrendas.isEmpty()) return;

		ItemEntity ofrenda = ofrendas.get(0);
		ofrenda.discard();

		double spawnX = 0.0D;
		double spawnZ = 12.0D;
		double spawnY = 66.0D;
		for (int y = 90; y >= 45; y--) {
			if (!endLevel.getBlockState(new net.minecraft.core.BlockPos(0, y, 12)).isAir()) {
				spawnY = y + 1.0D;
				break;
			}
		}

		CapitanOscuroEntity jefe = CAPITAN_OSCURO.create(endLevel, EntitySpawnReason.EVENT);
		if (jefe != null) {
			jefe.snapTo(spawnX, spawnY, spawnZ, 180.0F, 0.0F);
			endLevel.addFreshEntity(jefe);
			endLevel.sendParticles(ParticleTypes.EXPLOSION_EMITTER, spawnX, spawnY + 1.0D, spawnZ, 3, 1.5D, 1.0D, 1.5D, 0.1D);
			endLevel.playSound(null, spawnX, spawnY, spawnZ, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 2.0F, 0.8F);

			for (ServerPlayer sp : endLevel.players()) {
				sp.displayClientMessage(Component.literal("§4§l[ALERTA] §c¡El Capitán Oscuro ha emergido del vacío del End con su legión!"), false);
			}
		}
	}

	private static boolean tieneManualEnInventario(Player player) {
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			ItemStack stack = player.getInventory().getItem(i);
			if (stack.is(Items.WRITTEN_BOOK)) {
				WrittenBookContent content = stack.get(DataComponents.WRITTEN_BOOK_CONTENT);
				if (content != null && content.title().raw().contains("Manual del Guardia")) {
					return true;
				}
			}
		}
		return false;
	}

	public static ItemStack crearLibroManual() {
		ItemStack libro = new ItemStack(Items.WRITTEN_BOOK);
		List<Filterable<Component>> paginas = List.of(
			Filterable.passThrough(Component.literal(
				"§lMANUAL DEL GUARDIA\n§r" +
				"Bienvenido, Comandante.\n\n" +
				"Al invocar guardias con su huevo, reciben un §bnombre único§r y rango:\n" +
				"1° §6Capitán§r (Full Hierro)\n" +
				"2° §eGeneral§r\n" +
				"3° §aSubgeneral§r\n" +
				"4°+ §7Soldados§r"
			)),
			Filterable.passThrough(Component.literal(
				"§lÓRDENES DE ESCUADRÓN\n§r" +
				"Escribe en el chat:\n" +
				"• §aven§r / §asigueme§r / §apara§r\n" +
				"• §aformacion§r (fila y columna firmes)\n" +
				"• §apatrulla§r (ronda circular)\n" +
				"• §aataca <jugador>§r"
			)),
			Filterable.passThrough(Component.literal(
				"§lMINERÍA Y TALA\n§r" +
				"• §bmina 10 diamante§r\n" +
				"• §btala 20 madera§r\n" +
				"• §bmateo y lucas minan 16 hierro§r\n\n" +
				"Radio de 64 bloques, exploran cuevas y desmontan sus pilares al terminar."
			)),
			Filterable.passThrough(Component.literal(
				"§lCONVERSACIÓN Y RADAR\n§r" +
				"Habla con ellos por nombre:\n" +
				"• §dmateo donde estas y que haces§r\n" +
				"• §dlucas donde queda una aldea§r\n" +
				"• §dreporte§r (estado de todos)"
			)),
			Filterable.passThrough(Component.literal(
				"§lNIVELES Y ASCENSOS\n§r" +
				"• Suben hasta §cNv. 30§r.\n" +
				"• Tropas: máx. 20 corazones.\n" +
				"• Capitán: máx. 25 corazones y §6Espada Legendaria§r al Nv. 30.\n" +
				"• Si cae un superior, otro asciende solo."
			)),
			Filterable.passThrough(Component.literal(
				"§lJEFE DEL END\n§r" +
				"Tras vencer a la Dragona, lanza un §bBloque de Diamante§r al vacío del End (Y < 0) para invocar al §4Capitán Oscuro§r y sus 50 soldados."
			))
		);

		libro.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
			Filterable.passThrough("Manual del Guardia v12"),
			"Comandante Yolger",
			0,
			paginas,
			true
		));
		return libro;
	}

	public static String normalizarTexto(String texto) {
		if (texto == null) return "";
		String sinAcentos = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
		return sinAcentos.toLowerCase(Locale.ROOT).trim();
	}
}
