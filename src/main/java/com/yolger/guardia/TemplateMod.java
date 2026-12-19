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
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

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
			.build(GUARDIA_KEY)
	);

	public static final EntityType<CapitanOscuroEntity> CAPITAN_OSCURO = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		CAPITAN_OSCURO_KEY,
		EntityType.Builder.of(CapitanOscuroEntity::new, MobCategory.MONSTER)
			.sized(0.65F, 2.05F)
			.build(CAPITAN_OSCURO_KEY)
	);

	public static final EntityType<SoldadoOscuroEntity> SOLDADO_OSCURO = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		SOLDADO_OSCURO_KEY,
		EntityType.Builder.of(SoldadoOscuroEntity::new, MobCategory.MONSTER)
			.sized(0.6F, 1.95F)
			.build(SOLDADO_OSCURO_KEY)
	);

	public static final ResourceKey<Item> GUARDIA_EGG_KEY = ResourceKey.create(
		Registries.ITEM,
		Identifier.fromNamespaceAndPath(MOD_ID, "aldeano_guardia_spawn_egg")
	);

	public static final ResourceKey<Item> CAPITAN_OSCURO_EGG_KEY = ResourceKey.create(
		Registries.ITEM,
		Identifier.fromNamespaceAndPath(MOD_ID, "capitan_oscuro_spawn_egg")
	);

	public static final ResourceKey<Item> SOLDADO_OSCURO_EGG_KEY = ResourceKey.create(
		Registries.ITEM,
		Identifier.fromNamespaceAndPath(MOD_ID, "soldado_oscuro_spawn_egg")
	);

	public static final Item ALDEANO_GUARDIA_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		GUARDIA_EGG_KEY,
		new SpawnEggItem(new Item.Properties().setId(GUARDIA_EGG_KEY).spawnEgg(ALDEANO_GUARDIA))
	);

	public static final Item CAPITAN_OSCURO_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		CAPITAN_OSCURO_EGG_KEY,
		new SpawnEggItem(new Item.Properties().setId(CAPITAN_OSCURO_EGG_KEY).spawnEgg(CAPITAN_OSCURO))
	);

	public static final Item SOLDADO_OSCURO_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		SOLDADO_OSCURO_EGG_KEY,
		new SpawnEggItem(new Item.Properties().setId(SOLDADO_OSCURO_EGG_KEY).spawnEgg(SOLDADO_OSCURO))
	);

	private static final List<String> BANCO_NOMBRES = Arrays.asList(
		"Mateo", "Lucas", "Diego", "Valeria", "Elena", "Carlos", "Sofía", "Gael", "Héctor", "Bruno",
		"Hugo", "Álvaro", "Dante", "León", "Marco", "Iván", "Sebastián", "Nicolás", "Adrián", "Gabriel",
		"Camila", "Lucía", "Martina", "Sara", "Daniel", "Alejandro", "Pablo", "Rodrigo", "Martín", "Tomás",
		"Samuel", "Benjamín", "Julián", "Emilio", "Joaquín", "Rafael", "Andrés", "Fernando", "Ricardo", "Jorge",
		"Isabella", "Victoria", "Renata", "Natalia", "Paula", "Clara", "César", "Esteban", "Fabián", "simón"
	);

	private static final List<String> APELLIDOS_EXTRA = Arrays.asList(
		"Vargas", "Reyes", "Silva", "Mendoza", "Castillo", "Morales", "Ortega", "Cruz", "Rojas", "Navarro"
	);

	private static final Random RANDOM = new Random();
	private int contadorTicksRitual = 0;

	@Override
	public void onInitialize() {
		FabricDefaultAttributeRegistry.register(ALDEANO_GUARDIA, AldeanoGuardiaEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(CAPITAN_OSCURO, CapitanOscuroEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(SOLDADO_OSCURO, SoldadoOscuroEntity.createAttributes());

		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> {
			entries.accept(ALDEANO_GUARDIA_SPAWN_EGG);
			entries.accept(CAPITAN_OSCURO_SPAWN_EGG);
			entries.accept(SOLDADO_OSCURO_SPAWN_EGG);
		});

		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if (player.level() instanceof ServerLevel serverLevel) {
					List<AldeanoGuardiaEntity> guardiasSinAsignar = serverLevel.getEntitiesOfClass(
						AldeanoGuardiaEntity.class,
						player.getBoundingBox().inflate(10.0D),
						g -> g.getOwnerUUID() == null && g.tickCount <= 10
					);

					if (!guardiasSinAsignar.isEmpty()) {
						List<AldeanoGuardiaEntity> existentes = obtenerTodosLosGuardiasDelDueno(serverLevel, player.getUUID());

						boolean tieneCapitan = false;
						boolean tieneGeneral = false;
						boolean tieneSubgeneral = false;
						Set<String> nombresUsados = new HashSet<>();

						for (AldeanoGuardiaEntity existente : existentes) {
							String r = existente.getRangoMilitar();
							if ("CAPITAN".equals(r)) tieneCapitan = true;
							else if ("GENERAL".equals(r)) tieneGeneral = true;
							else if ("SUBGENERAL".equals(r)) tieneSubgeneral = true;

							String nom = existente.getNombrePropio();
							if (nom != null && !nom.isEmpty()) {
								nombresUsados.add(normalizarTexto(nom));
							}
						}

						for (AldeanoGuardiaEntity guardia : guardiasSinAsignar) {
							guardia.setOwnerUUID(player.getUUID());
							String nombreUnico = generarNombreUnico(nombresUsados);
							guardia.setNombrePropio(nombreUnico);
							nombresUsados.add(normalizarTexto(nombreUnico));

							if (!tieneCapitan) {
								guardia.setRangoMilitar("CAPITAN");
								equiparCapitanInicial(guardia);
								tieneCapitan = true;
							} else if (!tieneGeneral) {
								guardia.setRangoMilitar("GENERAL");
								tieneGeneral = true;
							} else if (!tieneSubgeneral) {
								guardia.setRangoMilitar("SUBGENERAL");
								tieneSubgeneral = true;
							} else {
								guardia.setRangoMilitar("SOLDADO");
							}

							guardia.actualizarNombreVisual();
						}
					}
				}

				if (!player.getTags().contains("guardia_manual_entregado")) {
					entregarManualGuardia(player);
					player.addTag("guardia_manual_entregado");
				}
			}

			contadorTicksRitual++;
			if (contadorTicksRitual >= 10) {
				contadorTicksRitual = 0;
				ServerLevel endLevel = server.getLevel(Level.END);
				if (endLevel != null && !endLevel.players().isEmpty()) {
					verificarRitualVacioEnd(endLevel);
				}
			}
		});

		ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> {
			String textoOriginal = message.signedContent().trim();
			String textoNorm = normalizarTexto(textoOriginal);

			if (textoNorm.equals("manual") || textoNorm.equals("libro guardia") || textoNorm.equals("ayuda guardia")) {
				entregarManualGuardia(sender);
				return;
			}

			if (sender.level() instanceof ServerLevel serverLevel) {
				List<AldeanoGuardiaEntity> misGuardias = obtenerTodosLosGuardiasDelDueno(serverLevel, sender.getUUID());
				if (misGuardias.isEmpty()) return;

				if (esMensajeParaEscuadron(textoNorm, misGuardias)) {
					for (AldeanoGuardiaEntity guardia : misGuardias) {
						guardia.procesarMensajeJugador(sender, textoOriginal, textoNorm);
					}
				}
			}
		});

		UseItemCallback.EVENT.register((player, world, hand) -> {
			ItemStack stack = player.getItemInHand(hand);
			if (stack.is(Items.GOAT_HORN)) {
				if (!world.isClientSide() && world instanceof ServerLevel serverLevel) {
					List<AldeanoGuardiaEntity> guardias = obtenerTodosLosGuardiasDelDueno(serverLevel, player.getUUID());
					int llamados = 0;
					for (AldeanoGuardiaEntity guardia : guardias) {
						guardia.acudirALlamadaCuerno(player);
						llamados++;
					}
					if (llamados > 0) {
						player.displayClientMessage(Component.literal("§6[Cuerno] ¡" + llamados + " guardias han acudido a tu llamada!"), false);
					}
				}
				return InteractionResult.PASS;
			}
			return InteractionResult.PASS;
		});
	}

	private static String generarNombreUnico(Set<String> nombresUsados) {
		List<String> barajados = new ArrayList<>(BANCO_NOMBRES);
		Collections.shuffle(barajados, RANDOM);

		for (String candidato : barajados) {
			String limpio = candidato.substring(0, 1).toUpperCase(Locale.ROOT) + candidato.substring(1);
			if (!nombresUsados.contains(normalizarTexto(limpio))) {
				return limpio;
			}
		}

		for (String nombre : barajados) {
			for (String apellido : APELLIDOS_EXTRA) {
				String compuesto = nombre.substring(0, 1).toUpperCase(Locale.ROOT) + nombre.substring(1) + " " + apellido;
				if (!nombresUsados.contains(normalizarTexto(compuesto))) {
					return compuesto;
				}
			}
		}

		return "Guardia " + (nombresUsados.size() + 1);
	}

	public static List<AldeanoGuardiaEntity> obtenerTodosLosGuardiasDelDueno(ServerLevel level, java.util.UUID ownerId) {
		List<AldeanoGuardiaEntity> resultado = new ArrayList<>();
		if (ownerId == null) return resultado;
		for (Entity entidad : level.getAllEntities()) {
			if (entidad instanceof AldeanoGuardiaEntity guardia && guardia.isAlive() && ownerId.equals(guardia.getOwnerUUID())) {
				resultado.add(guardia);
			}
		}
		return resultado;
	}

	private void verificarRitualVacioEnd(ServerLevel endLevel) {
		List<? extends EnderDragon> dragonesVivos = endLevel.getDragons();
		if (!dragonesVivos.isEmpty()) {
			return;
		}

		List<ItemEntity> bloquesEnVacio = new ArrayList<>();
		for (Entity entidad : endLevel.getAllEntities()) {
			if (entidad instanceof ItemEntity itemEntity && itemEntity.isAlive()) {
				if (itemEntity.getY() < 0.0D && itemEntity.getItem().is(Items.DIAMOND_BLOCK)) {
					bloquesEnVacio.add(itemEntity);
				}
			}
		}

		if (bloquesEnVacio.isEmpty()) return;

		ItemEntity ofrenda = bloquesEnVacio.get(0);
		ofrenda.discard();

		int spawnY = endLevel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 8);
		if (spawnY < 50) spawnY = 65;
		BlockPos posJefe = new BlockPos(0, spawnY, 8);

		CapitanOscuroEntity jefe = CAPITAN_OSCURO.create(endLevel, EntitySpawnReason.EVENT);
		if (jefe != null) {
			jefe.snapTo(posJefe.getX() + 0.5D, posJefe.getY(), posJefe.getZ() + 0.5D, 180.0F, 0.0F);
			endLevel.addFreshEntity(jefe);

			endLevel.playSound(null, posJefe, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 2.0F, 0.85F);
			for (ServerPlayer sp : endLevel.players()) {
				sp.sendSystemMessage(Component.literal("§4§l[RITUAL DEL VACÍO] §c¡El Capitán Oscuro ha emergido con su legión de 50 soldados en el centro del End!"));
			}
		}
	}

	private static void equiparCapitanInicial(AldeanoGuardiaEntity capitan) {
		capitan.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
		capitan.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
		capitan.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
		capitan.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
		capitan.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
	}

	private static boolean esMensajeParaEscuadron(String textoNorm, List<AldeanoGuardiaEntity> misGuardias) {
		if (textoNorm.endsWith("?")) return true;

		String[] palabrasClave = {
			"mina", "minar", "pica", "picar", "tala", "talar", "corta", "cortar",
			"ven", "aqui", "para", "quieto", "detente", "formacion", "formense", "patrulla", "ronda",
			"sigueme", "siganme", "ataca", "ataquen", "mata", "maten",
			"capitan", "general", "subgeneral", "soldado", "guardia", "guardias", "escuadron", "todos",
			"hola", "buenos", "buenas", "como estas", "como estan", "reporte", "estado", "vida", "salud",
			"donde", "ubicacion", "coordenadas", "que haces", "que hacen", "que tienes", "inventario", "mochila",
			"pan", "comida", "flechas", "arma", "armadura", "nivel", "experiencia", "historia", "hazanas",
			"aldea", "fortaleza", "portal", "mansion", "templo", "bastion", "ciudad", "estructura", "monumento",
			"gracias", "buen trabajo", "peligro", "enemigos", "monstruos", "quien eres", "quienes son"
		};

		for (String clave : palabrasClave) {
			if (textoNorm.contains(clave)) return true;
		}

		for (AldeanoGuardiaEntity guardia : misGuardias) {
			String nom = normalizarTexto(guardia.getNombrePropio());
			if (!nom.isEmpty() && textoNorm.contains(nom)) {
				return true;
			}
			if (guardia.hasCustomName() && guardia.getCustomName() != null) {
				String custom = normalizarTexto(guardia.getCustomName().getString());
				if (!custom.isEmpty() && textoNorm.contains(custom)) {
					return true;
				}
			}
		}

		return false;
	}

	public static String normalizarTexto(String texto) {
		if (texto == null) return "";
		String sinAcentos = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
		return sinAcentos.toLowerCase(Locale.ROOT).trim();
	}

	public static void entregarManualGuardia(ServerPlayer player) {
		ItemStack libro = new ItemStack(Items.WRITTEN_BOOK);
		List<Filterable<Component>> paginas = new ArrayList<>();

		paginas.add(Filterable.passThrough(Component.literal(
			"§lMANUAL DEL GUARDIA\n" +
			"§r--------------------\n\n" +
			"Cada guardia nace con un §lnombre único§r y rango:\n" +
			"§61. Capitán§r (Full Hierro)\n" +
			"§e2. General\n" +
			"§a3. Subgeneral\n" +
			"§74+. Soldados\n\n" +
			"Si cae un superior, el siguiente asciende solo."
		)));

		paginas.add(Filterable.passThrough(Component.literal(
			"§lÓRDENES POR NOMBRE\n" +
			"§r--------------------\n" +
			"Habla a uno, a varios o a todos en el chat:\n\n" +
			"- §9mateo mina 10 diamante\n" +
			"- §9lucas y diego talan 15 madera\n" +
			"- §9general ven\n" +
			"- §9formacion§r (filas firmes)\n" +
			"- §9patrulla§r (ronda vigilante)"
		)));

		paginas.add(Filterable.passThrough(Component.literal(
			"§lCONVERSACIÓN Y MAPA\n" +
			"§r--------------------\n" +
			"Puedes charlar y preguntar usando conectores ('y'):\n\n" +
			"- §9mateo donde estas y que haces\n" +
			"- §9valeria donde queda una aldea\n" +
			"- §9reporte§r / §9que tienes\n" +
			"- §9cuentame tu historia"
		)));

		paginas.add(Filterable.passThrough(Component.literal(
			"§lMINERÍA Y COMBATE\n" +
			"§r--------------------\n" +
			"- Radio de 64 bloques, antorchas automáticas y pilares desmontables.\n" +
			"- Agáchate + Clic Der. para abrir su mochila.\n" +
			"- §6Cuerno de Cabra§r: llama a todos a cualquier distancia."
		)));

		paginas.add(Filterable.passThrough(Component.literal(
			"§lJEFE DEL END\n" +
			"§r--------------------\n" +
			"Tras vencer a la Ender Dragona, lanza un §bBloque de Diamante§r al vacío del End.\n\n" +
			"Invocarás al §4Capitán Oscuro§r montado en su corcel negro con su legión de 50 soldados."
		)));

		WrittenBookContent contenido = new WrittenBookContent(
			Filterable.passThrough("Manual del Guardia v12"),
			"Comandante Yolger",
			0,
			paginas,
			true
		);

		libro.set(DataComponents.WRITTEN_BOOK_CONTENT, contenido);

		if (!player.getInventory().add(libro)) {
			player.drop(libro, false);
		}
		player.sendSystemMessage(Component.literal("§a[Guardia] Has recibido el §lManual del Guardia v12§r§a."));
	}
}
