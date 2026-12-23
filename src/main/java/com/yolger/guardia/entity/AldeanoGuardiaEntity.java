package com.yolger.guardia.entity;

import com.yolger.guardia.TemplateMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class AldeanoGuardiaEntity extends PathfinderMob implements RangedAttackMob {
	private final SimpleContainer mochila = new SimpleContainer(27);
	private UUID duenoUUID = null;
	private String nombreDueno = "";
	private String nombrePropio = "Guardia";
	private String rangoMilitar = "SOLDADO";
	private int numeroGuardia = 1;
	private int nivel = 1;
	private int experiencia = 0;
	private boolean premioNivel30Entregado = false;

	private boolean quieto = false;
	private boolean enPatrulla = false;
	private String modoTrabajo = null;
	private String filtroRecurso = null;
	private int metaCantidad = 0;
	private int cantidadRecolectada = 0;

	private int monstruosAbatidos = 0;
	private int bloquesMinadosTotal = 0;
	private int cooldownAlertaCreeper = 0;
	private int cooldownAlertaEquipo = 0;
	private int tickCombateTactico = 0;
	private boolean avisoNocheHecho = false;
	private boolean avisoSinPanHecho = false;

	private RangedAttackGoal metaDistancia;
	private MeleeAttackGoal metaCuerpoACuerpo;
	private boolean usandoDistancia = false;

	public AldeanoGuardiaEntity(EntityType<? extends PathfinderMob> type, Level level) {
		super(type, level);
		this.setCanPickUpLoot(true);
		if (this.getNavigation() instanceof GroundPathNavigation nav) {
			nav.setCanOpenDoors(true);
		}
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
			.add(Attributes.MAX_HEALTH, 20.0D)
			.add(Attributes.MOVEMENT_SPEED, 0.34D)
			.add(Attributes.ATTACK_DAMAGE, 4.0D)
			.add(Attributes.FOLLOW_RANGE, 40.0D)
			.add(Attributes.ARMOR, 2.0D);
	}

	@Override
	protected void registerGoals() {
		this.metaCuerpoACuerpo = new MeleeAttackGoal(this, 1.25D, true);
		this.metaDistancia = new RangedAttackGoal(this, 1.15D, 25, 18.0F);

		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new OpenDoorGoal(this, true));
		this.goalSelector.addGoal(2, new GuardiaMetas.ComerPanTacticoGoal(this));
		this.goalSelector.addGoal(3, this.metaCuerpoACuerpo);
		this.goalSelector.addGoal(4, new GuardiaMetas.TrabajarGoal(this));
		this.goalSelector.addGoal(5, new GuardiaMetas.PatrullarZonaGoal(this));
		this.goalSelector.addGoal(6, new GuardiaMetas.RelevoCompaneroGoal(this));
		this.goalSelector.addGoal(7, new GuardiaMetas.SeguirDuenoGoal(this));
		this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8.0F));
		this.goalSelector.addGoal(9, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this, AldeanoGuardiaEntity.class).setAlertOthers());
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Monster.class, 10, true, false,
			(target, serverLevel) -> !(target instanceof Creeper) || this.distanceToSqr(target) > 16.0D));
	}

	@Override
	public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, net.minecraft.world.DifficultyInstance difficulty, EntitySpawnReason reason, @Nullable SpawnGroupData spawnData) {
		SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnData);
		if (!level.isClientSide() && this.duenoUUID == null) {
			Player cercano = level.getNearestPlayer(this, 24.0D);
			if (cercano instanceof ServerPlayer sp) {
				TemplateMod.configurarNuevoGuardia(this, sp);
			} else {
				this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STONE_SWORD));
				actualizarNombreVisible();
			}
		}
		return data;
	}

	public void inicializarGuardia(ServerPlayer dueno, String rango, int numero, String nombreElegido) {
		this.duenoUUID = dueno.getUUID();
		this.nombreDueno = dueno.getName().getString();
		this.rangoMilitar = rango;
		this.numeroGuardia = numero;
		this.nombrePropio = nombreElegido;

		if ("CAPITAN".equals(rango)) {
			this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
			this.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
			this.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
			this.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
			this.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
		} else {
			this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STONE_SWORD));
		}
		this.guardarEnMochila(new ItemStack(Items.BREAD, 8));
		GuardiaSistemas.aplicarEstadisticasPorNivel(this);
		this.setHealth(this.getMaxHealth());
		actualizarNombreVisible();
	}

	@Override
	public void aiStep() {
		super.aiStep();
		if (this.level() == null || this.level().isClientSide()) return;

		actualizarModoArma();

		if (this.tickCount % 20 == 0) {
			actualizarNombreVisible();
		}

		if (this.tickCount % 40 == 0) {
			GuardiaSistemas.revisarAlertasTacticas(this);
			GuardiaSistemas.aplicarRecompensaNivel30(this);
			revisarAmbienteYComida();
		}

		LivingEntity objetivo = this.getTarget();
		if (objetivo != null && objetivo.isAlive()) {
			if (this.esAliado(objetivo)) {
				this.setTarget(null);
				return;
			}
			ejecutarTacticaCombate(objetivo);
		}
	}

	private void ejecutarTacticaCombate(LivingEntity objetivo) {
		this.tickCombateTactico++;
		double distSq = this.distanceToSqr(objetivo);

		if (objetivo instanceof Creeper creeper && creeper.getSwellDir() > 0 && distSq < 25.0D) {
			double dx = this.getX() - creeper.getX();
			double dz = this.getZ() - creeper.getZ();
			this.getNavigation().moveTo(this.getX() + dx * 1.5D, this.getY(), this.getZ() + dz * 1.5D, 1.35D);
			return;
		}

		if (this.usandoDistancia && distSq < 25.0D) {
			double dx = this.getX() - objetivo.getX();
			double dz = this.getZ() - objetivo.getZ();
			this.getNavigation().moveTo(this.getX() + dx, this.getY(), this.getZ() + dz, 1.2D);
		} else if (!this.usandoDistancia && distSq < 12.0D && this.onGround() && this.tickCombateTactico % 28 == 0) {
			this.jumpFromGround();
		}
	}

	private void actualizarModoArma() {
		ItemStack mano = this.getMainHandItem();
		boolean tieneArcoOBallesta = mano.getItem() instanceof BowItem || mano.getItem() instanceof CrossbowItem;
		if (tieneArcoOBallesta && !this.usandoDistancia) {
			this.goalSelector.removeGoal(this.metaCuerpoACuerpo);
			this.goalSelector.addGoal(3, this.metaDistancia);
			this.usandoDistancia = true;
		} else if (!tieneArcoOBallesta && this.usandoDistancia) {
			this.goalSelector.removeGoal(this.metaDistancia);
			this.goalSelector.addGoal(3, this.metaCuerpoACuerpo);
			this.usandoDistancia = false;
		}
	}

	private void revisarAmbienteYComida() {
		Player dueno = obtenerDueno();
		if (dueno == null || dueno.level() != this.level()) return;

		if ("CAPITAN".equals(this.rangoMilitar) && this.level().isDarkOutside() && !this.avisoNocheHecho) {
			this.avisoNocheHecho = true;
			dueno.displayClientMessage(Component.literal("§6[" + getNombreCorto() + "]: Cae la noche, " + dueno.getName().getString() + ". Mantendremos las armas listas."), false);
		} else if (!this.level().isDarkOutside()) {
			this.avisoNocheHecho = false;
		}

		int panes = contarItemEnMochila(Items.BREAD);
		if (panes == 0 && !this.avisoSinPanHecho) {
			this.avisoSinPanHecho = true;
			dueno.displayClientMessage(Component.literal("§e[" + getNombreCorto() + "]: Jefe, me quedé sin pan en la mochila."), false);
		} else if (panes > 0) {
			this.avisoSinPanHecho = false;
		}
	}

	@Override
	public InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (this.level().isClientSide()) return InteractionResult.SUCCESS;

		if (this.duenoUUID == null && player instanceof ServerPlayer sp) {
			TemplateMod.configurarNuevoGuardia(this, sp);
			sp.displayClientMessage(Component.literal("§a[Guardia] ¡" + getNombreCorto() + " ahora está bajo tu mando!"), false);
			return InteractionResult.CONSUME;
		}

		if (this.duenoUUID != null && !this.duenoUUID.equals(player.getUUID())) {
			player.displayClientMessage(Component.literal("§cEste guardia solo obedece a " + this.nombreDueno + "."), true);
			return InteractionResult.FAIL;
		}

		ItemStack stack = player.getItemInHand(hand);
		if (!stack.isEmpty() && player.isShiftKeyDown()) {
			if (equiparItemDesdeJugador(player, hand, stack)) {
				return InteractionResult.CONSUME;
			}
		}

		if (stack.is(Items.BREAD) && this.getHealth() < this.getMaxHealth()) {
			this.heal(6.0F);
			if (!player.getAbilities().instabuild) stack.shrink(1);
			this.level().playSound(null, this.blockPosition(), SoundEvents.GENERIC_EAT.value(), SoundSource.NEUTRAL, 1.0F, 1.0F);
			return InteractionResult.CONSUME;
		}

		player.openMenu(new SimpleMenuProvider(
			(syncId, inv, p) -> ChestMenu.threeRows(syncId, inv, this.mochila),
			Component.literal("Mochila de " + getNombreCorto())
		));
		return InteractionResult.CONSUME;
	}

	private boolean equiparItemDesdeJugador(Player player, InteractionHand hand, ItemStack stack) {
		EquipmentSlot slot = this.getEquipmentSlotForItem(stack);
		if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR) {
			ItemStack anterior = this.getItemBySlot(slot);
			this.setItemSlot(slot, stack.copyWithCount(1));
			if (!player.getAbilities().instabuild) stack.shrink(1);
			if (!anterior.isEmpty()) this.guardarEnMochila(anterior);
			return true;
		}
		if (stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES) || stack.is(ItemTags.PICKAXES) || stack.getItem() instanceof ProjectileWeaponItem) {
			ItemStack anterior = this.getMainHandItem();
			if (GuardiaSistemas.esEspadaLegendaria(anterior)) {
				player.displayClientMessage(Component.literal("§cLa Espada Legendaria del Capitán está vinculada a él."), true);
				return true;
			}
			this.setItemSlot(EquipmentSlot.MAINHAND, stack.copyWithCount(1));
			if (!player.getAbilities().instabuild) stack.shrink(1);
			if (!anterior.isEmpty()) this.guardarEnMochila(anterior);
			return true;
		}
		return false;
	}

	@Override
	public void performRangedAttack(LivingEntity target, float pullProgress) {
		ItemStack arma = this.getMainHandItem();
		ItemStack municion = this.getProjectile(arma);
		if (municion.isEmpty()) municion = new ItemStack(Items.ARROW);

		AbstractArrow flecha = ProjectileUtil.getMobArrow(this, municion, pullProgress, arma);
		double dx = target.getX() - this.getX();
		double dy = target.getY(0.3333D) - flecha.getY();
		double dz = target.getZ() - this.getZ();
		double horiz = Math.sqrt(dx * dx + dz * dz);
		flecha.shoot(dx, dy + horiz * 0.2D, dz, 1.6F, (float)(14 - this.level().getDifficulty().getId() * 4));
		this.playSound(SoundEvents.SKELETON_SHOOT, 1.0F, 1.0F / (this.getRandom().nextFloat() * 0.4F + 0.8F));
		this.level().addFreshEntity(flecha);
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		boolean golpeo = super.doHurtTarget(level, target);
		if (golpeo && target instanceof LivingEntity vivo) {
			GuardiaSistemas.ejecutarGolpeAreaNivel20(this, vivo);
			this.ganarExperiencia(6);
		}
		return golpeo;
	}

	@Override
	public boolean killedEntity(ServerLevel level, LivingEntity victim, DamageSource source) {
		boolean res = super.killedEntity(level, victim, source);
		this.monstruosAbatidos++;
		this.ganarExperiencia(18);
		if (victim instanceof Creeper && this.level() instanceof ServerLevel sl) {
			felicitarCompaneroCercano(sl, "¡Buen trabajo abatiendo ese Creeper, " + this.nombrePropio + "!");
		}
		return res;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (source.getEntity() instanceof LivingEntity atacante && this.esAliado(atacante)) {
			return false;
		}
		return super.hurtServer(level, source, amount);
	}

	@Override
	public void die(DamageSource source) {
		if (this.level() instanceof ServerLevel sl) {
			for (int i = 0; i < this.mochila.getContainerSize(); i++) {
				ItemStack st = this.mochila.getItem(i);
				if (!st.isEmpty()) {
					this.spawnAtLocation(sl, st);
					this.mochila.setItem(i, ItemStack.EMPTY);
				}
			}
			GuardiaSistemas.onGuardiaMuere(sl, this);
		}
		super.die(source);
	}
	public void procesarMensajeJugador(ServerPlayer sender, String raw, String limpio) {
		if (!this.isAlive() || this.duenoUUID == null || !this.duenoUUID.equals(sender.getUUID())) return;

		String nombreNorm = TemplateMod.normalizarTexto(this.nombrePropio);
		String rangoNorm = TemplateMod.normalizarTexto(this.rangoMilitar);
		boolean mencionaNombre = limpio.contains(nombreNorm);
		boolean mencionaRango = limpio.contains(rangoNorm) && !("soldado".equals(rangoNorm) && limpio.contains("subgeneral"));
		boolean esGeneralGlobal = !mencionaNombre && !mencionaRango;

		if (!mencionaNombre && !mencionaRango && !(esGeneralGlobal && "CAPITAN".equals(this.rangoMilitar))) {
			if (esOrdenDeAccion(limpio) && esOrdenParaTodos(limpio)) {
				ejecutarOrdenDeAccion(sender, limpio);
			}
			return;
		}

		Runnable respaldoOffline = () -> {
			if (esOrdenDeAccion(limpio)) {
				ejecutarOrdenDeAccion(sender, limpio);
				return;
			}
			String[] partes = limpio.split("\\b(y|tambien|ademas)\\b|\\?");
			StringBuilder respuestaTotal = new StringBuilder();
			for (String parte : partes) {
				String frag = parte.trim();
				if (frag.isEmpty()) continue;
				String resp = responderFragmento(sender, frag);
				if (!resp.isEmpty()) {
					if (respuestaTotal.length() > 0) respuestaTotal.append(" ");
					respuestaTotal.append(resp);
				}
			}
			if (respuestaTotal.length() == 0) {
				respuestaTotal.append(responderFragmento(sender, limpio));
			}
			if (respuestaTotal.length() > 0) {
				sender.displayClientMessage(Component.literal("§b[" + getNombreCorto() + "]: §f" + respuestaTotal), false);
			}
		};

		if (GuardiaIA.tieneIAExternaActiva()) {
			String contextoVivo = construirContextoVivo(sender);
			GuardiaIA.responderConIAAsync(this, sender, raw, contextoVivo, respaldoOffline);
		} else {
			respaldoOffline.run();
		}
	}

	private String construirContextoVivo(ServerPlayer sender) {
		int hp = (int) Math.ceil(this.getHealth());
		int max = (int) Math.ceil(this.getMaxHealth());
		int dist = (int) Math.sqrt(this.distanceToSqr(sender));
		String arma = this.getMainHandItem().isEmpty() ? "manos vacias" : this.getMainHandItem().getHoverName().getString();
		int panes = contarItemEnMochila(Items.BREAD);
		String tarea = this.modoTrabajo != null ? this.modoTrabajo : (this.enPatrulla ? "patrullando" : (this.quieto ? "quieto" : "escoltando"));
		return "Rango=" + this.rangoMilitar + ", Nivel=" + this.nivel + ", Vida=" + hp + "/" + max
			+ ", DistanciaAlJefe=" + dist + "m, Pos=X:" + this.getBlockX() + " Y:" + this.getBlockY() + " Z:" + this.getBlockZ()
			+ ", Arma=" + arma + ", Panes=" + panes + ", Tarea=" + tarea
			+ ", MonstruosAbatidos=" + this.monstruosAbatidos + ", BloquesMinados=" + this.bloquesMinadosTotal;
	}

	public void aplicarAccionDesdeIA(ServerPlayer sender, String accion) {
		if (accion == null || accion.isBlank()) return;
		this.getNavigation().stop();
		this.setTarget(null);

		if (accion.equals("VEN")) {
			this.quieto = false;
			this.enPatrulla = false;
			this.modoTrabajo = null;
			teletransportarCercaDe(sender);
		} else if (accion.equals("SEGUIR")) {
			this.quieto = false;
			this.enPatrulla = false;
			this.modoTrabajo = null;
		} else if (accion.equals("PARAR")) {
			this.quieto = true;
			this.enPatrulla = false;
			this.modoTrabajo = null;
		} else if (accion.equals("PATRULLAR")) {
			this.quieto = false;
			this.enPatrulla = true;
			this.modoTrabajo = null;
		} else if (accion.equals("FORMAR")) {
			this.quieto = true;
			this.enPatrulla = false;
			this.modoTrabajo = null;
			colocarEnFormacionMilitar(sender);
		} else if (accion.startsWith("MINAR_")) {
			String[] p = accion.split("_");
			this.quieto = false;
			this.enPatrulla = false;
			this.modoTrabajo = "MINAR";
			this.cantidadRecolectada = 0;
			this.filtroRecurso = (p.length >= 2 && !p[1].equals("TODO")) ? p[1] : null;
			this.metaCantidad = (p.length >= 3) ? parsearEnteroSeguro(p[2]) : 0;
		} else if (accion.startsWith("TALAR_")) {
			String[] p = accion.split("_");
			this.quieto = false;
			this.enPatrulla = false;
			this.modoTrabajo = "TALAR";
			this.cantidadRecolectada = 0;
			this.filtroRecurso = null;
			this.metaCantidad = (p.length >= 2) ? parsearEnteroSeguro(p[1]) : 0;
		}
	}

	private int parsearEnteroSeguro(String s) {
		try {
			int v = Integer.parseInt(s);
			return (v > 0 && v <= 512) ? v : 0;
		} catch (Exception e) {
			return 0;
		}
	}

	private boolean esOrdenDeAccion(String limpio) {
		return limpio.contains("ven") || limpio.contains("sigueme") || limpio.contains("para")
			|| limpio.contains("quieto") || limpio.contains("formacion") || limpio.contains("patrulla")
			|| limpio.contains("mina") || limpio.contains("tala") || limpio.contains("ataca");
	}

	private boolean esOrdenParaTodos(String limpio) {
		return limpio.equals("ven") || limpio.equals("vengan") || limpio.equals("sigueme") || limpio.equals("siganme")
			|| limpio.equals("para") || limpio.equals("paren") || limpio.equals("quietos")
			|| limpio.contains("formacion") || limpio.contains("patrulla")
			|| limpio.startsWith("mina") || limpio.startsWith("tala") || limpio.startsWith("ataca");
	}

	private void ejecutarOrdenDeAccion(ServerPlayer sender, String limpio) {
		this.getNavigation().stop();
		this.setTarget(null);

		if (limpio.contains("ven") || limpio.contains("vengan")) {
			this.quieto = false;
			this.enPatrulla = false;
			this.modoTrabajo = null;
			teletransportarCercaDe(sender);
			sender.displayClientMessage(Component.literal("§a[" + getNombreCorto() + "]: ¡En posición junto a ti, jefe!"), false);
			return;
		}

		if (limpio.contains("sigueme") || limpio.contains("siganme")) {
			this.quieto = false;
			this.enPatrulla = false;
			this.modoTrabajo = null;
			sender.displayClientMessage(Component.literal("§a[" + getNombreCorto() + "]: Cubriendo tus espaldas."), false);
			return;
		}

		if (limpio.contains("para") || limpio.contains("paren") || limpio.contains("quieto")) {
			this.quieto = true;
			this.enPatrulla = false;
			this.modoTrabajo = null;
			sender.displayClientMessage(Component.literal("§e[" + getNombreCorto() + "]: Manteniendo posición firme."), false);
			return;
		}

		if (limpio.contains("patrulla")) {
			this.quieto = false;
			this.enPatrulla = true;
			this.modoTrabajo = null;
			sender.displayClientMessage(Component.literal("§a[" + getNombreCorto() + "]: Iniciando ronda de patrulla en el perímetro."), false);
			return;
		}

		if (limpio.contains("formacion")) {
			this.quieto = true;
			this.enPatrulla = false;
			this.modoTrabajo = null;
			colocarEnFormacionMilitar(sender);
			return;
		}

		if (limpio.contains("mina")) {
			this.quieto = false;
			this.enPatrulla = false;
			this.modoTrabajo = "MINAR";
			this.cantidadRecolectada = 0;
			this.metaCantidad = extraerNumeroDeTexto(limpio);
			this.filtroRecurso = detectarFiltroMineral(limpio);
			String metaTxt = this.metaCantidad > 0 ? (" (meta: " + this.metaCantidad + ")") : "";
			sender.displayClientMessage(Component.literal("§a[" + getNombreCorto() + "]: Excavando en busca de minerales" + metaTxt + "."), false);
			return;
		}

		if (limpio.contains("tala")) {
			this.quieto = false;
			this.enPatrulla = false;
			this.modoTrabajo = "TALAR";
			this.cantidadRecolectada = 0;
			this.metaCantidad = extraerNumeroDeTexto(limpio);
			this.filtroRecurso = null;
			String metaTxt = this.metaCantidad > 0 ? (" (meta: " + this.metaCantidad + " troncos)") : "";
			sender.displayClientMessage(Component.literal("§a[" + getNombreCorto() + "]: Talando madera" + metaTxt + "."), false);
			return;
		}

		if (limpio.contains("ataca")) {
			String[] tokens = limpio.split("\\s+");
			String objetivoNombre = tokens[tokens.length - 1];
			if (this.level() instanceof ServerLevel sl) {
				for (ServerPlayer p : sl.players()) {
					if (p != sender && TemplateMod.normalizarTexto(p.getName().getString()).equals(objetivoNombre)) {
						this.quieto = false;
						this.enPatrulla = false;
						this.modoTrabajo = null;
						this.setTarget(p);
						sender.displayClientMessage(Component.literal("§c[" + getNombreCorto() + "]: ¡Cargando contra " + p.getName().getString() + "!"), false);
						return;
					}
				}
			}
		}
	}

	private void colocarEnFormacionMilitar(ServerPlayer sender) {
		List<AldeanoGuardiaEntity> escuadron = TemplateMod.obtenerGuardiasDeDueno(sender);
		int idx = 0;
		for (int i = 0; i < escuadron.size(); i++) {
			if (escuadron.get(i) == this) {
				idx = i;
				break;
			}
		}
		int fila = idx / 5;
		int col = (idx % 5) - 2;
		double yawRad = Math.toRadians(sender.getYRot());
		double frenteX = -Math.sin(yawRad);
		double frenteZ = Math.cos(yawRad);
		double ladoX = Math.cos(yawRad);
		double ladoZ = Math.sin(yawRad);

		double destX = sender.getX() + frenteX * (3.0D + fila * 2.0D) + ladoX * (col * 1.8D);
		double destZ = sender.getZ() + frenteZ * (3.0D + fila * 2.0D) + ladoZ * (col * 1.8D);
		this.teleportTo(destX, sender.getY(), destZ);
		this.setYRot(sender.getYRot() + 180.0F);
		if ("CAPITAN".equals(this.rangoMilitar)) {
			sender.displayClientMessage(Component.literal("§6[" + getNombreCorto() + "]: ¡Escuadrón en formación firme!"), false);
		}
	}

	private String responderFragmento(ServerPlayer sender, String frag) {
		if (frag.contains("donde queda") || frag.contains("donde hay") || frag.contains("donde esta el portal")
			|| frag.contains("aldea") || frag.contains("fortaleza") || frag.contains("mansion")
			|| frag.contains("monumento") || frag.contains("mina abandonada") || frag.contains("barco") || frag.contains("ruina")) {
			return buscarEstructuraCercana(frag);
		}

		if (frag.contains("donde estas") || frag.contains("ubicacion") || frag.contains("coordenadas")) {
			int dist = (int) Math.sqrt(this.distanceToSqr(sender));
			return "Estoy a " + dist + " bloques de ti en X:" + this.getBlockX() + " Y:" + this.getBlockY() + " Z:" + this.getBlockZ() + ".";
		}

		if (frag.contains("como estas") || frag.contains("vida") || frag.contains("salud") || frag.contains("reporte")) {
			int hp = (int) Math.ceil(this.getHealth());
			int max = (int) Math.ceil(this.getMaxHealth());
			return "Estoy al " + hp + "/" + max + " HP (Nivel " + this.nivel + ", " + this.rangoMilitar + ").";
		}

		if (frag.contains("que haces") || frag.contains("trabajo") || frag.contains("cuanto llevas")) {
			if (this.modoTrabajo != null) {
				String metaTxt = this.metaCantidad > 0 ? (" (" + this.cantidadRecolectada + "/" + this.metaCantidad + ")") : (" (" + this.cantidadRecolectada + " recolectados)");
				return "Estoy en tarea de " + this.modoTrabajo + metaTxt + ".";
			}
			if (this.enPatrulla) return "Estoy patrullando el perímetro.";
			if (this.quieto) return "Estoy manteniendo posición firme.";
			return "Estoy escoltándote y atento a cualquier amenaza.";
		}

		if (frag.contains("que tienes") || frag.contains("que llevas") || frag.contains("inventario") || frag.contains("pan") || frag.contains("arma")) {
			String arma = this.getMainHandItem().isEmpty() ? "las manos vacías" : this.getMainHandItem().getHoverName().getString();
			int panes = contarItemEnMochila(Items.BREAD);
			return "Llevo " + arma + " y tengo " + panes + " panes en la mochila.";
		}

		if (frag.contains("que has hecho") || frag.contains("historia") || frag.contains("hazañas")) {
			return "He abatido " + this.monstruosAbatidos + " monstruos y extraído " + this.bloquesMinadosTotal + " bloques de recursos bajo tu mando.";
		}

		if (frag.contains("hay peligro") || frag.contains("enemigos") || frag.contains("monstruos")) {
			List<Monster> cerca = this.level().getEntitiesOfClass(Monster.class, this.getBoundingBox().inflate(24.0D), Monster::isAlive);
			if (cerca.isEmpty()) return "Perímetro despejado, no detecto monstruos cerca.";
			return "¡Alerta! Detecto " + cerca.size() + " enemigos rondando cerca de mi posición.";
		}

		if (frag.contains("hola") || frag.contains("buenos dias") || frag.contains("buenas tardes")) {
			return "¡Saludos, " + sender.getName().getString() + "! Listo para recibir órdenes.";
		}

		if (frag.contains("gracias") || frag.contains("buen trabajo")) {
			return "¡Es un honor servir en tu escuadrón, jefe!";
		}

		if (frag.contains("quien eres")) {
			return "Soy " + getNombreCorto() + ", Nivel " + this.nivel + " de tu guardia personal.";
		}

		return "A la orden, " + sender.getName().getString() + ". Estoy atento a tus indicaciones.";
	}

	private String buscarEstructuraCercana(String frag) {
		if (!(this.level() instanceof ServerLevel serverLevel)) return "No puedo consultar el mapa ahora mismo.";

		TagKey<Structure> tag = null;
		String nombreEstructura = "";
		if (frag.contains("aldea")) {
			tag = StructureTags.VILLAGE;
			nombreEstructura = "Aldea";
		} else if (frag.contains("fortaleza") || frag.contains("portal")) {
			tag = StructureTags.EYE_OF_ENDER_LOCATED;
			nombreEstructura = "Fortaleza del End";
		} else if (frag.contains("mansion")) {
			tag = StructureTags.ON_WOODLAND_EXPLORER_MAPS;
			nombreEstructura = "Mansión del Bosque";
		} else if (frag.contains("monumento") || frag.contains("templo marino")) {
			tag = StructureTags.ON_OCEAN_EXPLORER_MAPS;
			nombreEstructura = "Monumento Oceánico";
		} else if (frag.contains("mina abandonada")) {
			tag = StructureTags.MINESHAFT;
			nombreEstructura = "Mina Abandonada";
		} else if (frag.contains("barco")) {
			tag = StructureTags.SHIPWRECK;
			nombreEstructura = "Barco Hundido";
		} else if (frag.contains("ruina")) {
			tag = StructureTags.RUINED_PORTAL;
			nombreEstructura = "Portal en Ruinas";
		}

		if (tag == null) {
			return "No tengo registros ni sé dónde queda esa estructura por esta zona.";
		}

		Optional<HolderSet.Named<Structure>> optSet = serverLevel.registryAccess().lookupOrThrow(Registries.STRUCTURE).get(tag);
		if (optSet.isEmpty()) {
			return "No tengo datos de " + nombreEstructura + " en esta dimensión.";
		}

		var hallado = serverLevel.getChunkSource().getGenerator().findNearestMapStructure(
			serverLevel,
			optSet.get(),
			this.blockPosition(),
			100,
			false
		);

		if (hallado == null) {
			return "He revisado la zona y no sé dónde queda ninguna " + nombreEstructura + " cercana.";
		}

		BlockPos pos = hallado.getFirst();
		int dx = pos.getX() - this.getBlockX();
		int dz = pos.getZ() - this.getBlockZ();
		int dist = (int) Math.sqrt(dx * dx + dz * dz);
		String dir = Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? "Este" : "Oeste") : (dz > 0 ? "Sur" : "Norte");
		return "Localicé una " + nombreEstructura + " a " + dist + " bloques hacia el " + dir + " (X:" + pos.getX() + ", Z:" + pos.getZ() + ").";
	}

	private int extraerNumeroDeTexto(String texto) {
		for (String token : texto.split("\\s+")) {
			try {
				int val = Integer.parseInt(token);
				if (val > 0 && val <= 512) return val;
			} catch (NumberFormatException ignored) {}
		}
		return 0;
	}

	private String detectarFiltroMineral(String texto) {
		if (texto.contains("diamante")) return "DIAMANTE";
		if (texto.contains("hierro")) return "HIERRO";
		if (texto.contains("oro")) return "ORO";
		if (texto.contains("carbon")) return "CARBON";
		if (texto.contains("piedra") || texto.contains("roca")) return "PIEDRA";
		return null;
	}

	public void acudirALlamadaCuerno(Player player) {
		this.quieto = false;
		this.enPatrulla = false;
		this.modoTrabajo = null;
		this.setTarget(null);
		teletransportarCercaDe(player);
	}

	public void teletransportarCercaDe(Player player) {
		double offsetX = (this.getRandom().nextDouble() - 0.5D) * 3.0D;
		double offsetZ = (this.getRandom().nextDouble() - 0.5D) * 3.0D;
		this.teleportTo(player.getX() + offsetX, player.getY(), player.getZ() + offsetZ);
	}

	public void ganarExperiencia(int puntos) {
		if (this.nivel >= 30) return;
		this.experiencia += puntos;
		int necesaria = 30 + (this.nivel * 12);
		while (this.experiencia >= necesaria && this.nivel < 30) {
			this.experiencia -= necesaria;
			this.nivel++;
			GuardiaSistemas.aplicarEstadisticasPorNivel(this);
			this.heal(this.getMaxHealth());
			necesaria = 30 + (this.nivel * 12);
			if (this.level() instanceof ServerLevel sl && this.nivel % 5 == 0) {
				felicitarCompaneroCercano(sl, "¡Felicidades por alcanzar el Nivel " + this.nivel + ", " + this.nombrePropio + "!");
			}
		}
	}

	private void felicitarCompaneroCercano(ServerLevel sl, String mensaje) {
		Player dueno = obtenerDueno();
		if (dueno == null) return;
		List<AldeanoGuardiaEntity> cercanos = sl.getEntitiesOfClass(
			AldeanoGuardiaEntity.class,
			this.getBoundingBox().inflate(14.0D),
			g -> g != this && g.isAlive() && this.esAliado(g)
		);
		if (!cercanos.isEmpty()) {
			AldeanoGuardiaEntity companero = cercanos.get(0);
			dueno.displayClientMessage(Component.literal("§7[" + companero.getNombreCorto() + "]: " + mensaje), false);
		}
	}

	public boolean esAliado(LivingEntity entidad) {
		if (entidad == this) return true;
		if (this.duenoUUID != null && entidad instanceof Player p && p.getUUID().equals(this.duenoUUID)) return true;
		if (entidad instanceof AldeanoGuardiaEntity otro) {
			return this.duenoUUID != null && this.duenoUUID.equals(otro.duenoUUID);
		}
		if (entidad instanceof Horse caballo && caballo.getControllingPassenger() instanceof LivingEntity jinete) {
			return esAliado(jinete);
		}
		return false;
	}

	public ItemStack guardarEnMochila(ItemStack stack) {
		if (stack.isEmpty()) return ItemStack.EMPTY;
		return this.mochila.addItem(stack);
	}

	public boolean consumirItemDeMochila(Item item, int cantidad) {
		if (contarItemEnMochila(item) < cantidad) return false;
		int porQuitar = cantidad;
		for (int i = 0; i < this.mochila.getContainerSize() && porQuitar > 0; i++) {
			ItemStack st = this.mochila.getItem(i);
			if (st.is(item)) {
				int quitar = Math.min(porQuitar, st.getCount());
				st.shrink(quitar);
				porQuitar -= quitar;
			}
		}
		return true;
	}

	public int contarItemEnMochila(Item item) {
		int total = 0;
		for (int i = 0; i < this.mochila.getContainerSize(); i++) {
			ItemStack st = this.mochila.getItem(i);
			if (st.is(item)) total += st.getCount();
		}
		return total;
	}

	public boolean consumirMaterialConstruccion() {
		Item[] materiales = {Items.COBBLESTONE, Items.COBBLED_DEEPSLATE, Items.DIRT, Items.NETHERRACK, Items.OAK_PLANKS};
		for (Item m : materiales) {
			if (consumirItemDeMochila(m, 1)) return true;
		}
		return false;
	}

	public void equiparHerramientaParaBloque(BlockState estado) {
		TagKey<Item> tagBuscado = estado.is(BlockTags.LOGS) ? ItemTags.AXES : ItemTags.PICKAXES;
		if (this.getMainHandItem().is(tagBuscado)) return;
		if (GuardiaSistemas.esEspadaLegendaria(this.getMainHandItem())) return;

		for (int i = 0; i < this.mochila.getContainerSize(); i++) {
			ItemStack st = this.mochila.getItem(i);
			if (st.is(tagBuscado)) {
				ItemStack anterior = this.getMainHandItem();
				this.setItemSlot(EquipmentSlot.MAINHAND, st.copy());
				this.mochila.setItem(i, anterior);
				return;
			}
		}
	}

	public void registrarBloqueRecolectado(int cantidad) {
		this.bloquesMinadosTotal += cantidad;
		this.cantidadRecolectada += cantidad;
		if (this.metaCantidad > 0 && this.cantidadRecolectada >= this.metaCantidad) {
			Player dueno = obtenerDueno();
			if (dueno != null) {
				dueno.displayClientMessage(Component.literal("§a[" + getNombreCorto() + "]: ¡Meta completada (" + this.cantidadRecolectada + "/" + this.metaCantidad + ")!"), false);
			}
			this.modoTrabajo = null;
			this.metaCantidad = 0;
		}
	}

	public void actualizarNombreVisible() {
		int hp = (int) Math.ceil(this.getHealth());
		int max = (int) Math.ceil(this.getMaxHealth());
		String tituloRango = switch (this.rangoMilitar) {
			case "CAPITAN" -> "§6Capitán";
			case "GENERAL" -> "§eGeneral";
			case "SUBGENERAL" -> "§bSubgeneral";
			default -> "§fSoldado";
		};
		this.setCustomName(Component.literal(tituloRango + " " + this.nombrePropio + " §7[Nv." + this.nivel + "] §c❤" + hp + "/" + max));
		this.setCustomNameVisible(true);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		super.addAdditionalSaveData(out);
		if (this.duenoUUID != null) out.putString("DuenoUUID", this.duenoUUID.toString());
		out.putString("NombreDueno", this.nombreDueno);
		out.putString("NombrePropio", this.nombrePropio);
		out.putString("RangoMilitar", this.rangoMilitar);
		out.putInt("NumeroGuardia", this.numeroGuardia);
		out.putInt("NivelGuardia", this.nivel);
		out.putInt("ExpGuardia", this.experiencia);
		out.putBoolean("PremioNv30", this.premioNivel30Entregado);
		out.putBoolean("Quieto", this.quieto);
		out.putBoolean("EnPatrulla", this.enPatrulla);
		out.putInt("MonstruosAbatidos", this.monstruosAbatidos);
		out.putInt("BloquesMinados", this.bloquesMinadosTotal);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		super.readAdditionalSaveData(in);
		String uuidStr = in.getStringOr("DuenoUUID", "");
		if (!uuidStr.isEmpty()) {
			try { this.duenoUUID = UUID.fromString(uuidStr); } catch (Exception ignored) {}
		}
		this.nombreDueno = in.getStringOr("NombreDueno", "");
		this.nombrePropio = in.getStringOr("NombrePropio", "Guardia");
		this.rangoMilitar = in.getStringOr("RangoMilitar", "SOLDADO");
		this.numeroGuardia = in.getIntOr("NumeroGuardia", 1);
		this.nivel = in.getIntOr("NivelGuardia", 1);
		this.experiencia = in.getIntOr("ExpGuardia", 0);
		this.premioNivel30Entregado = in.getBooleanOr("PremioNv30", false);
		this.quieto = in.getBooleanOr("Quieto", false);
		this.enPatrulla = in.getBooleanOr("EnPatrulla", false);
		this.monstruosAbatidos = in.getIntOr("MonstruosAbatidos", 0);
		this.bloquesMinadosTotal = in.getIntOr("BloquesMinados", 0);
		GuardiaSistemas.aplicarEstadisticasPorNivel(this);
		actualizarNombreVisible();
	}

	public Player obtenerDueno() {
		if (this.duenoUUID == null || this.level() == null) return null;
		return this.level().getPlayerByUUID(this.duenoUUID);
	}

	public UUID getDuenoUUID() { return this.duenoUUID; }
	public String getNombrePropio() { return this.nombrePropio; }
	public String getRangoMilitar() { return this.rangoMilitar; }
	public void setRangoMilitar(String r) { this.rangoMilitar = r; actualizarNombreVisible(); }
	public int getNumeroGuardia() { return this.numeroGuardia; }
	public int getNivel() { return this.nivel; }
	public boolean estaQuieto() { return this.quieto; }
	public boolean estaEnPatrulla() { return this.enPatrulla; }
	public String getModoTrabajo() { return this.modoTrabajo; }
	public String getFiltroRecurso() { return this.filtroRecurso; }
	public boolean necesitaComida() { return this.getHealth() < this.getMaxHealth() * 0.65F && contarItemEnMochila(Items.BREAD) > 0; }
	public boolean yaRecibioPremioNivel30() { return this.premioNivel30Entregado; }
	public void marcarPremioNivel30() { this.premioNivel30Entregado = true; }
	public int getCooldownAlertaCreeper() { return this.cooldownAlertaCreeper; }
	public void setCooldownAlertaCreeper(int c) { this.cooldownAlertaCreeper = c; }
	public void reducirCooldownAlertaCreeper(int d) { this.cooldownAlertaCreeper = Math.max(0, this.cooldownAlertaCreeper - d); }
	public int getCooldownAlertaEquipo() { return this.cooldownAlertaEquipo; }
	public void setCooldownAlertaEquipo(int c) { this.cooldownAlertaEquipo = c; }
	public void reducirCooldownAlertaEquipo(int d) { this.cooldownAlertaEquipo = Math.max(0, this.cooldownAlertaEquipo - d); }

	public String getNombreCorto() {
		String r = switch (this.rangoMilitar) {
			case "CAPITAN" -> "Capitán";
			case "GENERAL" -> "General";
			case "SUBGENERAL" -> "Subgeneral";
			default -> "Soldado";
		};
		return r + " " + this.nombrePropio;
	}
}
