package com.yolger.guardia;

import com.yolger.guardia.entity.AldeanoGuardiaEntity;
import com.yolger.guardia.entity.CapitanOscuroEntity;
import com.yolger.guardia.entity.SoldadoOscuroEntity;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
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
import net.minecraft.world.phys.AABB;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class TemplateMod implements ModInitializer {
	public static final String MOD_ID = "guardia";

	public static final Identifier GUARDIA_ID = Identifier.fromNamespaceAndPath(MOD_ID, "aldeano_guardia");
	public static final ResourceKey<EntityType<?>> GUARDIA_KEY = ResourceKey.create(Registries.ENTITY_TYPE, GUARDIA_ID);

	public static final Identifier CAPITAN_OSCURO_ID = Identifier.fromNamespaceAndPath(MOD_ID, "capitan_oscuro");
	public static final ResourceKey<EntityType<?>> CAPITAN_OSCURO_KEY = ResourceKey.create(Registries.ENTITY_TYPE, CAPITAN_OSCURO_ID);

	public static final Identifier SOLDADO_OSCURO_ID = Identifier.fromNamespaceAndPath(MOD_ID, "soldado_oscuro");
	public static final ResourceKey<EntityType<?>> SOLDADO_OSCURO_KEY = ResourceKey.create(Registries.ENTITY_TYPE, SOLDADO_OSCURO_ID);

	public static final EntityType<AldeanoGuardiaEntity> ALDEANO_GUARDIA = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		GUARDIA_ID,
		EntityType.Builder.of(AldeanoGuardiaEntity::new, MobCategory.CREATURE)
			.sized(0.6F, 1.95F)
			.build(GUARDIA_KEY)
	);

	public static final EntityType<CapitanOscuroEntity> CAPITAN_OSCURO = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		CAPITAN_OSCURO_ID,
		EntityType.Builder.of(CapitanOscuroEntity::new, MobCategory.MONSTER)
			.sized(0.65F, 2.05F)
			.build(CAPITAN_OSCURO_KEY)
	);

	public static final EntityType<SoldadoOscuroEntity> SOLDADO_OSCURO = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		SOLDADO_OSCURO_ID,
		EntityType.Builder.of(SoldadoOscuroEntity::new, MobCategory.MONSTER)
			.sized(0.6F, 1.95F)
			.build(SOLDADO_OSCURO_KEY)
	);

	public static final Identifier HUEVO_ID = Identifier.fromNamespaceAndPath(MOD_ID, "huevo_aldeano_guardia");
	public static final ResourceKey<Item> HUEVO_KEY = ResourceKey.create(Registries.ITEM, HUEVO_ID);

	public static final Identifier HUEVO_CAPITAN_ID = Identifier.fromNamespaceAndPath(MOD_ID, "huevo_capitan_oscuro");
	public static final ResourceKey<Item> HUEVO_CAPITAN_KEY = ResourceKey.create(Registries.ITEM, HUEVO_CAPITAN_ID);

	public static final Identifier HUEVO_SOLDADO_ID = Identifier.fromNamespaceAndPath(MOD_ID, "huevo_soldado_oscuro");
	public static final ResourceKey<Item> HUEVO_SOLDADO_KEY = ResourceKey.create(Registries.ITEM, HUEVO_SOLDADO_ID);

	private static final Map<UUID, Integer> CONTADOR_GUARDIAS = new HashMap<>();

	public static final Item HUEVO_ALDEANO_GUARDIA = Registry.register(
		BuiltInRegistries.ITEM,
		HUEVO_ID,
		new SpawnEggItem(new Item.Properties().setId(HUEVO_KEY).spawnEgg(ALDEANO_GUARDIA)) {
			@Override
			public InteractionResult useOn(net.minecraft.world.item.context.UseOnContext context) {
				Level level = context.getLevel();
				if (!level.isClientSide() && context.getPlayer() != null && level instanceof ServerLevel serverLevel) {
					net.minecraft.core.BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
					AldeanoGuardiaEntity guardia = ALDEANO_GUARDIA.create(serverLevel, EntitySpawnReason.SPAWN_ITEM_USE);
					if (guardia != null) {
						guardia.setPos(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D);
						guardia.setDueno(context.getPlayer());

						UUID uuid = context.getPlayer().getUUID();
						int numeroAsignado = CONTADOR_GUARDIAS.getOrDefault(uuid, 0) + 1;
						CONTADOR_GUARDIAS.put(uuid, numeroAsignado);

						String rangoAsignado;
						if (numeroAsignado == 1) {
							rangoAsignado = "CAPITAN";
						} else if (numeroAsignado == 2) {
							rangoAsignado = "GENERAL";
						} else if (numeroAsignado == 3) {
							rangoAsignado = "SUBGENERAL";
						} else {
							rangoAsignado = "SOLDADO";
						}

						guardia.setNumeroGuardia(numeroAsignado);
						guardia.setRangoMilitar(rangoAsignado);

						if (rangoAsignado.equals("CAPITAN")) {
							guardia.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
							guardia.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
							guardia.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
							guardia.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
							guardia.equiparArmaInicial(new ItemStack(Items.IRON_SWORD));
						}

						serverLevel.addFreshEntity(guardia);
						if (!context.getPlayer().getAbilities().instabuild) {
							context.getItemInHand().shrink(1);
						}
						return InteractionResult.SUCCESS;
					}
				}
				return super.useOn(context);
			}
		}
	);

	public static final Item HUEVO_CAPITAN_OSCURO = Registry.register(
		BuiltInRegistries.ITEM,
		HUEVO_CAPITAN_ID,
		new SpawnEggItem(new Item.Properties().setId(HUEVO_CAPITAN_KEY).spawnEgg(CAPITAN_OSCURO))
	);

	public static final Item HUEVO_SOLDADO_OSCURO = Registry.register(
		BuiltInRegistries.ITEM,
		HUEVO_SOLDADO_ID,
		new SpawnEggItem(new Item.Properties().setId(HUEVO_SOLDADO_KEY).spawnEgg(SOLDADO_OSCURO))
	);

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

		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			ServerPlayer player = handler.getPlayer();
			if (!tieneManualEnInventario(player)) {
				entregarManualGuardia(player);
			}
		});

		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			if (!tieneManualEnInventario(newPlayer)) {
				entregarManualGuardia(newPlayer);
			}
		});

		ServerTickEvents.END_WORLD_TICK.register(world -> {
			if (world.dimension() == Level.END && world.getDragons().isEmpty()) {
				AABB zonaVacio = new AABB(-256.0D, -64.0D, -256.0D, 256.0D, 0.0D, 256.0D);
				List<ItemEntity> ofrendas = world.getEntitiesOfClass(ItemEntity.class, zonaVacio,
					item -> item.isAlive() && item.getItem().is(Items.DIAMOND_BLOCK));

				for (ItemEntity ofrenda : ofrendas) {
					double x = ofrenda.getX();
					double z = ofrenda.getZ();
					ofrenda.discard();

					CapitanOscuroEntity jefe = CAPITAN_OSCURO.create(world, EntitySpawnReason.EVENT);
					if (jefe != null) {
						double spawnX = Math.max(-24.0D, Math.min(24.0D, x));
						double spawnZ = Math.max(-24.0D, Math.min(24.0D, z));
						jefe.setPos(spawnX, 66.0D, spawnZ);
						world.addFreshEntity(jefe);

						world.playSound(null, spawnX, 66.0D, spawnZ, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 2.0F, 0.85F);
						for (ServerPlayer sp : world.players()) {
							sp.sendSystemMessage(Component.literal("§4§l[!] ¡El Capitán Oscuro ha emergido del vacío del End con su legión de 50 soldados!"));
						}
					}
					break;
				}
			}
		});

		UseItemCallback.EVENT.register((player, world, hand) -> {
			ItemStack stack = player.getItemInHand(hand);
			if (!world.isClientSide() && stack.is(Items.GOAT_HORN)) {
				AABB area = player.getBoundingBox().inflate(256.0D);
				List<AldeanoGuardiaEntity> guardias = world.getEntitiesOfClass(
					AldeanoGuardiaEntity.class,
					area,
					g -> g.getDueno() != null && g.getDueno().getUUID().equals(player.getUUID())
				);
				if (!guardias.isEmpty()) {
					int indice = 0;
					for (AldeanoGuardiaEntity guardia : guardias) {
						guardia.acudirALlamada(player, indice++);
					}
					player.displayClientMessage(Component.literal("§6[Cuerno] ¡Tus guardias han acudido a tu llamada!"), false);
				}
			}
			return InteractionResult.PASS;
		});

		ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> {
			String texto = message.signedContent().trim();
			String lower = texto.toLowerCase();

			if (lower.equals("manual") || lower.equals("ayuda guardia")) {
				entregarManualGuardia(sender);
				return;
			}

			if (!contieneOrdenValida(lower)) {
				return;
			}

			AABB area = sender.getBoundingBox().inflate(128.0D);
			List<AldeanoGuardiaEntity> guardias = sender.level().getEntitiesOfClass(
				AldeanoGuardiaEntity.class,
				area,
				g -> g.getDueno() != null && g.getDueno().getUUID().equals(sender.getUUID())
			);

			int indice = 0;
			for (AldeanoGuardiaEntity guardia : guardias) {
				guardia.recibirOrdenChat(texto, sender, indice++);
			}
		});
	}

	private static boolean contieneOrdenValida(String lower) {
		return lower.contains("mina ") || lower.equals("mina") || lower.contains("minar")
			|| lower.contains("tala") || lower.contains("talar")
			|| lower.contains("ataca ") || lower.contains("atacar ")
			|| lower.endsWith("para") || lower.equals("para")
			|| lower.contains("sigueme") || lower.contains("sígueme")
			|| lower.contains("dame")
			|| lower.contains("mochila")
			|| lower.contains("monta")
			|| lower.contains("baja")
			|| lower.endsWith("ven") || lower.equals("ven")
			|| lower.contains("formacion") || lower.contains("formación")
			|| lower.contains("caza") || lower.contains("cazar");
	}

	private static boolean tieneManualEnInventario(ServerPlayer player) {
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			ItemStack stack = player.getInventory().getItem(i);
			if (stack.is(Items.WRITTEN_BOOK)) {
				WrittenBookContent content = stack.get(DataComponents.WRITTEN_BOOK_CONTENT);
				if (content != null && content.title().raw().equals("Manual del Guardia")) {
					return true;
				}
			}
		}
		return false;
	}

	public static void entregarManualGuardia(ServerPlayer player) {
		ItemStack libro = new ItemStack(Items.WRITTEN_BOOK);

		List<Filterable<Component>> paginas = List.of(
			Filterable.passThrough(Component.literal(
				"§lMANUAL DEL GUARDIA§r\n\n" +
				"§81. JERARQUÍA MILITAR§r\n" +
				"- §61.º Capitán 1§r: Sale con armadura y espada de hierro.\n" +
				"- §e2.º General 2§r\n" +
				"- §a3.º Subgeneral 3§r\n" +
				"- §74.º+ Soldado 4+§r\n\n" +
				"Si cae un superior, el siguiente asciende automáticamente."
			)),
			Filterable.passThrough(Component.literal(
				"§l2. ÓRDENES POR GRUPO, NÚMERO O NOMBRE§r\n\n" +
				"Sin prefijo: obedecen todos.\n" +
				"- §21 3 4 tala 12 madera§r\n" +
				"- §24 mina 16 hierro§r\n" +
				"- §2pedro ven§r\n" +
				"- §2general formacion§r\n" +
				"- §2mina 10 diamante§r"
			)),
			Filterable.passThrough(Component.literal(
				"§l3. COMANDOS DE ESCUADRÓN§r\n\n" +
				"- §2sigueme§r / §2para§r\n" +
				"- §2ven§r (o Cuerno de Cabra)\n" +
				"- §2formacion§r: Filas y columnas firmes.\n" +
				"- §2caza§r: Caza animales.\n" +
				"- §2ataca <jugador>§r"
			)),
			Filterable.passThrough(Component.literal(
				"§l4. MINA, TALA E INVENTARIO§r\n\n" +
				"- §2mina <cant> <mineral>§r (diamante, hierro, oro, carbon, obsidiana, piedra, tierra)\n" +
				"- §2tala <cant> madera§r\n" +
				"- §2dame§r / §2mochila§r\n" +
				"- §2monta§r / §2baja§r"
			)),
			Filterable.passThrough(Component.literal(
				"§l5. NIVELES (1 AL 30)§r\n\n" +
				"- Nv.3: Velocidad I\n" +
				"- Nv.5: Regen + Res. Fuego\n" +
				"- Nv.8: Resistencia I\n" +
				"- Nv.12: Fuerza I\n" +
				"- Nv.20: Golpe Sísmico\n" +
				"- Nv.30: Espada Legendaria (Capitán) / Armadura Prot. III y Espinas III (Tropas)"
			)),
			Filterable.passThrough(Component.literal(
				"§l6. JEFE: CAPITÁN OSCURO§r\n\n" +
				"Tras matar a la Ender Dragona, lanza un §bBloque de Diamante§r al vacío del End.\n\n" +
				"Invoca al Capitán Oscuro y su legión de 50 soldados con ataques especiales cada cuarto de vida.\n\n" +
				"Escribe §2manual§r si pierdes este libro."
			))
		);

		WrittenBookContent contenido = new WrittenBookContent(
			Filterable.passThrough("Manual del Guardia"),
			"Yolger",
			0,
			paginas,
			true
		);

		libro.set(DataComponents.WRITTEN_BOOK_CONTENT, contenido);

		if (!player.getInventory().add(libro)) {
			player.drop(libro, false);
		}
		player.sendSystemMessage(Component.literal("§a[Guía] Has recibido el §lManual del Guardia§r§a."));
	}
}
