package com.yolger.guardia.entity;

import java.text.Normalizer;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class AldeanoGuardiaEntity extends PathfinderMob implements RangedAttackMob {
	private RangedAttackGoal metaArco;
	private MeleeAttackGoal metaCuerpoACuerpo;
	private UUID duenoUuid;
	private String nombreDueno = "";
	private boolean quieto = false;
	private boolean montandoCaballo = false;

	private ItemStack armaGuardada = ItemStack.EMPTY;
	private ItemStack picoGuardado = ItemStack.EMPTY;
	private ItemStack hachaGuardada = ItemStack.EMPTY;
	private ItemStack palaGuardada = ItemStack.EMPTY;
	private int panesGuardados = 0;

	private final SimpleContainer mochila = new SimpleContainer(27);

	private String tipoTrabajo = "NINGUNA";
	private final Set<Block> bloquesObjetivoDinamicos = new HashSet<>();
	private String nombreBloqueObjetivo = "";
	private String nombreEntidadObjetivo = "";
	private final Set<EntityType<?>> entidadesObjetivoDinamicas = new HashSet<>();
	private int cooldownComida = 0;
	private int cooldownRecoger = 0;
	private int cooldownTeletransporte = 0;
	private boolean avisoMochilaLlena = false;

	public AldeanoGuardiaEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
		super(entityType, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
			.add(Attributes.MAX_HEALTH, 30.0D)
			.add(Attributes.MOVEMENT_SPEED, 0.32D)
			.add(Attributes.ATTACK_DAMAGE, 4.0D)
			.add(Attributes.FOLLOW_RANGE, 32.0D);
	}

	public void setDueno(Player player) {
		this.duenoUuid = player.getUUID();
		this.nombreDueno = player.getName().getString();
		this.actualizarNickDueno();
	}

	public UUID getDuenoUuid() {
		return this.duenoUuid;
	}

	private void actualizarNickDueno() {
		if (this.nombreDueno != null && !this.nombreDueno.isEmpty()) {
			this.setCustomName(Component.literal("Guardia de " + this.nombreDueno));
			this.setCustomNameVisible(true);
		}
	}

	public Player getDueno() {
		if (this.duenoUuid == null || this.level() == null) {
			return null;
		}
		Player p = this.level().getPlayerByUUID(this.duenoUuid);
		if (p != null && (this.nombreDueno == null || this.nombreDueno.isEmpty())) {
			this.nombreDueno = p.getName().getString();
			this.actualizarNickDueno();
		}
		return p;
	}

	public boolean esAmigoOPropiaFamilia(@Nullable LivingEntity entidad) {
		if (entidad == null || entidad == this) {
			return true;
		}
		if (this.duenoUuid != null && entidad.getUUID().equals(this.duenoUuid)) {
			return true;
		}
		if (entidad instanceof AldeanoGuardiaEntity otroGuardia) {
			if (this.duenoUuid != null && this.duenoUuid.equals(otroGuardia.duenoUuid)) {
				return true;
			}
			if (this.duenoUuid == null && otroGuardia.duenoUuid == null) {
				return true;
			}
		}
		return false;
	}

	@Override
	public void setTarget(@Nullable LivingEntity target) {
		if (target != null && this.esAmigoOPropiaFamilia(target)) {
			super.setTarget(null);
			return;
		}
		super.setTarget(target);
	}

	public boolean estaQuieto() {
		return this.quieto;
	}

	public boolean estaMontandoCaballo() {
		return this.montandoCaballo || this.isPassenger();
	}

	public String getTipoTrabajo() {
		return this.tipoTrabajo;
	}

	public void abrirMochila(Player player) {
		if (this.level().isClientSide()) {
			return;
		}
		Component titulo = Component.literal(
			this.nombreDueno != null && !this.nombreDueno.isEmpty()
				? "Mochila de Guardia de " + this.nombreDueno
				: "Mochila del Guardia"
		);
		player.openMenu(new SimpleMenuProvider(
			(containerId, playerInventory, p) -> ChestMenu.threeRows(containerId, playerInventory, this.mochila),
			titulo
		));
		this.playSound(SoundEvents.CHEST_OPEN, 0.8F, 1.0F);
	}

	public void soltarMochilaA(Player player) {
		if (!(this.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		boolean entregoAlgo = false;
		for (int i = 0; i < this.mochila.getContainerSize(); i++) {
			ItemStack stack = this.mochila.getItem(i);
			if (!stack.isEmpty()) {
				this.mochila.setItem(i, ItemStack.EMPTY);
				ItemEntity drop = new ItemEntity(serverLevel, this.getX(), this.getEyeY() - 0.2D, this.getZ(), stack);
				double dx = player.getX() - this.getX();
				double dy = player.getY() - this.getY();
				double dz = player.getZ() - this.getZ();
				drop.setDeltaMovement(dx * 0.15D, Math.max(0.2D, dy * 0.15D + 0.2D), dz * 0.15D);
				serverLevel.addFreshEntity(drop);
				entregoAlgo = true;
			}
		}
		this.avisoMochilaLlena = false;
		if (entregoAlgo) {
			this.playSound(SoundEvents.ITEM_PICKUP, 1.0F, 0.8F);
			player.displayClientMessage(Component.literal("Guardia: Aquí tienes todo lo recolectado"), true);
		} else {
			player.displayClientMessage(Component.literal("Guardia: Mi mochila está vacía"), true);
		}
	}

	public void montarCaballoCercano(Player sender) {
		if (this.level().isClientSide()) {
			return;
		}
		List<AbstractHorse> caballos = this.level().getEntitiesOfClass(
			AbstractHorse.class,
			this.getBoundingBox().inflate(14.0D),
			h -> h.isAlive() && !h.isVehicle()
		);
		AbstractHorse masCercano = null;
		double mejorDist = Double.MAX_VALUE;
		for (AbstractHorse caballo : caballos) {
			double d = this.distanceToSqr(caballo);
			if (d < mejorDist) {
				mejorDist = d;
				masCercano = caballo;
			}
		}
		if (masCercano == null) {
			sender.displayClientMessage(Component.literal("Guardia: No veo ningún caballo libre cerca"), true);
			return;
		}
		this.montandoCaballo = true;
		this.quieto = false;
		this.tipoTrabajo = "NINGUNA";
		boolean subio = this.startRiding(masCercano, true);
		if (subio) {
			this.playSound(SoundEvents.HORSE_SADDLE, 1.0F, 1.0F);
			sender.displayClientMessage(Component.literal("Guardia: ¡Montado en el caballo!"), true);
		} else {
			this.getNavigation().moveTo(masCercano, 1.2D);
			sender.displayClientMessage(Component.literal("Guardia: Yendo a montar el caballo"), true);
		}
	}

	public void bajarCaballo(Player sender) {
		if (this.level().isClientSide()) {
			return;
		}
		this.montandoCaballo = false;
		if (this.isPassenger()) {
			this.stopRiding();
			sender.displayClientMessage(Component.literal("Guardia: Bajando del caballo"), true);
		} else {
			sender.displayClientMessage(Component.literal("Guardia: No estoy montado en ningún caballo"), true);
		}
	}


	private static String normalizarTexto(String s) {
		if (s == null) {
			return "";
		}
		String sinAcentos = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
		return sinAcentos.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
	}

	private void limpiarTrabajoDinamico() {
		this.bloquesObjetivoDinamicos.clear();
		this.nombreBloqueObjetivo = "";
	}

	private boolean configurarBloquesDesdeOrden(String consultaRaw) {
		String consulta = normalizarTexto(consultaRaw);
		consulta = consulta.replaceFirst("^(de |el |la |los |las |un |una |bloque de |bloques de |mineral de |minerales de |mena de |menas de )+", "").trim();
		if (consulta.isEmpty()) {
			return false;
		}

		this.bloquesObjetivoDinamicos.clear();
		this.nombreBloqueObjetivo = consulta;

		// 1. Alias frecuentes en espanol -> IDs o palabras clave en ingles de Minecraft
		String aliasEn = switch (consulta) {
			case "diamante", "diamantes" -> "diamond_ore";
			case "hierro", "ierro" -> "iron_ore";
			case "carbon" -> "coal_ore";
			case "oro" -> "gold_ore";
			case "esmeralda", "esmeraldas" -> "emerald_ore";
			case "lapislazuli", "lapis" -> "lapis_ore";
			case "redstone", "piedra rojiza" -> "redstone_ore";
			case "cobre" -> "copper_ore";
			case "cuarzo" -> "nether_quartz_ore";
			case "escombros ancestrales", "netherita", "netherite", "ancient debris" -> "ancient_debris";
			case "obsidiana", "odsidiana" -> "obsidian";
			case "piedra" -> "stone";
			case "adoquin", "piedra labrada", "cobblestone" -> "cobblestone";
			case "pizarra profunda", "deepslate" -> "deepslate";
			case "tierra" -> "dirt";
			case "cesped", "pasto" -> "grass_block";
			case "arena" -> "sand";
			case "arena roja" -> "red_sand";
			case "grava" -> "gravel";
			case "arcilla" -> "clay";
			case "arenisca" -> "sandstone";
			case "granito" -> "granite";
			case "diorita" -> "diorite";
			case "andesita" -> "andesite";
			case "toba", "tuff" -> "tuff";
			case "calcita" -> "calcite";
			case "amatista" -> "amethyst";
			case "netherrack", "infiedra" -> "netherrack";
			case "arena de almas" -> "soul_sand";
			case "tierra de almas" -> "soul_soil";
			case "basalto" -> "basalt";
			case "piedra negra", "blackstone" -> "blackstone";
			case "piedra luminosa", "glowstone" -> "glowstone";
			case "piedra del end", "end stone" -> "end_stone";
			case "hielo" -> "ice";
			case "hielo compacto" -> "packed_ice";
			case "hielo azul" -> "blue_ice";
			case "nieve" -> "snow";
			case "tronco", "troncos", "madera" -> "_log";
			case "tablones" -> "_planks";
			case "hojas" -> "_leaves";
			case "ladrillos" -> "bricks";
			case "ladrillos de piedra" -> "stone_bricks";
			case "cristal", "vidrio" -> "glass";
			case "lana" -> "_wool";
			case "terracota" -> "terracotta";
			case "hormigon", "concreto" -> "_concrete";
			case "calabaza" -> "pumpkin";
			case "sandia", "melon" -> "melon";
			case "cana de azucar" -> "sugar_cane";
			case "cactus" -> "cactus";
			case "bambu" -> "bamboo";
			case "esponja" -> "sponge";
			case "prismarina" -> "prismarine";
			case "magma", "bloque de magma" -> "magma_block";
			case "musgo" -> "moss_block";
			case "sculk" -> "sculk";
			default -> null;
		};

		// Si la consulta no coincide y termina en 's' (ej. "esmeraldas", "ladrillos", "tablones"), probar singular
		String consultaSingular = consulta;
		if (consulta.endsWith("es") && consulta.length() > 3) {
			consultaSingular = consulta.substring(0, consulta.length() - 2);
		} else if (consulta.endsWith("s") && consulta.length() > 2) {
			consultaSingular = consulta.substring(0, consulta.length() - 1);
		}

		String idConGuion = consulta.replace(' ', '_');
		String idSingularGuion = consultaSingular.replace(' ', '_');
		Identifier idDirecto = Identifier.tryParse(idConGuion.contains(":") ? idConGuion : "minecraft:" + idConGuion);
		if (idDirecto != null && BuiltInRegistries.BLOCK.containsKey(idDirecto)) {
			Block exacto = BuiltInRegistries.BLOCK.getValue(idDirecto);
			if (exacto != Blocks.AIR && exacto != Blocks.BEDROCK) {
				this.bloquesObjetivoDinamicos.add(exacto);
			}
		}

		if (this.bloquesObjetivoDinamicos.isEmpty()) {
			for (Block block : BuiltInRegistries.BLOCK) {
				if (block == Blocks.AIR || block == Blocks.CAVE_AIR || block == Blocks.VOID_AIR || block == Blocks.BEDROCK) {
					continue;
				}
				if (this.level() != null && block.defaultBlockState().getDestroySpeed(this.level(), BlockPos.ZERO) < 0.0F) {
					continue;
				}
				Identifier key = BuiltInRegistries.BLOCK.getKey(block);
				String path = key.getPath().toLowerCase(Locale.ROOT);
				String nombreTraducido = normalizarTexto(block.getName().getString());

				boolean coincideAlias = aliasEn != null && (path.equals(aliasEn) || path.endsWith(aliasEn) || path.contains(aliasEn));
				boolean coincideId = path.equals(idConGuion)
					|| path.contains(idConGuion)
					|| path.equals(idSingularGuion)
					|| path.contains(idSingularGuion);
				boolean coincideNombre = !nombreTraducido.isEmpty()
					&& (nombreTraducido.equals(consulta)
						|| nombreTraducido.contains(consulta)
						|| nombreTraducido.equals(consultaSingular)
						|| nombreTraducido.contains(consultaSingular));

				if (coincideAlias || coincideId || coincideNombre) {
					this.bloquesObjetivoDinamicos.add(block);
				}
			}
		}

		// Evitar que "piedra" o "arena" incluyan variantes no deseadas si hubo coincidencia exacta
		if (consulta.equals("piedra")) {
			this.bloquesObjetivoDinamicos.clear();
			this.bloquesObjetivoDinamicos.add(Blocks.STONE);
			this.bloquesObjetivoDinamicos.add(Blocks.DEEPSLATE);
			this.bloquesObjetivoDinamicos.add(Blocks.COBBLESTONE);
		} else if (consulta.equals("tierra")) {
			this.bloquesObjetivoDinamicos.clear();
			this.bloquesObjetivoDinamicos.add(Blocks.DIRT);
			this.bloquesObjetivoDinamicos.add(Blocks.GRASS_BLOCK);
			this.bloquesObjetivoDinamicos.add(Blocks.COARSE_DIRT);
			this.bloquesObjetivoDinamicos.add(Blocks.PODZOL);
			this.bloquesObjetivoDinamicos.add(Blocks.ROOTED_DIRT);
		} else if (consulta.equals("obsidiana") || consulta.equals("odsidiana")) {
			this.bloquesObjetivoDinamicos.clear();
			this.bloquesObjetivoDinamicos.add(Blocks.OBSIDIAN);
			this.bloquesObjetivoDinamicos.add(Blocks.CRYING_OBSIDIAN);
		} else if (consulta.equals("diamante") || consulta.equals("diamantes")) {
			this.bloquesObjetivoDinamicos.clear();
			this.bloquesObjetivoDinamicos.add(Blocks.DIAMOND_ORE);
			this.bloquesObjetivoDinamicos.add(Blocks.DEEPSLATE_DIAMOND_ORE);
		} else if (consulta.equals("hierro") || consulta.equals("ierro")) {
			this.bloquesObjetivoDinamicos.clear();
			this.bloquesObjetivoDinamicos.add(Blocks.IRON_ORE);
			this.bloquesObjetivoDinamicos.add(Blocks.DEEPSLATE_IRON_ORE);
		} else if (consulta.equals("carbon")) {
			this.bloquesObjetivoDinamicos.clear();
			this.bloquesObjetivoDinamicos.add(Blocks.COAL_ORE);
			this.bloquesObjetivoDinamicos.add(Blocks.DEEPSLATE_COAL_ORE);
		} else if (consulta.equals("oro")) {
			this.bloquesObjetivoDinamicos.clear();
			this.bloquesObjetivoDinamicos.add(Blocks.GOLD_ORE);
			this.bloquesObjetivoDinamicos.add(Blocks.DEEPSLATE_GOLD_ORE);
			this.bloquesObjetivoDinamicos.add(Blocks.NETHER_GOLD_ORE);
		}

		return !this.bloquesObjetivoDinamicos.isEmpty();
	}

	private String elegirModoHerramientaParaBloques() {
		for (Block b : this.bloquesObjetivoDinamicos) {
			BlockState st = b.defaultBlockState();
			if (st.is(BlockTags.MINEABLE_WITH_AXE)) {
				return "MADERA";
			}
			if (st.is(BlockTags.MINEABLE_WITH_SHOVEL)) {
				return "PALA";
			}
		}
		return "MINERIA";
	}


	private void limpiarObjetivoCaza() {
		this.nombreEntidadObjetivo = "";
		this.entidadesObjetivoDinamicas.clear();
	}

	public boolean esEntidadCazaValida(@Nullable LivingEntity entidad) {
		if (entidad == null || !entidad.isAlive() || entidad == this) {
			return false;
		}
		if (entidad instanceof Player || this.esAmigoOPropiaFamilia(entidad)) {
			return false;
		}
		if (this.entidadesObjetivoDinamicas.isEmpty() && !this.nombreEntidadObjetivo.isEmpty()) {
			this.configurarEntidadDesdeOrden(this.nombreEntidadObjetivo);
		}
		return this.entidadesObjetivoDinamicas.contains(entidad.getType());
	}

	private boolean configurarEntidadDesdeOrden(String consultaRaw) {
		String consulta = normalizarTexto(consultaRaw);
		consulta = consulta.replaceFirst("^(a |al |los |las |un |una |unos |unas )+", "").trim();
		if (consulta.isEmpty()) {
			return false;
		}

		this.entidadesObjetivoDinamicas.clear();
		this.nombreEntidadObjetivo = consulta;

		String aliasEn = switch (consulta) {
			case "vaca", "vacas" -> "cow";
			case "cerdo", "cerdos", "puerco", "puercos" -> "pig";
			case "oveja", "ovejas" -> "sheep";
			case "gallina", "gallinas", "pollo", "pollos" -> "chicken";
			case "caballo", "caballos" -> "horse";
			case "burro", "burros" -> "donkey";
			case "mula", "mulas" -> "mule";
			case "lobo", "lobos", "perro", "perros" -> "wolf";
			case "gato", "gatos" -> "cat";
			case "zorro", "zorros" -> "fox";
			case "abeja", "abejas" -> "bee";
			case "rana", "ranas" -> "frog";
			case "cabra", "cabras" -> "goat";
			case "llama", "llamas" -> "llama";
			case "camello", "camellos" -> "camel";
			case "panda", "pandas" -> "panda";
			case "oso polar", "osos polares" -> "polar_bear";
			case "delfin", "delfines" -> "dolphin";
			case "ajolote", "ajolotes", "axolote", "axolotes" -> "axolotl";
			case "calamar", "calamares" -> "squid";
			case "calamar luminoso", "calamares luminosos" -> "glow_squid";
			case "tortuga", "tortugas" -> "turtle";
			case "murcielago", "murcielagos" -> "bat";
			case "aldeano", "aldeanos" -> "villager";
			case "golem de hierro", "golems de hierro" -> "iron_golem";
			case "champivaca", "champivacas" -> "mooshroom";
			case "zombi", "zombie", "zombis", "zombies" -> "zombie";
			case "esqueleto", "esqueletos" -> "skeleton";
			case "arana", "aranas" -> "spider";
			case "creeper", "creepers" -> "creeper";
			case "enderman", "endermans" -> "enderman";
			case "bruja", "brujas" -> "witch";
			case "slime", "slimes" -> "slime";
			case "cubo de magma", "cubos de magma" -> "magma_cube";
			case "ghast", "ghasts" -> "ghast";
			case "piglin", "piglins" -> "piglin";
			case "hoglin", "hoglins" -> "hoglin";
			case "blaze", "blazes" -> "blaze";
			case "guardian", "guardianes" -> "guardian";
			case "shulker", "shulkers" -> "shulker";
			case "warden", "wardens" -> "warden";
			case "dragon", "dragon del end" -> "ender_dragon";
			case "wither" -> "wither";
			default -> null;
		};

		String singular = consulta;
		if (consulta.endsWith("es") && consulta.length() > 3) {
			singular = consulta.substring(0, consulta.length() - 2);
		} else if (consulta.endsWith("s") && consulta.length() > 2) {
			singular = consulta.substring(0, consulta.length() - 1);
		}

		String idConGuion = consulta.replace(' ', '_');
		String idSingular = singular.replace(' ', '_');

		Identifier idDirecto = Identifier.tryParse(idConGuion.contains(":") ? idConGuion : "minecraft:" + idConGuion);
		if (idDirecto != null && BuiltInRegistries.ENTITY_TYPE.containsKey(idDirecto)) {
			EntityType<?> tipo = BuiltInRegistries.ENTITY_TYPE.getValue(idDirecto);
			if (tipo != null && tipo != EntityType.PLAYER) {
				this.entidadesObjetivoDinamicas.add(tipo);
			}
		}

		if (this.entidadesObjetivoDinamicas.isEmpty()) {
			for (EntityType<?> tipo : BuiltInRegistries.ENTITY_TYPE) {
				if (tipo == EntityType.PLAYER) {
					continue;
				}
				Identifier key = BuiltInRegistries.ENTITY_TYPE.getKey(tipo);
				String path = key.getPath().toLowerCase(Locale.ROOT);
				String nombreTraducido = normalizarTexto(tipo.getDescription().getString());

				boolean coincideAlias = aliasEn != null && (path.equals(aliasEn) || path.endsWith("_" + aliasEn) || path.contains(aliasEn));
				boolean coincideId = path.equals(idConGuion)
					|| path.contains(idConGuion)
					|| path.equals(idSingular)
					|| path.contains(idSingular);
				boolean coincideNombre = !nombreTraducido.isEmpty()
					&& (nombreTraducido.equals(consulta)
						|| nombreTraducido.contains(consulta)
						|| nombreTraducido.equals(singular)
						|| nombreTraducido.contains(singular));

				if (coincideAlias || coincideId || coincideNombre) {
					this.entidadesObjetivoDinamicas.add(tipo);
				}
			}
		}

		return !this.entidadesObjetivoDinamicas.isEmpty();
	}

	public void recibirOrdenChat(String texto, Player sender) {
		if (texto.equals("mochila")) {
			this.abrirMochila(sender);
			return;
		}

		if (texto.equals("dame")) {
			this.soltarMochilaA(sender);
			return;
		}

		if (texto.equals("monta")) {
			this.montarCaballoCercano(sender);
			return;
		}

		if (texto.equals("baja")) {
			this.bajarCaballo(sender);
			return;
		}

		if (texto.equals("para")) {
			this.tipoTrabajo = "NINGUNA";
			this.limpiarTrabajoDinamico();
			this.limpiarObjetivoCaza();
			this.quieto = true;
			this.montandoCaballo = false;
			if (this.isPassenger()) {
				this.stopRiding();
			}
			this.getNavigation().stop();
			this.equiparHerramienta("COMBATE");
			sender.displayClientMessage(Component.literal("Guardia: Detenido y vigilando"), true);
			return;
		}

		if (texto.equals("sigueme")) {
			this.tipoTrabajo = "NINGUNA";
			this.limpiarTrabajoDinamico();
			this.limpiarObjetivoCaza();
			this.quieto = false;
			this.montandoCaballo = false;
			if (this.isPassenger()) {
				this.stopRiding();
			}
			this.equiparHerramienta("COMBATE");
			sender.displayClientMessage(Component.literal("Guardia: Siguiéndote"), true);
			return;
		}

		if (texto.startsWith("tala")) {
			String extraTala = texto.length() > 4 ? texto.substring(4).trim() : "";
			this.quieto = false;
			this.montandoCaballo = false;
			if (this.isPassenger()) {
				this.stopRiding();
			}
			this.avisoMochilaLlena = false;
			if (!extraTala.isEmpty() && this.configurarBloquesDesdeOrden(extraTala)) {
				this.tipoTrabajo = "DINAMICO";
				this.equiparHerramienta(this.elegirModoHerramientaParaBloques());
				sender.displayClientMessage(Component.literal("Guardia: Talando/buscando " + this.nombreBloqueObjetivo), true);
			} else {
				this.limpiarTrabajoDinamico();
				this.tipoTrabajo = "MADERA";
				this.equiparHerramienta("MADERA");
				sender.displayClientMessage(Component.literal("Guardia: Buscando madera para talar"), true);
			}
			return;
		}

		if (texto.startsWith("mina ")) {
			String bloquePedido = texto.substring(5).trim();
			this.quieto = false;
			this.montandoCaballo = false;
			if (this.isPassenger()) {
				this.stopRiding();
			}
			this.avisoMochilaLlena = false;

			if (this.configurarBloquesDesdeOrden(bloquePedido)) {
				this.limpiarObjetivoCaza();
				this.tipoTrabajo = "DINAMICO";
				this.equiparHerramienta(this.elegirModoHerramientaParaBloques());
				sender.displayClientMessage(Component.literal("Guardia: Buscando y minando " + this.nombreBloqueObjetivo), true);
			} else {
				sender.displayClientMessage(Component.literal("Guardia: No reconozco el bloque '" + bloquePedido + "'"), true);
			}
			return;
		}

		if (texto.startsWith("mata ") || texto.startsWith("caza ")) {
			String entidadPedida = texto.substring(5).trim();
			this.quieto = false;
			this.montandoCaballo = false;
			if (this.isPassenger()) {
				this.stopRiding();
			}
			this.avisoMochilaLlena = false;
			if (this.configurarEntidadDesdeOrden(entidadPedida)) {
				this.limpiarTrabajoDinamico();
				this.tipoTrabajo = "CAZA";
				this.equiparHerramienta("COMBATE");
				sender.displayClientMessage(Component.literal("Guardia: Cazando " + this.nombreEntidadObjetivo), true);
			} else {
				sender.displayClientMessage(Component.literal("Guardia: No reconozco la entidad '" + entidadPedida + "'"), true);
			}
		}
	}

	public void equiparHerramienta(String modo) {
		if (this.level() == null || this.level().isClientSide()) {
			return;
		}

		ItemStack manoActual = this.getMainHandItem();
		if (!manoActual.isEmpty()) {
			if (manoActual.is(ItemTags.PICKAXES)) {
				this.picoGuardado = manoActual.copy();
			} else if (manoActual.is(ItemTags.AXES)) {
				this.hachaGuardada = manoActual.copy();
			} else if (manoActual.is(ItemTags.SHOVELS)) {
				this.palaGuardada = manoActual.copy();
			} else {
				this.armaGuardada = manoActual.copy();
			}
		}

		if (modo.equals("MINERIA") && !this.picoGuardado.isEmpty()) {
			this.setItemSlot(EquipmentSlot.MAINHAND, this.picoGuardado.copy());
		} else if (modo.equals("MADERA") && !this.hachaGuardada.isEmpty()) {
			this.setItemSlot(EquipmentSlot.MAINHAND, this.hachaGuardada.copy());
		} else if (modo.equals("PALA") && !this.palaGuardada.isEmpty()) {
			this.setItemSlot(EquipmentSlot.MAINHAND, this.palaGuardada.copy());
		} else if (!this.armaGuardada.isEmpty()) {
			this.setItemSlot(EquipmentSlot.MAINHAND, this.armaGuardada.copy());
		}
		this.actualizarModoCombate();
	}

	private boolean puedeTeletransportarseA(BlockPos pos) {
		Level level = this.level();
		BlockState suelo = level.getBlockState(pos.below());
		if (!suelo.blocksMotion() || suelo.getFluidState().is(Fluids.LAVA)) {
			return false;
		}
		BlockState pies = level.getBlockState(pos);
		BlockState cabeza = level.getBlockState(pos.above());
		return !pies.blocksMotion()
			&& !cabeza.blocksMotion()
			&& pies.getFluidState().isEmpty()
			&& cabeza.getFluidState().isEmpty();
	}

	private void teletransportarCercaDe(Player dueno) {
		BlockPos base = dueno.blockPosition();
		for (int intento = 0; intento < 15; intento++) {
			int dx = this.random.nextInt(5) - 2;
			int dz = this.random.nextInt(5) - 2;
			if (dx == 0 && dz == 0) {
				continue;
			}
			for (int dy = -2; dy <= 3; dy++) {
				BlockPos candidato = base.offset(dx, dy, dz);
				if (this.puedeTeletransportarseA(candidato)) {
					Entity vehiculo = this.getVehicle();
					this.getNavigation().stop();
					if (vehiculo != null && vehiculo.isAlive()) {
						vehiculo.teleportTo(candidato.getX() + 0.5D, candidato.getY(), candidato.getZ() + 0.5D);
					} else {
						this.teleportTo(candidato.getX() + 0.5D, candidato.getY(), candidato.getZ() + 0.5D);
					}
					this.fallDistance = 0.0F;
					return;
				}
			}
		}
		int ySuperficie = this.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base.getX() + 1, base.getZ() + 1);
		BlockPos respaldo = new BlockPos(base.getX() + 1, ySuperficie, base.getZ() + 1);
		if (this.puedeTeletransportarseA(respaldo)) {
			this.getNavigation().stop();
			this.teleportTo(respaldo.getX() + 0.5D, respaldo.getY(), respaldo.getZ() + 0.5D);
			this.fallDistance = 0.0F;
		}
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(2, new CazarEntidadGoal(this));
		this.goalSelector.addGoal(3, new TrabajarGoal(this));
		this.goalSelector.addGoal(4, new SeguirDuenoGoal(this, 1.15D, 4.0F, 2.0F));
		this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8D));
		this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0F));
		this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new DefenderDuenoGoal(this));
		this.targetSelector.addGoal(2, new AtacarObjetivoDuenoGoal(this));
		this.targetSelector.addGoal(3, new HurtByTargetGoal(this) {
			@Override
			public boolean canUse() {
				if (!super.canUse()) {
					return false;
				}
				return !AldeanoGuardiaEntity.this.esAmigoOPropiaFamilia(this.mob.getLastHurtByMob());
			}
		});
		this.targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(
			this,
			Monster.class,
			10,
			true,
			false,
			(target, level) -> !this.esAmigoOPropiaFamilia(target)
		));

		this.actualizarModoCombate();
	}

	@Override
	public void aiStep() {
		super.aiStep();

		if (this.level().isClientSide()) {
			return;
		}

		// Asegurar que nunca mantenga de objetivo al dueño ni a otro guardia amigo
		LivingEntity objetivo = this.getTarget();
		if (objetivo != null && (!objetivo.isAlive() || this.esAmigoOPropiaFamilia(objetivo))) {
			this.setTarget(null);
			objetivo = null;
		}

		// Reacción inmediata estilo lobo: defender al dueño si le pegan o atacar a quien el dueño golpeó
		Player duenoActual = this.getDueno();
		if (duenoActual != null && duenoActual.isAlive() && !duenoActual.isSpectator() && duenoActual.level() == this.level()) {
			LivingEntity candidatoCombate = null;

			LivingEntity atacanteDueno = duenoActual.getLastHurtByMob();
			if (atacanteDueno != null
				&& atacanteDueno.isAlive()
				&& !this.esAmigoOPropiaFamilia(atacanteDueno)
				&& (duenoActual.tickCount - duenoActual.getLastHurtByMobTimestamp()) <= 100
				&& this.distanceToSqr(atacanteDueno) <= 576.0D) {
				candidatoCombate = atacanteDueno;
			}

			if (candidatoCombate == null) {
				LivingEntity golpeadoPorDueno = duenoActual.getLastHurtMob();
				if (golpeadoPorDueno != null
					&& golpeadoPorDueno.isAlive()
					&& !this.esAmigoOPropiaFamilia(golpeadoPorDueno)
					&& (duenoActual.tickCount - duenoActual.getLastHurtMobTimestamp()) <= 100
					&& this.distanceToSqr(golpeadoPorDueno) <= 576.0D) {
					candidatoCombate = golpeadoPorDueno;
				}
			}

			if (candidatoCombate != null && this.getTarget() != candidatoCombate) {
				if (this.quieto) {
					this.quieto = false;
				}
				if (!this.tipoTrabajo.equals("NINGUNA")) {
					this.tipoTrabajo = "NINGUNA";
				}
				this.equiparHerramienta("COMBATE");
				this.setTarget(candidatoCombate);
				objetivo = candidatoCombate;
			}

			// Teletransporte si está siguiendo al dueño y este se aleja más de 16 bloques (16*16 = 256)
			if (this.cooldownTeletransporte > 0) {
				this.cooldownTeletransporte--;
			} else if (!this.quieto
				&& this.tipoTrabajo.equals("NINGUNA")
				&& (objetivo == null || !objetivo.isAlive())
				&& this.distanceToSqr(duenoActual) > 256.0D) {
				this.teletransportarCercaDe(duenoActual);
				this.cooldownTeletransporte = 20;
			}
		}

		// Si pidió montar caballo pero aún no subió, acercarse al caballo libre más cercano
		if (this.montandoCaballo && !this.isPassenger()) {
			List<AbstractHorse> caballos = this.level().getEntitiesOfClass(
				AbstractHorse.class,
				this.getBoundingBox().inflate(16.0D),
				h -> h.isAlive() && !h.isVehicle()
			);
			AbstractHorse masCercano = null;
			double mejorDist = Double.MAX_VALUE;
			for (AbstractHorse caballo : caballos) {
				double d = this.distanceToSqr(caballo);
				if (d < mejorDist) {
					mejorDist = d;
					masCercano = caballo;
				}
			}
			if (masCercano != null) {
				if (mejorDist <= 9.0D) {
					this.startRiding(masCercano, true);
				} else {
					this.getNavigation().moveTo(masCercano, 1.2D);
				}
			}
		}

		// 1. Cambiar a arma/espada/arco/ballesta automáticamente si hay peligro en combate
		if (objetivo != null && objetivo.isAlive()) {
			ItemStack mano = this.getMainHandItem();
			if ((mano.is(ItemTags.PICKAXES) || mano.is(ItemTags.AXES) || mano.is(ItemTags.SHOVELS)) && !this.armaGuardada.isEmpty()) {
				this.equiparHerramienta("COMBATE");
			}
		}

		// 2. Recoger ítems del suelo automáticamente para guardarlos en su mochila
		if (this.cooldownRecoger > 0) {
			this.cooldownRecoger--;
		} else {
			this.cooldownRecoger = 10;
			var itemsCerca = this.level().getEntitiesOfClass(
				ItemEntity.class,
				this.getBoundingBox().inflate(2.5D),
				item -> item.isAlive() && !item.getItem().isEmpty()
			);
			for (ItemEntity itemEntity : itemsCerca) {
				ItemStack sobrante = this.mochila.addItem(itemEntity.getItem().copy());
				if (sobrante.isEmpty()) {
					itemEntity.discard();
					this.playSound(SoundEvents.ITEM_PICKUP, 0.4F, 1.4F);
				} else if (sobrante.getCount() < itemEntity.getItem().getCount()) {
					itemEntity.setItem(sobrante);
					this.playSound(SoundEvents.ITEM_PICKUP, 0.4F, 1.4F);
				} else if (!this.avisoMochilaLlena) {
					this.avisoMochilaLlena = true;
					Player dueno = this.getDueno();
					if (dueno != null) {
						dueno.displayClientMessage(Component.literal("Guardia: ¡Mochila llena! Agáchate + clic derecho o escribe 'dame'"), true);
					}
				}
			}
		}

		// 3. Cubrirse con el escudo contra creepers, flechas/arqueros y cualquier mob si le baja la vida
		if (this.getOffhandItem().getItem() instanceof ShieldItem) {
			LivingEntity amenaza = null;

			var creepers = this.level().getEntitiesOfClass(Creeper.class, this.getBoundingBox().inflate(7.0D));
			for (Creeper c : creepers) {
				if (c.getSwellDir() > 0) {
					amenaza = c;
					break;
				}
			}

			if (amenaza == null) {
				var flechas = this.level().getEntitiesOfClass(AbstractArrow.class, this.getBoundingBox().inflate(8.0D));
				for (AbstractArrow f : flechas) {
					if (!f.onGround() && f.getOwner() != this && f.getDeltaMovement().lengthSqr() > 0.05D) {
						amenaza = f.getOwner() instanceof LivingEntity le ? le : null;
						if (amenaza == null) {
							this.getLookControl().setLookAt(f, 30.0F, 30.0F);
						}
						break;
					}
				}
			}

			if (amenaza == null && objetivo != null && objetivo.isAlive()) {
				boolean esArquero = objetivo instanceof RangedAttackMob
					|| objetivo.getMainHandItem().getItem() instanceof BowItem
					|| objetivo.getMainHandItem().getItem() instanceof CrossbowItem;
				if (esArquero && this.distanceToSqr(objetivo) > 9.0D) {
					amenaza = objetivo;
				}
			}

			if (amenaza == null && objetivo != null && objetivo.isAlive() && this.getHealth() <= this.getMaxHealth() * 0.5F) {
				amenaza = objetivo;
			}

			boolean hayFlechaCerca = !this.level().getEntitiesOfClass(
				AbstractArrow.class,
				this.getBoundingBox().inflate(8.0D),
				f -> !f.onGround() && f.getOwner() != this && f.getDeltaMovement().lengthSqr() > 0.05D
			).isEmpty();

			if (amenaza != null || hayFlechaCerca) {
				if (amenaza != null) {
					this.getLookControl().setLookAt(amenaza, 30.0F, 30.0F);
				}
				if (!this.isUsingItem()) {
					this.startUsingItem(InteractionHand.OFF_HAND);
				}
			} else if (this.isUsingItem() && this.getUsedItemHand() == InteractionHand.OFF_HAND) {
				this.stopUsingItem();
			}
		}

		// 4. Comer pan automáticamente si le baja la vida
		if (this.cooldownComida > 0) {
			this.cooldownComida--;
		} else if (this.panesGuardados > 0 && this.getHealth() <= this.getMaxHealth() - 4.0F) {
			this.panesGuardados--;
			this.heal(5.0F);
			this.cooldownComida = 30;
			this.playSound(SoundEvents.GENERIC_EAT.value(), 1.0F, 1.0F);
			if (this.level() instanceof ServerLevel serverLevel) {
				serverLevel.sendParticles(
					new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.BREAD)),
					this.getX(),
					this.getEyeY() - 0.2D,
					this.getZ(),
					8,
					0.2D,
					0.2D,
					0.2D,
					0.05D
				);
			}
		}
	}

	@Override
	public InteractionResult mobInteract(Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);

		// Agachado (Shift + clic derecho): abrir la mochila del guardia
		if (player.isShiftKeyDown() && hand == InteractionHand.MAIN_HAND) {
			if (!this.level().isClientSide()) {
				if (this.duenoUuid == null) {
					this.setDueno(player);
				}
				if (this.duenoUuid.equals(player.getUUID())) {
					this.abrirMochila(player);
				} else {
					player.displayClientMessage(Component.literal("Esta mochila pertenece a " + this.nombreDueno), true);
				}
			}
			return InteractionResult.SUCCESS;
		}

		if (stack.isEmpty()) {
			if (!this.level().isClientSide() && hand == InteractionHand.MAIN_HAND) {
				if (this.duenoUuid == null) {
					this.setDueno(player);
					player.displayClientMessage(Component.literal("Ahora este guardia te sigue"), true);
				} else if (this.duenoUuid.equals(player.getUUID())) {
					this.tipoTrabajo = "NINGUNA";
					this.quieto = !this.quieto;
					this.getNavigation().stop();
					this.equiparHerramienta("COMBATE");
					player.displayClientMessage(
						Component.literal(this.quieto ? "Guardia: Vigilando este punto" : "Guardia: Siguiéndote"),
						true
					);
				}
			}
			return InteractionResult.SUCCESS;
		}

		if (!this.level().isClientSide()) {
			if (this.duenoUuid == null) {
				this.setDueno(player);
			}

			if (stack.is(Items.BREAD)) {
				int espacio = 64 - this.panesGuardados;
				if (espacio > 0) {
					int cantidad = Math.min(espacio, stack.getCount());
					this.panesGuardados += cantidad;
					stack.consume(cantidad, player);
					this.playSound(SoundEvents.ITEM_PICKUP, 1.0F, 1.0F);
					player.displayClientMessage(Component.literal("Panes guardados: " + this.panesGuardados + "/64"), true);
				} else {
					player.displayClientMessage(Component.literal("Ya tiene 64 panes"), true);
				}
				return InteractionResult.SUCCESS;
			}

			if (stack.getItem() instanceof ShieldItem) {
				ItemStack anterior = this.getOffhandItem();
				this.setItemSlot(EquipmentSlot.OFFHAND, stack.copyWithCount(1));
				stack.consume(1, player);
				if (!anterior.isEmpty()) {
					this.spawnAtLocation((ServerLevel) this.level(), anterior);
				}
				player.displayClientMessage(Component.literal("Escudo equipado"), true);
				return InteractionResult.SUCCESS;
			}

			if (stack.is(ItemTags.PICKAXES)) {
				ItemStack anterior = this.picoGuardado;
				this.picoGuardado = stack.copyWithCount(1);
				stack.consume(1, player);
				if (!anterior.isEmpty()) {
					this.spawnAtLocation((ServerLevel) this.level(), anterior);
				}
				player.displayClientMessage(Component.literal("Pico guardado"), true);
				return InteractionResult.SUCCESS;
			}

			if (stack.is(ItemTags.AXES)) {
				ItemStack anterior = this.hachaGuardada;
				this.hachaGuardada = stack.copyWithCount(1);
				stack.consume(1, player);
				if (!anterior.isEmpty()) {
					this.spawnAtLocation((ServerLevel) this.level(), anterior);
				}
				player.displayClientMessage(Component.literal("Hacha guardada"), true);
				return InteractionResult.SUCCESS;
			}

			if (stack.is(ItemTags.SHOVELS)) {
				ItemStack anterior = this.palaGuardada;
				this.palaGuardada = stack.copyWithCount(1);
				stack.consume(1, player);
				if (!anterior.isEmpty()) {
					this.spawnAtLocation((ServerLevel) this.level(), anterior);
				}
				player.displayClientMessage(Component.literal("Pala guardada"), true);
				return InteractionResult.SUCCESS;
			}

			EquipmentSlot slot = this.getEquipmentSlotForItem(stack);
			boolean esArmadura = slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR;
			boolean esEspada = stack.is(ItemTags.SWORDS);
			boolean esArco = stack.getItem() instanceof BowItem;
			boolean esBallesta = stack.getItem() instanceof CrossbowItem;
			boolean esArmaExtra = stack.getItem() instanceof MaceItem
				|| stack.getItem() instanceof TridentItem
				|| stack.is(ItemTags.SPEARS);

			if (esArmadura || esEspada || esArco || esBallesta || esArmaExtra) {
				EquipmentSlot destino = esArmadura ? slot : EquipmentSlot.MAINHAND;
				ItemStack anterior = esArmadura ? this.getItemBySlot(destino) : this.armaGuardada;
				if (esArmadura) {
					this.setItemSlot(destino, stack.copyWithCount(1));
				} else {
					this.armaGuardada = stack.copyWithCount(1);
					this.setItemSlot(EquipmentSlot.MAINHAND, this.armaGuardada.copy());
				}
				stack.consume(1, player);
				if (!anterior.isEmpty()) {
					this.spawnAtLocation((ServerLevel) this.level(), anterior);
				}
				if (esBallesta) {
					player.displayClientMessage(Component.literal("Ballesta equipada"), true);
				}
				this.actualizarModoCombate();
				return InteractionResult.SUCCESS;
			}
		}

		return InteractionResult.SUCCESS;
	}

	@Override
	protected void dropEquipment(ServerLevel serverLevel) {
		super.dropEquipment(serverLevel);
		for (int i = 0; i < this.mochila.getContainerSize(); i++) {
			ItemStack stack = this.mochila.getItem(i);
			if (!stack.isEmpty()) {
				this.spawnAtLocation(serverLevel, stack);
				this.mochila.setItem(i, ItemStack.EMPTY);
			}
		}
		if (!this.picoGuardado.isEmpty() && !ItemStack.matches(this.picoGuardado, this.getMainHandItem())) {
			this.spawnAtLocation(serverLevel, this.picoGuardado);
		}
		if (!this.hachaGuardada.isEmpty() && !ItemStack.matches(this.hachaGuardada, this.getMainHandItem())) {
			this.spawnAtLocation(serverLevel, this.hachaGuardada);
		}
		if (!this.palaGuardada.isEmpty() && !ItemStack.matches(this.palaGuardada, this.getMainHandItem())) {
			this.spawnAtLocation(serverLevel, this.palaGuardada);
		}
	}

	public void actualizarModoCombate() {
		if (this.level() == null || this.level().isClientSide()) {
			return;
		}
		if (this.metaArco == null) {
			this.metaArco = new RangedAttackGoal(this, 1.0D, 20, 15.0F);
		}
		if (this.metaCuerpoACuerpo == null) {
			this.metaCuerpoACuerpo = new MeleeAttackGoal(this, 1.15D, false);
		}

		this.goalSelector.removeGoal(this.metaArco);
		this.goalSelector.removeGoal(this.metaCuerpoACuerpo);

		var mano = this.getMainHandItem().getItem();
		if (mano instanceof BowItem || mano instanceof CrossbowItem) {
			this.goalSelector.addGoal(2, this.metaArco);
		} else {
			this.goalSelector.addGoal(2, this.metaCuerpoACuerpo);
		}
	}

	@Override
	public void performRangedAttack(LivingEntity objetivo, float fuerza) {
		if (objetivo == null || this.esAmigoOPropiaFamilia(objetivo)) {
			return;
		}
		ItemStack arma = this.getMainHandItem();
		boolean esBallesta = arma.getItem() instanceof CrossbowItem;
		ItemStack flechaItem = this.getProjectile(arma);
		var flecha = ProjectileUtil.getMobArrow(this, flechaItem, fuerza, arma);

		double dx = objetivo.getX() - this.getX();
		double dy = objetivo.getY(0.3333333333333333D) - flecha.getY();
		double dz = objetivo.getZ() - this.getZ();
		double distancia = Math.sqrt(dx * dx + dz * dz);

		if (esBallesta) {
			flecha.shoot(dx, dy + distancia * 0.1D, dz, 2.4F, 4.0F);
			this.playSound(SoundEvents.CROSSBOW_SHOOT, 1.0F, 1.0F);
		} else {
			flecha.shoot(dx, dy + distancia * 0.2D, dz, 1.6F, 8.0F);
			this.playSound(SoundEvents.SKELETON_SHOOT, 1.0F, 1.0F);
		}
		this.level().addFreshEntity(flecha);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		if (this.duenoUuid != null) {
			output.putString("DuenoUUID", this.duenoUuid.toString());
		}
		if (this.nombreDueno != null && !this.nombreDueno.isEmpty()) {
			output.putString("NombreDueno", this.nombreDueno);
		}
		output.putBoolean("Quieto", this.quieto);
		output.putBoolean("MontandoCaballo", this.montandoCaballo);
		output.putInt("PanesGuardados", this.panesGuardados);
		output.putString("TipoTrabajo", this.tipoTrabajo);
		if (this.nombreBloqueObjetivo != null && !this.nombreBloqueObjetivo.isEmpty()) {
			output.putString("NombreBloqueObjetivo", this.nombreBloqueObjetivo);
		}
		if (this.nombreEntidadObjetivo != null && !this.nombreEntidadObjetivo.isEmpty()) {
			output.putString("NombreEntidadObjetivo", this.nombreEntidadObjetivo);
		}
		ContainerHelper.saveAllItems(output, this.mochila.getItems());
		if (!this.armaGuardada.isEmpty()) {
			output.store("ArmaGuardada", ItemStack.CODEC, this.armaGuardada);
		}
		if (!this.picoGuardado.isEmpty()) {
			output.store("PicoGuardado", ItemStack.CODEC, this.picoGuardado);
		}
		if (!this.hachaGuardada.isEmpty()) {
			output.store("HachaGuardada", ItemStack.CODEC, this.hachaGuardada);
		}
		if (!this.palaGuardada.isEmpty()) {
			output.store("PalaGuardada", ItemStack.CODEC, this.palaGuardada);
		}
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		input.getString("DuenoUUID").ifPresent(s -> {
			try {
				this.duenoUuid = UUID.fromString(s);
			} catch (IllegalArgumentException ignored) {
			}
		});
		this.nombreDueno = input.getStringOr("NombreDueno", "");
		this.actualizarNickDueno();
		this.quieto = input.getBooleanOr("Quieto", false);
		this.montandoCaballo = input.getBooleanOr("MontandoCaballo", false);
		this.panesGuardados = input.getIntOr("PanesGuardados", 0);
		this.tipoTrabajo = input.getStringOr("TipoTrabajo", "NINGUNA");
		this.nombreBloqueObjetivo = input.getStringOr("NombreBloqueObjetivo", "");
		if (this.tipoTrabajo.equals("DINAMICO") && !this.nombreBloqueObjetivo.isEmpty() && this.level() != null) {
			this.configurarBloquesDesdeOrden(this.nombreBloqueObjetivo);
		}
		this.nombreEntidadObjetivo = input.getStringOr("NombreEntidadObjetivo", "");
		if (this.tipoTrabajo.equals("CAZA") && !this.nombreEntidadObjetivo.isEmpty()) {
			this.configurarEntidadDesdeOrden(this.nombreEntidadObjetivo);
		}
		ContainerHelper.loadAllItems(input, this.mochila.getItems());
		this.armaGuardada = input.read("ArmaGuardada", ItemStack.CODEC).orElse(ItemStack.EMPTY);
		this.picoGuardado = input.read("PicoGuardado", ItemStack.CODEC).orElse(ItemStack.EMPTY);
		this.hachaGuardada = input.read("HachaGuardada", ItemStack.CODEC).orElse(ItemStack.EMPTY);
		this.palaGuardada = input.read("PalaGuardada", ItemStack.CODEC).orElse(ItemStack.EMPTY);
		this.actualizarModoCombate();
	}

	private static class DefenderDuenoGoal extends Goal {
		private final AldeanoGuardiaEntity guardia;
		private LivingEntity atacanteObjetivo;

		public DefenderDuenoGoal(AldeanoGuardiaEntity guardia) {
			this.guardia = guardia;
			this.setFlags(EnumSet.of(Goal.Flag.TARGET));
		}

		@Override
		public boolean canUse() {
			Player dueno = this.guardia.getDueno();
			if (dueno == null || !dueno.isAlive() || dueno.isSpectator()) {
				return false;
			}
			LivingEntity ultimoAtacante = dueno.getLastHurtByMob();
			if (ultimoAtacante != null
				&& ultimoAtacante.isAlive()
				&& !this.guardia.esAmigoOPropiaFamilia(ultimoAtacante)
				&& this.guardia.distanceToSqr(ultimoAtacante) <= 576.0D) {
				this.atacanteObjetivo = ultimoAtacante;
				return true;
			}
			List<LivingEntity> cercanos = this.guardia.level().getEntitiesOfClass(
				LivingEntity.class,
				dueno.getBoundingBox().inflate(16.0D),
				ent -> ent != null
					&& ent.isAlive()
					&& !this.guardia.esAmigoOPropiaFamilia(ent)
					&& ent.getLastHurtMob() == dueno
			);
			if (!cercanos.isEmpty()) {
				this.atacanteObjetivo = cercanos.get(0);
				return true;
			}
			return false;
		}

		@Override
		public void stop() {
			this.atacanteObjetivo = null;
			this.guardia.setTarget(null);
		}

		@Override
		public void start() {
			this.guardia.setTarget(this.atacanteObjetivo);
			super.start();
		}

		@Override
		public boolean canContinueToUse() {
			LivingEntity actual = this.guardia.getTarget();
			return actual != null
				&& actual.isAlive()
				&& !this.guardia.esAmigoOPropiaFamilia(actual);
		}
	}

	private static class AtacarObjetivoDuenoGoal extends Goal {
		private final AldeanoGuardiaEntity guardia;
		private LivingEntity objetivoDueno;

		public AtacarObjetivoDuenoGoal(AldeanoGuardiaEntity guardia) {
			this.guardia = guardia;
			this.setFlags(EnumSet.of(Goal.Flag.TARGET));
		}

		@Override
		public boolean canUse() {
			Player dueno = this.guardia.getDueno();
			if (dueno == null || !dueno.isAlive() || dueno.isSpectator()) {
				return false;
			}
			LivingEntity victima = dueno.getLastHurtMob();
			if (victima != null
				&& victima.isAlive()
				&& !this.guardia.esAmigoOPropiaFamilia(victima)
				&& this.guardia.distanceToSqr(victima) <= 576.0D) {
				this.objetivoDueno = victima;
				return true;
			}
			return false;
		}

		@Override
		public void start() {
			this.guardia.setTarget(this.objetivoDueno);
			super.start();
		}

		@Override
		public boolean canContinueToUse() {
			LivingEntity actual = this.guardia.getTarget();
			return actual != null
				&& actual.isAlive()
				&& !this.guardia.esAmigoOPropiaFamilia(actual);
		}
	}

	private static class TrabajarGoal extends Goal {
		private final AldeanoGuardiaEntity guardia;
		private BlockPos objetivoPos;
		private int ticksSinAvance = 0;
		private int cooldownAccion = 0;

		public TrabajarGoal(AldeanoGuardiaEntity guardia) {
			this.guardia = guardia;
			this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			if (this.guardia.estaQuieto() || this.guardia.estaMontandoCaballo() || this.guardia.getTarget() != null) {
				return false;
			}
			if (this.guardia.getTipoTrabajo().equals("NINGUNA")) {
				return false;
			}
			if (this.guardia.getTipoTrabajo().equals("DINAMICO") && this.guardia.bloquesObjetivoDinamicos.isEmpty()) {
				if (!this.guardia.nombreBloqueObjetivo.isEmpty()) {
					this.guardia.configurarBloquesDesdeOrden(this.guardia.nombreBloqueObjetivo);
				}
				if (this.guardia.bloquesObjetivoDinamicos.isEmpty()) {
					return false;
				}
			}
			this.objetivoPos = this.buscarBloqueObjetivo();
			return this.objetivoPos != null;
		}

		@Override
		public boolean canContinueToUse() {
			if (this.guardia.estaQuieto() || this.guardia.estaMontandoCaballo() || this.guardia.getTarget() != null) {
				return false;
			}
			if (this.guardia.getTipoTrabajo().equals("NINGUNA") || this.objetivoPos == null) {
				return false;
			}
			return this.esBloqueObjetivo(this.guardia.level().getBlockState(this.objetivoPos)) && this.ticksSinAvance < 400;
		}

		@Override
		public void start() {
			this.ticksSinAvance = 0;
			String trabajo = this.guardia.getTipoTrabajo();
			if (trabajo.equals("DINAMICO")) {
				this.guardia.equiparHerramienta(this.guardia.elegirModoHerramientaParaBloques());
			} else if (trabajo.equals("MADERA")) {
				this.guardia.equiparHerramienta("MADERA");
			} else if (trabajo.equals("TIERRA")) {
				this.guardia.equiparHerramienta("PALA");
			} else {
				this.guardia.equiparHerramienta("MINERIA");
			}
		}

		@Override
		public void tick() {
			if (this.objetivoPos == null) {
				return;
			}

			Level level = this.guardia.level();
			this.guardia.getLookControl().setLookAt(
				this.objetivoPos.getX() + 0.5D,
				this.objetivoPos.getY() + 0.5D,
				this.objetivoPos.getZ() + 0.5D
			);

			if (this.cooldownAccion > 0) {
				this.cooldownAccion--;
				return;
			}

			double distSq = this.guardia.distanceToSqr(
				this.objetivoPos.getX() + 0.5D,
				this.objetivoPos.getY() + 0.5D,
				this.objetivoPos.getZ() + 0.5D
			);

			if (distSq <= 16.0D) {
				BlockState estadoObj = level.getBlockState(this.objetivoPos);
				if (!estadoObj.isAir() && !estadoObj.is(Blocks.BEDROCK) && estadoObj.getDestroySpeed(level, this.objetivoPos) >= 0.0F) {
					this.guardia.swing(InteractionHand.MAIN_HAND);
					level.destroyBlock(this.objetivoPos, true, this.guardia);
					this.cooldownAccion = 8;
					this.ticksSinAvance = 0;
					this.objetivoPos = this.buscarBloqueObjetivo();
					if (this.objetivoPos == null) {
						this.guardia.getNavigation().stop();
					}
					return;
				}
			}

			this.ticksSinAvance++;
			BlockPos pies = this.guardia.blockPosition();
			int difY = this.objetivoPos.getY() - pies.getY();

			this.guardia.getNavigation().moveTo(
				this.objetivoPos.getX() + 0.5D,
				this.objetivoPos.getY(),
				this.objetivoPos.getZ() + 0.5D,
				1.1D
			);

			BlockPos frenteCabeza = pies.relative(this.guardia.getDirection()).above();
			BlockState estadoFrente = level.getBlockState(frenteCabeza);
			if (estadoFrente.is(BlockTags.LEAVES)) {
				this.guardia.swing(InteractionHand.MAIN_HAND);
				level.destroyBlock(frenteCabeza, true, this.guardia);
				this.cooldownAccion = 6;
				return;
			}

			if (difY > 2 && Math.abs(this.objetivoPos.getX() - pies.getX()) <= 2 && Math.abs(this.objetivoPos.getZ() - pies.getZ()) <= 2) {
				BlockPos arriba = pies.above(2);
				if (!level.getBlockState(arriba).isAir()) {
					level.destroyBlock(arriba, true, this.guardia);
				}
				if (this.guardia.onGround() && level.getBlockState(pies).isAir()) {
					this.guardia.setDeltaMovement(new Vec3(0.0D, 0.42D, 0.0D));
					this.guardia.setPos(pies.getX() + 0.5D, pies.getY() + 1.05D, pies.getZ() + 0.5D);
					level.setBlockAndUpdate(pies, Blocks.COBBLESTONE.defaultBlockState());
					this.cooldownAccion = 10;
					this.ticksSinAvance = 0;
				}
				return;
			}

			boolean esMineria = !this.guardia.getTipoTrabajo().equals("MADERA");
			boolean cercaHorizontal = Math.abs(this.objetivoPos.getX() - pies.getX()) <= 3
				&& Math.abs(this.objetivoPos.getZ() - pies.getZ()) <= 3;

			if (esMineria && difY < -1 && (cercaHorizontal || this.guardia.getNavigation().isDone())) {
				BlockPos debajo = pies.below();
				BlockPos dosDebajo = pies.below(2);
				BlockPos tresDebajo = pies.below(3);
				BlockState estadoDebajo = level.getBlockState(debajo);
				BlockState estadoDosDebajo = level.getBlockState(dosDebajo);
				BlockState estadoTresDebajo = level.getBlockState(tresDebajo);

				if (estadoDebajo.getFluidState().is(Fluids.LAVA)
					|| estadoDosDebajo.getFluidState().is(Fluids.LAVA)
					|| estadoTresDebajo.getFluidState().is(Fluids.LAVA)) {
					this.guardia.tipoTrabajo = "NINGUNA";
					Player dueno = this.guardia.getDueno();
					if (dueno != null) {
						dueno.displayClientMessage(Component.literal("Guardia: ¡Lava debajo! Deteniendo excavación"), true);
					}
					return;
				}

				if (estadoDebajo.is(Blocks.BEDROCK)) {
					this.ticksSinAvance++;
					return;
				}

				if (!estadoDebajo.isAir() && estadoDebajo.getDestroySpeed(level, debajo) >= 0.0F) {
					this.guardia.swing(InteractionHand.MAIN_HAND);
					level.destroyBlock(debajo, true, this.guardia);
					this.cooldownAccion = 6;
					this.ticksSinAvance = 0;
					return;
				}

				BlockPos bloqueObjetivoAbajo = this.objetivoPos.above();
				if (!bloqueObjetivoAbajo.equals(debajo)
					&& bloqueObjetivoAbajo.getY() > level.getMinY()
					&& !level.getBlockState(bloqueObjetivoAbajo).isAir()
					&& !level.getBlockState(bloqueObjetivoAbajo).is(Blocks.BEDROCK)
					&& level.getBlockState(bloqueObjetivoAbajo).getDestroySpeed(level, bloqueObjetivoAbajo) >= 0.0F
					&& this.guardia.distanceToSqr(bloqueObjetivoAbajo.getX() + 0.5D, bloqueObjetivoAbajo.getY() + 0.5D, bloqueObjetivoAbajo.getZ() + 0.5D) <= 20.0D) {
					this.guardia.swing(InteractionHand.MAIN_HAND);
					level.destroyBlock(bloqueObjetivoAbajo, true, this.guardia);
					this.cooldownAccion = 6;
					this.ticksSinAvance = 0;
				}
			}
		}

		private BlockPos buscarBloqueObjetivo() {
			BlockPos centro = this.guardia.blockPosition();
			Level level = this.guardia.level();
			BlockPos masCercano = null;
			double mejorDist = Double.MAX_VALUE;

			for (int dx = -30; dx <= 30; dx++) {
				for (int dy = -64; dy <= 30; dy++) {
					for (int dz = -30; dz <= 30; dz++) {
						BlockPos pos = centro.offset(dx, dy, dz);
						if (this.esBloqueObjetivo(level.getBlockState(pos))) {
							double d = centro.distSqr(pos);
							if (d < mejorDist) {
								mejorDist = d;
								masCercano = pos.immutable();
							}
						}
					}
				}
			}
			return masCercano;
		}

		private boolean esBloqueObjetivo(BlockState state) {
			String trabajo = this.guardia.getTipoTrabajo();
			if (trabajo.equals("DINAMICO")) {
				return this.guardia.bloquesObjetivoDinamicos.contains(state.getBlock());
			}
			return switch (trabajo) {
				case "DIAMANTE" -> state.is(Blocks.DIAMOND_ORE) || state.is(Blocks.DEEPSLATE_DIAMOND_ORE);
				case "HIERRO" -> state.is(Blocks.IRON_ORE) || state.is(Blocks.DEEPSLATE_IRON_ORE);
				case "CARBON" -> state.is(Blocks.COAL_ORE) || state.is(Blocks.DEEPSLATE_COAL_ORE);
				case "ORO" -> state.is(Blocks.GOLD_ORE) || state.is(Blocks.DEEPSLATE_GOLD_ORE);
				case "PIEDRA" -> state.is(Blocks.STONE) || state.is(Blocks.DEEPSLATE) || state.is(Blocks.COBBLESTONE);
				case "OBSIDIANA" -> state.is(Blocks.OBSIDIAN) || state.is(Blocks.CRYING_OBSIDIAN);
				case "TIERRA" -> state.is(BlockTags.DIRT);
				case "MADERA" -> state.is(BlockTags.LOGS);
				default -> false;
			};
		}
	}

	private static class SeguirDuenoGoal extends Goal {
		private final AldeanoGuardiaEntity guardia;
		private final double velocidad;
		private final float distanciaInicio;
		private final float distanciaParada;
		private Player dueno;
		private int contadorRuta;

		public SeguirDuenoGoal(AldeanoGuardiaEntity guardia, double velocidad, float distanciaInicio, float distanciaParada) {
			this.guardia = guardia;
			this.velocidad = velocidad;
			this.distanciaInicio = distanciaInicio;
			this.distanciaParada = distanciaParada;
			this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			if (this.guardia.estaQuieto() || this.guardia.estaMontandoCaballo() || this.guardia.getTarget() != null || !this.guardia.getTipoTrabajo().equals("NINGUNA")) {
				return false;
			}
			Player p = this.guardia.getDueno();
			if (p == null || p.isSpectator() || !p.isAlive()) {
				return false;
			}
			if (this.guardia.distanceToSqr(p) < (double) (this.distanciaInicio * this.distanciaInicio)) {
				return false;
			}
			this.dueno = p;
			return true;
		}

		@Override
		public boolean canContinueToUse() {
			if (this.guardia.estaQuieto() || this.guardia.estaMontandoCaballo() || this.guardia.getTarget() != null || !this.guardia.getTipoTrabajo().equals("NINGUNA") || this.dueno == null || !this.dueno.isAlive()) {
				return false;
			}
			return !this.guardia.getNavigation().isDone()
				&& this.guardia.distanceToSqr(this.dueno) > (double) (this.distanciaParada * this.distanciaParada);
		}

		@Override
		public void start() {
			this.contadorRuta = 0;
		}

		@Override
		public void tick() {
			if (this.dueno == null) {
				return;
			}
			this.guardia.getLookControl().setLookAt(this.dueno, 10.0F, this.guardia.getMaxHeadXRot());
			if (--this.contadorRuta <= 0) {
				this.contadorRuta = 10;
				this.guardia.getNavigation().moveTo(this.dueno, this.velocidad);
			}
		}
	}

	private static class CazarEntidadGoal extends Goal {
		private final AldeanoGuardiaEntity guardia;
		private LivingEntity presaActual;
		private int cooldownGolpe = 0;

		public CazarEntidadGoal(AldeanoGuardiaEntity guardia) {
			this.guardia = guardia;
			this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			if (this.guardia.estaQuieto() || this.guardia.estaMontandoCaballo() || this.guardia.getTarget() != null) {
				return false;
			}
			if (!this.guardia.getTipoTrabajo().equals("CAZA")) {
				return false;
			}
			this.presaActual = this.buscarPresaCercana();
			return this.presaActual != null;
		}

		@Override
		public boolean canContinueToUse() {
			if (this.guardia.estaQuieto() || this.guardia.estaMontandoCaballo() || this.guardia.getTarget() != null) {
				return false;
			}
			if (!this.guardia.getTipoTrabajo().equals("CAZA")) {
				return false;
			}
			if (this.presaActual == null || !this.presaActual.isAlive() || !this.guardia.esEntidadCazaValida(this.presaActual)) {
				this.presaActual = this.buscarPresaCercana();
			}
			return this.presaActual != null;
		}

		@Override
		public void start() {
			this.cooldownGolpe = 0;
			this.guardia.equiparHerramienta("COMBATE");
		}

		@Override
		public void stop() {
			this.presaActual = null;
			this.cooldownGolpe = 0;
			this.guardia.getNavigation().stop();
		}

		@Override
		public void tick() {
			if (this.presaActual == null || !this.presaActual.isAlive()) {
				this.presaActual = this.buscarPresaCercana();
				if (this.presaActual == null) {
					return;
				}
			}

			if (this.cooldownGolpe > 0) {
				this.cooldownGolpe--;
			}

			this.guardia.getLookControl().setLookAt(this.presaActual, 30.0F, 30.0F);
			this.guardia.getNavigation().moveTo(this.presaActual, 1.25D);

			double distSq = this.guardia.distanceToSqr(this.presaActual);
			if (distSq <= 9.0D && this.cooldownGolpe <= 0) {
				this.guardia.swing(InteractionHand.MAIN_HAND);
				if (this.guardia.level() instanceof ServerLevel serverLevel) {
					this.guardia.doHurtTarget(serverLevel, this.presaActual);
				}
				this.cooldownGolpe = 12;
			}
		}

		private @Nullable LivingEntity buscarPresaCercana() {
			List<LivingEntity> candidatos = this.guardia.level().getEntitiesOfClass(
				LivingEntity.class,
				this.guardia.getBoundingBox().inflate(30.0D),
				(Predicate<LivingEntity>) this.guardia::esEntidadCazaValida
			);
			LivingEntity mejor = null;
			double mejorDist = Double.MAX_VALUE;
			for (LivingEntity ent : candidatos) {
				double d = this.guardia.distanceToSqr(ent);
				if (d < mejorDist) {
					mejorDist = d;
					mejor = ent;
				}
			}
			return mejor;
		}
	}

}
