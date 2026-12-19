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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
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
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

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

	public static final ResourceKey<EntityType<?>> ALDEANO_GUARDIA_KEY = ResourceKey.create(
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
		ALDEANO_GUARDIA_KEY,
		EntityType.Builder.of(AldeanoGuardiaEntity::new, MobCategory.CREATURE)
			.sized(0.6F, 1.95F)
			.build(ALDEANO_GUARDIA_KEY)
	);

	public static final EntityType<CapitanOscuroEntity> CAPITAN_OSCURO = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		CAPITAN_OSCURO_KEY,
		EntityType.Builder.of(CapitanOscuroEntity::new, MobCategory.MONSTER)
			.sized(0.6F, 1.95F)
			.build(CAPITAN_OSCURO_KEY)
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

	public static final ResourceKey<Item> HUEVO_CAPITAN_OSCURO_KEY = ResourceKey.create(
		Registries.ITEM,
		Identifier.fromNamespaceAndPath(MOD_ID, "huevo_capitan_oscuro")
	);

	public static final ResourceKey<Item> HUEVO_SOLDADO_OSCURO_KEY = ResourceKey.create(
		Registries.ITEM,
		Identifier.fromNamespaceAndPath(MOD_ID, "huevo_soldado_oscuro")
	);

	public static final Item HUEVO_ALDEANO_GUARDIA = Registry.register(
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

	private static final String[] NOMBRES_GUARDIAS = {
		"Mateo", "Lucas", "Diego", "Valeria", "Elena", "Carlos", "Sofía", "Gael", "Héctor", "Bruno",
		"Hugo", "Álvaro", "Dante", "León", "Marco", "Iván", "Sebastián", "Nicolás", "Adrián", "Gabriel",
		"Camila", "Lucía", "Martina", "Sara", "Daniel", "Alejandro", "Pablo", "Rodrigo", "Martín", "Tomás",
		"Samuel", "Benjamín", "Julián", "Emilio", "Joaquín", "Rafael", "Andrés", "Fernando", "Ricardo", "Jorge",
		"Natalia", "Paula", "Clara", "Diana", "Andrea", "Renata", "Esteban", "Matías", "Axel", "César"
	};

	private static final Random RANDOM = new Random();
	private int tickRitualEnd = 0;

	@Override
	public void onInitialize() {
		FabricDefaultAttributeRegistry.register(ALDEANO_GUARDIA, AldeanoGuardiaEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(CAPITAN_OSCURO, CapitanOscuroEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(SOLDADO_OSCURO, SoldadoOscuroEntity.createAttributes());

		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> {
			entries.accept(HUEVO_ALDEANO_GUARDIA);
			entries.accept(HUEVO_CAPITAN_OSCURO);
			entries.accept(HUEVO_SOLDADO_OSCURO);
		});

		ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> {
			String raw = message.signedContent();
			if (raw == null || raw.isBlank()) return;
			String limpio = normalizarTexto(raw);
			MinecraftServer servidor = sender.level().getServer();
			if (servidor == null) return;

			if (limpio.equals("manual") || limpio.equals("ayuda guardia") || limpio.equals("libro guardia")) {
				servidor.execute(() -> entregarManualGuardia(sender));
				return;
			}

			servidor.execute(() -> {
				List<AldeanoGuardiaEntity> todos = obtenerGuardiasDeDueno(sender);
				if (todos.isEmpty()) return;
				for (AldeanoGuardiaEntity g : todos) {
					g.procesarMensajeJugador(sender, raw, limpio);
				}
			});
		});

		UseItemCallback.EVENT.register((player, world, hand) -> {
			ItemStack stack = player.getItemInHand(hand);
			if (!world.isClientSide() && player instanceof ServerPlayer sp && stack.is(Items.GOAT_HORN)) {
				List<AldeanoGuardiaEntity> guardias = obtenerGuardiasDeDueno(sp);
				if (!guardias.isEmpty()) {
					for (AldeanoGuardiaEntity g : guardias) {
						g.acudirALlamadaCuerno(sp);
					}
					sp.displayClientMessage(Component.literal("§6[Cuerno] ¡Tus guardias han acudido a tu llamada!"), false);
				}
			}
			return InteractionResult.PASS;
		});

		ServerTickEvents.END_SERVER_TICK.register(server -> {
			this.tickRitualEnd++;
			if (this.tickRitualEnd < 10) return;
			this.tickRitualEnd = 0;

			ServerLevel endLevel = server.getLevel(Level.END);
			if (endLevel == null) return;
			if (!endLevel.getDragons().isEmpty()) return;

			for (Entity e : endLevel.getAllEntities()) {
				if (e instanceof ItemEntity itemEntity && itemEntity.isAlive() && itemEntity.getY() < 0.0D) {
					if (itemEntity.getItem().is(Items.DIAMOND_BLOCK)) {
						itemEntity.discard();
						invocarCapitanOscuroEnEnd(endLevel);
						break;
					}
				}
			}
		});
	}

	public static void configurarNuevoGuardia(AldeanoGuardiaEntity nuevo, ServerPlayer dueno) {
		List<AldeanoGuardiaEntity> existentes = obtenerGuardiasDeDueno(dueno);
		int maxNum = 0;
		boolean hayCapitan = false;
		boolean hayGeneral = false;
		boolean haySubgeneral = false;
		Set<String> nombresUsados = new HashSet<>();

		for (AldeanoGuardiaEntity g : existentes) {
			if (g == nuevo) continue;
			if (g.getNumeroGuardia() > maxNum) maxNum = g.getNumeroGuardia();
			String r = g.getRangoMilitar();
			if ("CAPITAN".equals(r)) hayCapitan = true;
			else if ("GENERAL".equals(r)) hayGeneral = true;
			else if ("SUBGENERAL".equals(r)) haySubgeneral = true;
			nombresUsados.add(normalizarTexto(g.getNombrePropio()));
		}

		String rango = !hayCapitan ? "CAPITAN" : (!hayGeneral ? "GENERAL" : (!haySubgeneral ? "SUBGENERAL" : "SOLDADO"));
		String nombreElegido = elegirNombreUnico(nombresUsados, maxNum + 1);
		nuevo.inicializarGuardia(dueno, rango, maxNum + 1, nombreElegido);
	}

	private static String elegirNombreUnico(Set<String> usados, int numeroFallback) {
		List<String> disponibles = new ArrayList<>();
		for (String n : NOMBRES_GUARDIAS) {
			if (!usados.contains(normalizarTexto(n))) {
				disponibles.add(n);
			}
		}
		if (!disponibles.isEmpty()) {
			return disponibles.get(RANDOM.nextInt(disponibles.size()));
		}
		String base = NOMBRES_GUARDIAS[RANDOM.nextInt(NOMBRES_GUARDIAS.length)];
		return base + " " + numeroFallback;
	}

	public static List<AldeanoGuardiaEntity> obtenerGuardiasDeDueno(ServerPlayer dueno) {
		List<AldeanoGuardiaEntity> resultado = new ArrayList<>();
		if (dueno == null || dueno.level().getServer() == null) return resultado;
		UUID ownerId = dueno.getUUID();
		for (ServerLevel nivel : dueno.level().getServer().getAllLevels()) {
			for (Entity entidad : nivel.getAllEntities()) {
				if (entidad instanceof AldeanoGuardiaEntity guardia && guardia.isAlive() && ownerId.equals(guardia.getDuenoUUID())) {
					resultado.add(guardia);
				}
			}
		}
		return resultado;
	}

	private void invocarCapitanOscuroEnEnd(ServerLevel endLevel) {
		int ySuperficie = endLevel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 12);
		if (ySuperficie < 50) ySuperficie = 65;

		CapitanOscuroEntity jefe = CAPITAN_OSCURO.create(endLevel, EntitySpawnReason.EVENT);
		if (jefe != null) {
			jefe.setPos(0.5D, ySuperficie + 1.0D, 12.5D);
			endLevel.addFreshEntity(jefe);
			endLevel.playSound(null, 0, ySuperficie, 12, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 2.0F, 0.8F);
			for (ServerPlayer sp : endLevel.players()) {
				sp.sendSystemMessage(Component.literal("§4§l[!] ¡El Capitán Oscuro ha emergido del vacío con su legión de 50 soldados!"));
			}
		}
	}

	public static void entregarManualGuardia(ServerPlayer player) {
		ItemStack libro = new ItemStack(Items.WRITTEN_BOOK);
		List<Filterable<Component>> paginas = List.of(
			Filterable.passThrough(Component.literal("§lMANUAL DEL GUARDIA\n\n§0Cada guardia nace con un nombre único y rango:\n- Capitán\n- General\n- Subgeneral\n- Soldado\n\nSi cae un superior, el siguiente asciende solo.")),
			Filterable.passThrough(Component.literal("§lÓRDENES POR CHAT\n\n§0Puedes hablar por nombre o a todos:\n- 'mateo ven'\n- 'lucas y diego talan 15 madera'\n- 'mina 10 diamante'\n- 'formacion' / 'patrulla'\n- 'sigueme' / 'para'")),
			Filterable.passThrough(Component.literal("§lCONVERSACIÓN\n\n§0Pregúntales en el chat:\n- 'mateo donde estas y que haces'\n- 'lucas donde queda una aldea'\n- 'reporte'\n- 'que has hecho'")),
			Filterable.passThrough(Component.literal("§lNIVELES Y EQUIPO\n\n§0Suben hasta Nivel 30.\n- Tropas: hasta 20 corazones.\n- Capitán: hasta 25 corazones + Espada Legendaria al Nv. 30.\n- Usa Cuerno de Cabra para llamarlos.")),
			Filterable.passThrough(Component.literal("§lJEFE DEL END\n\n§0Tras derrotar a la Ender Dragona, lanza un Bloque de Diamante al vacío del End (Y < 0) para invocar al Capitán Oscuro y sus 50 soldados."))
		);
		libro.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
			Filterable.passThrough("Manual del Guardia"),
			"Yolger",
			0,
			paginas,
			true
		));
		if (!player.getInventory().add(libro)) {
			player.drop(libro, false);
		}
		player.sendSystemMessage(Component.literal("§a[Guardia] Has recibido el Manual del Guardia."));
	}

	public static String normalizarTexto(String texto) {
		if (texto == null) return "";
		String sinAcentos = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
		return sinAcentos.toLowerCase(Locale.ROOT).trim();
	}
}
