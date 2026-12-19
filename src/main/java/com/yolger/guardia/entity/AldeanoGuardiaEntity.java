package com.yolger.guardia.entity;

import com.yolger.guardia.TemplateMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.StructureTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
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
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

public class AldeanoGuardiaEntity extends PathfinderMob implements RangedAttackMob {
	private static final EntityDataAccessor<String> DATA_RANGO = SynchedEntityData.defineId(AldeanoGuardiaEntity.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<Integer> DATA_NIVEL = SynchedEntityData.defineId(AldeanoGuardiaEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_NUMERO = SynchedEntityData.defineId(AldeanoGuardiaEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<String> DATA_NOMBRE = SynchedEntityData.defineId(AldeanoGuardiaEntity.class, EntityDataSerializers.STRING);

	private final SimpleContainer mochila = new SimpleContainer(27);
	private UUID duenoUuid;
	private String nombreDueno = "";
	private int xpActual = 0;
	private int monstruosAbatidos = 0;
	private int bloquesExtraidos = 0;

	private boolean quieto = false;
	private boolean enPatrulla = false;
	private boolean enFormacion = false;
	private BlockPos posFormacion = null;
	private float yawFormacion = 0.0F;

	private String modoTrabajo = null;
	private String filtroRecurso = "";
	private int metaCantidad = -1;
	private int progresoCantidad = 0;
	private String objetivoJugadorNombre = null;

	private int cooldownAlertaCreeper = 0;
	private int cooldownAlertaEquipo = 0;
	private int cooldownAvisoComida = 0;
	private boolean avisoNocheEnviado = false;
	private boolean avisoLluviaEnviado = false;

	private RangedAttackGoal metaDistancia;
	private MeleeAttackGoal metaCuerpoACuerpo;
	private boolean usandoDistancia = false;

	public AldeanoGuardiaEntity(EntityType<? extends PathfinderMob> type, Level level) {
		super(type, level);
		this.setCanPickUpLoot(true);
		if (this.getNavigation() instanceof GroundPathNavigation nav) {
			nav.setCanOpenDoors(true);
		}
		this.actualizarEquipoCombate();
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Mob.createMobAttributes()
			.add(Attributes.MAX_HEALTH, 20.0D)
			.add(Attributes.MOVEMENT_SPEED, 0.34D)
			.add(Attributes.ATTACK_DAMAGE, 4.0D)
			.add(Attributes.FOLLOW_RANGE, 48.0D)
			.add(Attributes.ARMOR, 2.0D);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_RANGO, "SOLDADO");
		builder.define(DATA_NIVEL, 1);
		builder.define(DATA_NUMERO, 1);
		builder.define(DATA_NOMBRE, "Guardia");
	}

	@Override
	protected void registerGoals() {
		this.metaCuerpoACuerpo = new MeleeAttackGoal(this, 1.25D, true) {
			@Override
			public void tick() {
				super.tick();
				LivingEntity target = AldeanoGuardiaEntity.this.getTarget();
				if (target != null && target.isAlive()) {
					double distSq = AldeanoGuardiaEntity.this.distanceToSqr(target);
					if (target instanceof Creeper creeper && creeper.getSwellDir() > 0 && distSq < 25.0D) {
						Vec3 huida = AldeanoGuardiaEntity.this.position().subtract(target.position()).normalize();
						AldeanoGuardiaEntity.this.getNavigation().moveTo(
							AldeanoGuardiaEntity.this.getX() + huida.x * 6.0D,
							AldeanoGuardiaEntity.this.getY(),
							AldeanoGuardiaEntity.this.getZ() + huida.z * 6.0D,
							1.35D
						);
						return;
					}
					if (distSq > 4.0D && distSq < 16.0D && AldeanoGuardiaEntity.this.onGround() && AldeanoGuardiaEntity.this.random.nextInt(14) == 0) {
						AldeanoGuardiaEntity.this.jumpFromGround();
					}
				}
			}
		};
		this.metaDistancia = new RangedAttackGoal(this, 1.15D, 22, 18.0F);

		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new OpenDoorGoal(this, true));
		this.goalSelector.addGoal(2, new GuardiaMetas.ComerPanTacticoGoal(this));
		this.goalSelector.addGoal(3, this.metaCuerpoACuerpo);
		this.goalSelector.addGoal(4, new GuardiaMetas.RelevoCompaneroGoal(this));
		this.goalSelector.addGoal(5, new GuardiaMetas.TrabajarGoal(this));
		this.goalSelector.addGoal(6, new GuardiaMetas.PatrullarZonaGoal(this));
		this.goalSelector.addGoal(7, new GuardiaMetas.SeguirDuenoGoal(this));
		this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 10.0F));
		this.goalSelector.addGoal(9, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this, AldeanoGuardiaEntity.class).setAlertOthers());
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
			(target, level) -> this.objetivoJugadorNombre != null && target.getName().getString().equalsIgnoreCase(this.objetivoJugadorNombre)));
		this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, CapitanOscuroEntity.class, true));
		this.targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, SoldadoOscuroEntity.class, true));
		this.targetSelector.addGoal(5, new NearestAttackableTargetGoal<>(this, Monster.class, 10, true, false,
			(target, level) -> !(target instanceof Creeper) || this.getRangoMilitar().equals("CAPITAN")));
		this.targetSelector.addGoal(6, new NearestAttackableTargetGoal<>(this, Animal.class, 10, true, false,
			(target, level) -> "CAZAR".equals(this.modoTrabajo)));
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level().isClientSide()) {
			return;
		}

		if (this.cooldownAvisoComida > 0) {
			this.cooldownAvisoComida--;
		}

		if (this.hasCustomName()) {
			String etiqueta = this.getCustomName().getString().trim();
			if (!etiqueta.isEmpty() && !etiqueta.contains("[") && !etiqueta.equals(this.getNombrePropio())) {
				this.setNombrePropio(etiqueta);
			}
		}

		if (this.enFormacion && this.posFormacion != null && this.getTarget() == null && this.modoTrabajo == null) {
			double dist = this.distanceToSqr(Vec3.atCenterOf(this.posFormacion));
			if (dist > 1.2D) {
				this.getNavigation().moveTo(this.posFormacion.getX() + 0.5D, this.posFormacion.getY(), this.posFormacion.getZ() + 0.5D, 1.25D);
			} else {
				this.getNavigation().stop();
				this.setYRot(this.yawFormacion);
				this.yHeadRot = this.yawFormacion;
				this.yBodyRot = this.yawFormacion;
			}
		}

		if (this.tickCount % 20 == 0) {
			this.actualizarEquipoCombate();
			this.actualizarNombreVisible();
			this.vigilarAmbienteYClima();
		}

		if (this.tickCount % 40 == 0) {
			GuardiaSistemas.revisarAlertasTacticas(this);
			GuardiaSistemas.aplicarRecompensaNivel30(this);
			if (this.getHealth() < this.getMaxHealth() && this.getNivel() >= 8) {
				this.heal(0.5F);
			}
		}
	}

	private void vigilarAmbienteYClima() {
		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}
		Player dueno = this.getDueno();
		if (dueno == null || this.distanceToSqr(dueno) > 4096.0D) {
			return;
		}
		if ("CAPITAN".equals(this.getRangoMilitar())) {
			long hora = sl.getDayTime() % 24000L;
			if (hora >= 13000L && hora <= 23000L) {
				if (!this.avisoNocheEnviado) {
					this.avisoNocheEnviado = true;
					dueno.displayClientMessage(Component.literal("§6[" + this.getNombreCorto() + "]: §fCae la noche, " + dueno.getName().getString() + ". Mantendremos la guardia alta."), false);
				}
			} else {
				this.avisoNocheEnviado = false;
			}

			if (sl.isRaining()) {
				if (!this.avisoLluviaEnviado) {
					this.avisoLluviaEnviado = true;
					dueno.displayClientMessage(Component.literal("§6[" + this.getNombreCorto() + "]: §fEmpieza a llover; la visibilidad baja, seguimos alerta."), false);
				}
			} else {
				this.avisoLluviaEnviado = false;
			}
		}

		if (this.cooldownAvisoComida <= 0 && !this.tienePanEnMochila()) {
			this.cooldownAvisoComida = 2400;
			dueno.displayClientMessage(Component.literal("§e[" + this.getNombreCorto() + "]: §fJefe, me quedé sin pan en la mochila."), false);
		}
	}

	public void actualizarEquipoCombate() {
		ItemStack mano = this.getMainHandItem();
		boolean esArcoOBallesta = mano.getItem() instanceof BowItem || mano.getItem() instanceof CrossbowItem;
		if (esArcoOBallesta && !this.usandoDistancia) {
			this.goalSelector.removeGoal(this.metaCuerpoACuerpo);
			this.goalSelector.addGoal(3, this.metaDistancia);
			this.usandoDistancia = true;
		} else if (!esArcoOBallesta && this.usandoDistancia) {
			this.goalSelector.removeGoal(this.metaDistancia);
			this.goalSelector.addGoal(3, this.metaCuerpoACuerpo);
			this.usandoDistancia = false;
		}

		if (this.usandoDistancia && this.getTarget() != null && this.distanceToSqr(this.getTarget()) < 20.0D) {
			Vec3 atras = this.position().subtract(this.getTarget().position()).normalize();
			this.getNavigation().moveTo(this.getX() + atras.x * 4.0D, this.getY(), this.getZ() + atras.z * 4.0D, 1.15D);
		}
	}

	@Override
	public void performRangedAttack(LivingEntity target, float pullProgress) {
		if (!(this.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		ItemStack flechaStack = new ItemStack(Items.ARROW);
		AbstractArrow flecha = new Arrow(serverLevel, this, flechaStack, this.getMainHandItem());
		double dx = target.getX() - this.getX();
		double dy = target.getY(0.3333333333333333D) - flecha.getY();
		double dz = target.getZ() - this.getZ();
		double horiz = Math.sqrt(dx * dx + dz * dz);
		flecha.shoot(dx, dy + horiz * 0.20D, dz, 1.6F, 8.0F);
		this.playSound(SoundEvents.ARROW_SHOOT, 1.0F, 1.0F / (this.getRandom().nextFloat() * 0.4F + 0.8F));
		serverLevel.addFreshEntity(flecha);
	}

	@Override
	public InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (!this.level().isClientSide() && hand == InteractionHand.MAIN_HAND) {
			if (this.duenoUuid == null) {
				this.duenoUuid = player.getUUID();
				this.nombreDueno = player.getName().getString();
			}
			if (player.getUUID().equals(this.duenoUuid)) {
				ItemStack enMano = player.getItemInHand(hand);
				if (enMano.is(Items.BREAD) && this.getHealth() < this.getMaxHealth()) {
					this.heal(6.0F);
					if (!player.getAbilities().instabuild) {
						enMano.shrink(1);
					}
					this.playSound(SoundEvents.GENERIC_EAT.value(), 1.0F, 1.0F);
					return InteractionResult.SUCCESS;
				}
				if (player.isShiftKeyDown()) {
					this.quieto = !this.quieto;
					this.enPatrulla = false;
					this.enFormacion = false;
					if (this.quieto) {
						this.getNavigation().stop();
					}
					player.displayClientMessage(Component.literal("§e[" + this.getNombreCorto() + "]: " + (this.quieto ? "Manteniendo posición." : "Siguiéndote.")), false);
					return InteractionResult.SUCCESS;
				}
				player.openMenu(new SimpleMenuProvider(
					(id, inv, p) -> ChestMenu.threeRows(id, inv, this.mochila),
					Component.literal("Mochila de " + this.getNombreCorto())
				));
				return InteractionResult.SUCCESS;
			}
		}
		return super.mobInteract(player, hand);
	}

	@Override
	public boolean killedEntity(ServerLevel level, LivingEntity victim) {
		boolean res = super.killedEntity(level, victim);
		this.monstruosAbatidos++;
		int xpGanada = (victim instanceof CapitanOscuroEntity) ? 150 : (victim instanceof Creeper ? 35 : 18);
		this.ganarExperiencia(xpGanada);

		if (victim instanceof Creeper) {
			this.felicitarCompaneroCercano(level, "¡Buen trabajo abatiendo ese Creeper, " + this.getNombrePropio() + "!");
		}
		return res;
	}

	private void felicitarCompaneroCercano(ServerLevel level, String mensaje) {
		List<AldeanoGuardiaEntity> cercanos = level.getEntitiesOfClass(AldeanoGuardiaEntity.class, this.getBoundingBox().inflate(18.0D),
			g -> g != this && g.isAlive() && this.duenoUuid != null && this.duenoUuid.equals(g.getDuenoUuid()));
		Player dueno = this.getDueno();
		if (!cercanos.isEmpty() && dueno != null) {
			AldeanoGuardiaEntity companero = cercanos.get(this.random.nextInt(cercanos.size()));
			dueno.displayClientMessage(Component.literal("§a[" + companero.getNombreCorto() + "]: §f" + mensaje), false);
		}
	}

	public void ganarExperiencia(int cantidad) {
		this.xpActual += cantidad;
		int nivelActual = this.getNivel();
		int xpNecesaria = nivelActual * 40;
		while (this.xpActual >= xpNecesaria && nivelActual < 30) {
			this.xpActual -= xpNecesaria;
			nivelActual++;
			this.setNivel(nivelActual);
			GuardiaSistemas.aplicarEstadisticasPorNivel(this);
			this.heal(this.getMaxHealth());
			xpNecesaria = nivelActual * 40;

			if (this.level() instanceof ServerLevel sl) {
				sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, this.getX(), this.getY() + 1.5D, this.getZ(), 15, 0.5D, 0.5D, 0.5D, 0.1D);
				if (nivelActual % 5 == 0) {
					this.felicitarCompaneroCercano(sl, "¡Felicidades por alcanzar el Nivel " + nivelActual + ", " + this.getNombrePropio() + "!");
				}
			}
		}
		this.actualizarNombreVisible();
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (source.getEntity() instanceof AldeanoGuardiaEntity) {
			return false;
		}
		if (source.getEntity() instanceof Player p && this.duenoUuid != null && this.duenoUuid.equals(p.getUUID())) {
			return false;
		}
		return super.hurtServer(level, source, amount);
	}

	@Override
	public void die(DamageSource source) {
		if (this.level() instanceof ServerLevel sl) {
			for (int i = 0; i < this.mochila.getContainerSize(); i++) {
				ItemStack stack = this.mochila.getItem(i);
				if (!stack.isEmpty()) {
					this.spawnAtLocation(sl, stack);
					this.mochila.setItem(i, ItemStack.EMPTY);
				}
			}
			GuardiaSistemas.onGuardiaMuere(sl, this);
		}
		super.die(source);
	}

	public void procesarMensajeJugador(ServerPlayer player, String mensajeOriginal, String mensajeLimpio) {
		if (this.duenoUuid == null || !this.duenoUuid.equals(player.getUUID())) {
			return;
		}
		String ordenSinDestinatario = this.extraerOrdenSiEsParaMi(mensajeLimpio);
		if (ordenSinDestinatario == null) {
			return;
		}

		if (this.esOrdenDeAccion(ordenSinDestinatario)) {
			this.ejecutarOrdenAccion(player, ordenSinDestinatario);
			return;
		}

		this.responderConversacion(player, ordenSinDestinatario);
	}

	private String extraerOrdenSiEsParaMi(String texto) {
		String miNombre = normalizar(this.getNombrePropio());
		String miRango = normalizar(this.getRangoMilitar());
		String miNum = String.valueOf(this.getNumeroGuardia());

		String[] clausulas = texto.split("\b(y|tambien|ademas)\b|,");
		List<String> partesParaMi = new ArrayList<>();
		boolean mencionoOtroGuardia = false;

		for (String clausula : clausulas) {
			String c = clausula.trim();
			if (c.isEmpty()) {
				continue;
			}
			String[] tokens = c.split("\s+");
			List<String> destinatariosEnClausula = new ArrayList<>();
			int indiceInicioOrden = 0;

			for (int i = 0; i < tokens.length; i++) {
				String tok = tokens[i];
				if (tok.equals("y") || tok.equals("el") || tok.equals("la") || tok.equals("los") || tok.equals("las")) {
					indiceInicioOrden = i + 1;
					continue;
				}
				if (esNombreDeAlgunGuardia(tok) || tok.equals("capitan") || tok.equals("general") || tok.equals("subgeneral") || tok.equals("soldado") || esSoloDigitos(tok)) {
					destinatariosEnClausula.add(tok);
					indiceInicioOrden = i + 1;
				} else {
					break;
				}
			}

			if (destinatariosEnClausula.isEmpty()) {
				partesParaMi.add(c);
			} else {
				boolean soyDestinatario = destinatariosEnClausula.contains(miNombre)
					|| destinatariosEnClausula.contains(miRango)
					|| destinatariosEnClausula.contains(miNum);
				if (soyDestinatario) {
					String resto = String.join(" ", java.util.Arrays.copyOfRange(tokens, indiceInicioOrden, tokens.length)).trim();
					if (!resto.isEmpty()) {
						partesParaMi.add(resto);
					}
				} else {
					mencionoOtroGuardia = true;
				}
			}
		}

		if (!partesParaMi.isEmpty()) {
			return String.join(" y ", partesParaMi);
		}
		return mencionoOtroGuardia ? null : null;
	}

	private boolean esNombreDeAlgunGuardia(String token) {
		if (!(this.level() instanceof ServerLevel sl)) {
			return token.equals(normalizar(this.getNombrePropio()));
		}
		for (Entity e : sl.getAllEntities()) {
			if (e instanceof AldeanoGuardiaEntity g && g.isAlive()) {
				if (normalizar(g.getNombrePropio()).equals(token)) {
					return true;
				}
			}
		}
		return false;
	}

	private boolean esOrdenDeAccion(String orden) {
		return orden.startsWith("mina") || orden.startsWith("pica")
			|| orden.startsWith("tala") || orden.startsWith("corta")
			|| orden.startsWith("caza")
			|| orden.equals("ven") || orden.equals("ven aqui") || orden.equals("vengan")
			|| orden.equals("sigueme") || orden.equals("siganme")
			|| orden.equals("para") || orden.equals("quieto") || orden.equals("alto")
			|| orden.equals("patrulla") || orden.equals("vigila")
			|| orden.equals("formacion") || orden.equals("formen")
			|| orden.startsWith("ataca ") || orden.equals("deja de atacar");
	}

	private void ejecutarOrdenAccion(ServerPlayer player, String orden) {
		this.quieto = false;
		this.enPatrulla = false;
		this.enFormacion = false;
		this.posFormacion = null;
		this.getNavigation().stop();

		if (orden.equals("ven") || orden.equals("ven aqui") || orden.equals("vengan")) {
			this.modoTrabajo = null;
			this.objetivoJugadorNombre = null;
			this.setTarget(null);
			double offsetX = (this.random.nextDouble() - 0.5D) * 3.0D;
			double offsetZ = (this.random.nextDouble() - 0.5D) * 3.0D;
			this.teleportTo(player.getX() + offsetX, player.getY(), player.getZ() + offsetZ);
			player.displayClientMessage(Component.literal("§a[" + this.getNombreCorto() + "]: §f¡Presente a tu lado, " + player.getName().getString() + "!"), false);
			return;
		}

		if (orden.equals("sigueme") || orden.equals("siganme")) {
			this.modoTrabajo = null;
			player.displayClientMessage(Component.literal("§a[" + this.getNombreCorto() + "]: §fTe cubro la espalda."), false);
			return;
		}

		if (orden.equals("para") || orden.equals("quieto") || orden.equals("alto")) {
			this.modoTrabajo = null;
			this.quieto = true;
			player.displayClientMessage(Component.literal("§e[" + this.getNombreCorto() + "]: §fAlto total. Mantengo posición aquí."), false);
			return;
		}

		if (orden.equals("patrulla") || orden.equals("vigila")) {
			this.modoTrabajo = null;
			this.enPatrulla = true;
			player.displayClientMessage(Component.literal("§b[" + this.getNombreCorto() + "]: §fIniciando ronda de patrulla en el perímetro."), false);
			return;
		}

		if (orden.equals("formacion") || orden.equals("formen")) {
			this.modoTrabajo = null;
			this.enFormacion = true;
			this.colocarEnFormacion(player);
			return;
		}

		if (orden.startsWith("ataca ")) {
			this.modoTrabajo = null;
			this.objetivoJugadorNombre = orden.substring(6).trim();
			player.displayClientMessage(Component.literal("§c[" + this.getNombreCorto() + "]: §f¡Objetivo fijado: " + this.objetivoJugadorNombre + "!"), false);
			return;
		}

		if (orden.equals("deja de atacar")) {
			this.objetivoJugadorNombre = null;
			this.setTarget(null);
			player.displayClientMessage(Component.literal("§a[" + this.getNombreCorto() + "]: §fFuego detenido."), false);
			return;
		}

		int cantidad = extraerCantidad(orden);
		String filtro = extraerFiltroRecurso(orden);

		if (orden.startsWith("mina") || orden.startsWith("pica")) {
			this.modoTrabajo = "MINAR";
			this.filtroRecurso = filtro;
			this.metaCantidad = cantidad;
			this.progresoCantidad = 0;
			String desc = (cantidad > 0 ? cantidad + " de " : "") + (filtro.isEmpty() ? "minerales" : filtro);
			player.displayClientMessage(Component.literal("§b[" + this.getNombreCorto() + "]: §f¡Entendido! Voy a minar " + desc + "."), false);
		} else if (orden.startsWith("tala") || orden.startsWith("corta")) {
			this.modoTrabajo = "TALAR";
			this.filtroRecurso = filtro;
			this.metaCantidad = cantidad;
			this.progresoCantidad = 0;
			String desc = (cantidad > 0 ? cantidad + " bloques de " : "") + (filtro.isEmpty() ? "madera" : filtro);
			player.displayClientMessage(Component.literal("§b[" + this.getNombreCorto() + "]: §f¡En marcha! Voy a talar " + desc + "."), false);
		} else if (orden.startsWith("caza")) {
			this.modoTrabajo = "CAZAR";
			this.filtroRecurso = filtro;
			this.metaCantidad = cantidad;
			this.progresoCantidad = 0;
			player.displayClientMessage(Component.literal("§b[" + this.getNombreCorto() + "]: §f¡A cazar! Conseguiré comida para el escuadrón."), false);
		}
	}

	private void responderConversacion(ServerPlayer player, String textoCompleto) {
		String[] preguntas = textoCompleto.split("\\b(y|tambien|ademas)\\b|\\?");
		List<String> respuestas = new ArrayList<>();

		for (String p : preguntas) {
			String q = p.trim();
			if (q.isEmpty()) {
				continue;
			}
			String resp = generarRespuestaIndividual(player, q);
			if (resp != null && !resp.isEmpty()) {
				respuestas.add(resp);
			}
		}

		if (!respuestas.isEmpty()) {
			player.displayClientMessage(Component.literal("§a[" + this.getNombreCorto() + "]: §f" + String.join(" ", respuestas)), false);
		}
	}

	private String generarRespuestaIndividual(ServerPlayer player, String q) {
		if (q.contains("estructura") || q.contains("donde queda") || q.contains("donde hay") || q.contains("busca una") || q.contains("encuentra")) {
			if (q.contains("aldea") || q.contains("fortaleza") || q.contains("portal") || q.contains("mansion")
				|| q.contains("templo") || q.contains("monumento") || q.contains("bastion") || q.contains("ciudad")
				|| q.contains("barco") || q.contains("tesoro") || q.contains("mina")) {
				return this.buscarEstructuraCercana(player, q);
			}
		}

		if (q.contains("donde estas") || q.contains("ubicacion") || q.contains("coordenadas")) {
			int dist = (int) Math.round(this.distanceTo(player));
			return "Estoy a " + dist + " bloques de ti en X: " + this.getBlockX() + ", Y: " + this.getBlockY() + ", Z: " + this.getBlockZ() + ".";
		}

		if (q.contains("que haces") || q.contains("que estas haciendo") || q.contains("trabajo") || q.contains("tarea")) {
			if (this.modoTrabajo != null) {
				String avance = this.metaCantidad > 0 ? " (" + this.progresoCantidad + "/" + this.metaCantidad + ")" : "";
				return "Ahora mismo estoy en tarea de " + this.modoTrabajo.toLowerCase(Locale.ROOT) + avance + ".";
			}
			if (this.enFormacion) {
				return "Me encuentro firme en formación militar esperando órdenes.";
			}
			if (this.enPatrulla) {
				return "Estoy patrullando el perímetro para evitar emboscadas.";
			}
			return this.quieto ? "Estoy vigilando esta posición sin moverme." : "Estoy escoltándote y atento a cualquier amenaza.";
		}

		if (q.contains("como estas") || q.contains("vida") || q.contains("salud") || q.contains("reporte") || q.contains("estado")) {
			int hp = (int) Math.ceil(this.getHealth());
			int maxHp = (int) Math.ceil(this.getMaxHealth());
			return "Tengo " + hp + "/" + maxHp + " de vida, Nivel " + this.getNivel() + " (" + this.getRangoMilitar() + ").";
		}

		if (q.contains("que llevas") || q.contains("que tienes") || q.contains("inventario") || q.contains("mochila") || q.contains("pan") || q.contains("arma")) {
			String arma = this.getMainHandItem().isEmpty() ? "las manos limpias" : this.getMainHandItem().getHoverName().getString();
			int panes = this.contarItemEnMochila(Items.BREAD);
			return "Llevo equipado " + arma + " y tengo " + panes + " panes en la mochila.";
		}

		if (q.contains("historia") || q.contains("que has hecho") || q.contains("hazañas") || q.contains("cuantos mataste")) {
			return "Bajo tu mando he abatido " + this.monstruosAbatidos + " enemigos y he extraído " + this.bloquesExtraidos + " bloques.";
		}

		if (q.contains("quien eres") || q.contains("tu nombre") || q.contains("rango")) {
			return "Soy " + this.getNombrePropio() + ", " + this.getRangoMilitar() + " de tu guardia real (Nivel " + this.getNivel() + ").";
		}

		if (q.contains("peligro") || q.contains("enemigos") || q.contains("monstruos") || q.contains("cerca")) {
			List<Monster> monstruos = this.level().getEntitiesOfClass(Monster.class, this.getBoundingBox().inflate(24.0D), LivingEntity::isAlive);
			if (monstruos.isEmpty()) {
				return "Despejado, no detecto monstruos en 24 bloques a la redonda.";
			}
			return "¡Alerta! Detecto " + monstruos.size() + " enemigo(s) cerca de mi posición.";
		}

		if (q.contains("hola") || q.contains("buenos dias") || q.contains("buenas tardes") || q.contains("buenas noches")) {
			return "¡Saludos, " + player.getName().getString() + "! Listo para recibir tus órdenes.";
		}

		if (q.contains("gracias") || q.contains("buen trabajo") || q.contains("bien hecho")) {
			return "¡Es un honor servir en tu escuadrón, jefe!";
		}

		return "No tengo datos exactos sobre eso, " + player.getName().getString() + ", pero sigo atento a tus órdenes.";
	}

	private String buscarEstructuraCercana(ServerPlayer player, String q) {
		if (!(this.level() instanceof ServerLevel serverLevel)) {
			return "No puedo consultar el mapa ahora mismo.";
		}
		TagKey<Structure> tag = null;
		String nombreEstructura = "esa estructura";

		if (q.contains("aldea")) {
			tag = StructureTags.VILLAGE;
			nombreEstructura = "una Aldea";
		} else if (q.contains("fortaleza") || q.contains("portal")) {
			tag = StructureTags.EYE_OF_ENDER_LOCATED;
			nombreEstructura = "la Fortaleza del End";
		} else if (q.contains("mansion")) {
			tag = StructureTags.ON_WOODLAND_EXPLORER_MAPS;
			nombreEstructura = "una Mansión del Bosque";
		} else if (q.contains("monumento")) {
			tag = StructureTags.ON_OCEAN_EXPLORER_MAPS;
			nombreEstructura = "un Monumento Oceánico";
		} else if (q.contains("tesoro")) {
			tag = StructureTags.ON_TREASURE_MAPS;
			nombreEstructura = "un Tesoro Enterrado";
		} else if (q.contains("mina")) {
			tag = StructureTags.MINESHAFT;
			nombreEstructura = "una Mina Abandonada";
		} else if (q.contains("barco")) {
			tag = StructureTags.SHIPWRECK;
			nombreEstructura = "un Barco Naufragado";
		}

		if (tag == null) {
			return "No sé dónde queda esa estructura; no figura en mis mapas de exploración.";
		}

		BlockPos hallada = serverLevel.findNearestMapStructure(tag, this.blockPosition(), 100, false);
		if (hallada == null) {
			return "No sé dónde queda " + nombreEstructura + "; no hay ninguna en esta dimensión o cerca de aquí.";
		}

		int dx = hallada.getX() - player.getBlockX();
		int dz = hallada.getZ() - player.getBlockZ();
		int distancia = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
		String dir = obtenerDireccionCardinal(dx, dz);
		return "Según mis mapas, " + nombreEstructura + " queda a unos " + distancia + " bloques hacia el " + dir + " (X: " + hallada.getX() + ", Z: " + hallada.getZ() + ").";
	}

	private String obtenerDireccionCardinal(int dx, int dz) {
		String ns = Math.abs(dz) > 15 ? (dz < 0 ? "Norte" : "Sur") : "";
		String eo = Math.abs(dx) > 15 ? (dx > 0 ? "Este" : "Oeste") : "";
		if (!ns.isEmpty() && !eo.isEmpty()) {
			return ns + "-" + eo;
		}
		return !ns.isEmpty() ? ns : (!eo.isEmpty() ? eo : "esta misma zona");
	}

	private void colocarEnFormacion(ServerPlayer player) {
		int idx = Math.max(0, this.getNumeroGuardia() - 1);
		int fila = idx / 5;
		int col = (idx % 5) - 2;
		Direction frente = player.getDirection();
		Direction derecha = frente.getClockWise();

		BlockPos base = player.blockPosition()
			.relative(frente, 3 + (fila * 2))
			.relative(derecha, col * 2);
		this.posFormacion = base;
		this.yawFormacion = player.getYRot();
		player.displayClientMessage(Component.literal("§b[" + this.getNombreCorto() + "]: §fTomando posición en fila " + (fila + 1) + "."), false);
	}

	public void acudirALlamadaCuerno(Player player) {
		if (this.duenoUuid != null && this.duenoUuid.equals(player.getUUID())) {
			this.quieto = false;
			this.enPatrulla = false;
			this.enFormacion = false;
			this.modoTrabajo = null;
			this.teleportTo(player.getX() + (this.random.nextDouble() - 0.5D) * 3.0D, player.getY(), player.getZ() + (this.random.nextDouble() - 0.5D) * 3.0D);
		}
	}

	public void registrarBloqueRecolectado(int cantidad) {
		this.bloquesExtraidos += cantidad;
		if (this.metaCantidad > 0) {
			this.progresoCantidad += cantidad;
			if (this.progresoCantidad >= this.metaCantidad) {
				Player dueno = this.getDueno();
				if (dueno != null) {
					dueno.displayClientMessage(Component.literal("§a[" + this.getNombreCorto() + "]: §f¡Meta completada! (" + this.progresoCantidad + "/" + this.metaCantidad + ")."), false);
				}
				this.modoTrabajo = null;
				this.metaCantidad = -1;
				this.progresoCantidad = 0;
			}
		}
	}

	public ItemStack guardarEnMochila(ItemStack stack) {
		return this.mochila.addItem(stack);
	}

	public boolean consumirItemDeMochila(Item item, int cantidad) {
		int disponibles = this.contarItemEnMochila(item);
		if (disponibles < cantidad) {
			return false;
		}
		int restante = cantidad;
		for (int i = 0; i < this.mochila.getContainerSize() && restante > 0; i++) {
			ItemStack s = this.mochila.getItem(i);
			if (s.is(item)) {
				int quitar = Math.min(s.getCount(), restante);
				s.shrink(quitar);
				restante -= quitar;
			}
		}
		return true;
	}

	public boolean consumirMaterialConstruccion() {
		if (this.consumirItemDeMochila(Items.COBBLESTONE, 1)) {
			return true;
		}
		return this.consumirItemDeMochila(Items.DIRT, 1);
	}

	public boolean tienePanEnMochila() {
		return this.contarItemEnMochila(Items.BREAD) > 0;
	}

	public boolean necesitaComida() {
		return this.getHealth() < (this.getMaxHealth() * 0.65F) && this.tienePanEnMochila();
	}

	private int contarItemEnMochila(Item item) {
		int total = 0;
		for (int i = 0; i < this.mochila.getContainerSize(); i++) {
			ItemStack s = this.mochila.getItem(i);
			if (s.is(item)) {
				total += s.getCount();
			}
		}
		return total;
	}

	public void equiparHerramientaParaBloque(BlockState estado) {
		String id = estado.getBlock().getDescriptionId();
		boolean esMadera = id.contains("log") || id.contains("wood") || id.contains("plank");
		Item[] preferidos = esMadera
			? new Item[]{Items.NETHERITE_AXE, Items.DIAMOND_AXE, Items.IRON_AXE, Items.STONE_AXE, Items.WOODEN_AXE}
			: new Item[]{Items.NETHERITE_PICKAXE, Items.DIAMOND_PICKAXE, Items.IRON_PICKAXE, Items.STONE_PICKAXE, Items.WOODEN_PICKAXE};

		ItemStack actual = this.getMainHandItem();
		for (Item pref : preferidos) {
			if (actual.is(pref)) {
				return;
			}
			for (int i = 0; i < this.mochila.getContainerSize(); i++) {
				ItemStack s = this.mochila.getItem(i);
				if (s.is(pref)) {
					this.mochila.setItem(i, actual);
					this.setItemSlot(EquipmentSlot.MAINHAND, s);
					return;
				}
			}
		}
	}

	public void actualizarNombreVisible() {
		int hp = (int) Math.ceil(this.getHealth());
		int maxHp = (int) Math.ceil(this.getMaxHealth());
		String titulo = "§e" + this.getRangoMilitar() + " " + this.getNombrePropio() + " §b[Nv." + this.getNivel() + "] §c❤ " + hp + "/" + maxHp;
		this.setCustomName(Component.literal(titulo));
		this.setCustomNameVisible(true);
	}

	private int extraerCantidad(String orden) {
		for (String p : orden.split("\s+")) {
			if (esSoloDigitos(p)) {
				return Integer.parseInt(p);
			}
		}
		return -1;
	}

	private String extraerFiltroRecurso(String orden) {
		String[] palabras = orden.split("\s+");
		for (int i = 1; i < palabras.length; i++) {
			String p = palabras[i];
			if (!esSoloDigitos(p) && !p.equals("de") && !p.equals("bloques") && !p.equals("bloque")) {
				return p;
			}
		}
		return "";
	}

	private static boolean esSoloDigitos(String s) {
		if (s == null || s.isEmpty()) {
			return false;
		}
		for (int i = 0; i < s.length(); i++) {
			if (!Character.isDigit(s.charAt(i))) {
				return false;
			}
		}
		return true;
	}

	private static String normalizar(String t) {
		if (t == null) {
			return "";
		}
		return Normalizer.normalize(t, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim();
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putString("RangoMilitar", this.getRangoMilitar());
		output.putInt("NivelGuardia", this.getNivel());
		output.putInt("NumeroGuardia", this.getNumeroGuardia());
		output.putString("NombrePropio", this.getNombrePropio());
		output.putInt("XpActual", this.xpActual);
		output.putInt("MonstruosAbatidos", this.monstruosAbatidos);
		output.putInt("BloquesExtraidos", this.bloquesExtraidos);
		if (this.duenoUuid != null) {
			output.putString("DuenoUuid", this.duenoUuid.toString());
		}
		output.putString("NombreDueno", this.nombreDueno);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.setRangoMilitar(input.getStringOr("RangoMilitar", "SOLDADO"));
		this.setNivel(input.getIntOr("NivelGuardia", 1));
		this.setNumeroGuardia(input.getIntOr("NumeroGuardia", 1));
		this.setNombrePropio(input.getStringOr("NombrePropio", "Guardia"));
		this.xpActual = input.getIntOr("XpActual", 0);
		this.monstruosAbatidos = input.getIntOr("MonstruosAbatidos", 0);
		this.bloquesExtraidos = input.getIntOr("BloquesExtraidos", 0);
		String uuidStr = input.getStringOr("DuenoUuid", "");
		if (!uuidStr.isEmpty()) {
			try {
				this.duenoUuid = UUID.fromString(uuidStr);
			} catch (IllegalArgumentException ignored) {
			}
		}
		this.nombreDueno = input.getStringOr("NombreDueno", "");
		GuardiaSistemas.aplicarEstadisticasPorNivel(this);
		this.actualizarNombreVisible();
	}

	public void setDueno(Player player) {
		this.duenoUuid = player.getUUID();
		this.nombreDueno = player.getName().getString();
	}

	public UUID getDuenoUuid() {
		return this.duenoUuid;
	}

	public UUID getDuenoUUID() {
		return this.duenoUuid;
	}

	public UUID getOwnerUUID() {
		return this.duenoUuid;
	}

	public Player getDueno() {
		if (this.duenoUuid != null && this.level() instanceof ServerLevel sl) {
			return sl.getPlayerByUUID(this.duenoUuid);
		}
		return null;
	}

	public Player obtenerDueno() {
		return this.getDueno();
	}

	public String getRangoMilitar() {
		return this.entityData.get(DATA_RANGO);
	}

	public void setRangoMilitar(String rango) {
		this.entityData.set(DATA_RANGO, rango);
		GuardiaSistemas.aplicarEstadisticasPorNivel(this);
		this.actualizarNombreVisible();
	}

	public int getNivel() {
		return this.entityData.get(DATA_NIVEL);
	}

	public void setNivel(int nivel) {
		this.entityData.set(DATA_NIVEL, Math.max(1, Math.min(30, nivel)));
	}

	public int getNumeroGuardia() {
		return this.entityData.get(DATA_NUMERO);
	}

	public void setNumeroGuardia(int num) {
		this.entityData.set(DATA_NUMERO, num);
	}

	public String getNombrePropio() {
		return this.entityData.get(DATA_NOMBRE);
	}

	public void setNombrePropio(String nombre) {
		this.entityData.set(DATA_NOMBRE, nombre);
		this.actualizarNombreVisible();
	}

	public String getNombreCorto() {
		return this.getRangoMilitar() + " " + this.getNombrePropio();
	}

	public boolean estaQuieto() {
		return this.quieto;
	}

	public boolean estaEnPatrulla() {
		return this.enPatrulla;
	}

	public String getModoTrabajo() {
		return this.modoTrabajo;
	}

	public String getFiltroRecurso() {
		return this.filtroRecurso;
	}

	public ItemStack getArmaGuardada() {
		return this.getMainHandItem();
	}

	public void guardarEnMochilaOEstado(ItemStack stack) {
		this.guardarEnMochila(stack);
	}

	public void forzarEspadaLegendaria(ItemStack espada) {
		this.setItemSlot(EquipmentSlot.MAINHAND, espada);
		this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
	}

	public int getCooldownAlertaCreeper() {
		return this.cooldownAlertaCreeper;
	}

	public void setCooldownAlertaCreeper(int val) {
		this.cooldownAlertaCreeper = val;
	}

	public void reducirCooldownAlertaCreeper(int dec) {
		this.cooldownAlertaCreeper = Math.max(0, this.cooldownAlertaCreeper - dec);
	}

	public int getCooldownAlertaEquipo() {
		return this.cooldownAlertaEquipo;
	}

	public void setCooldownAlertaEquipo(int val) {
		this.cooldownAlertaEquipo = val;
	}

	public void reducirCooldownAlertaEquipo(int dec) {
		this.cooldownAlertaEquipo = Math.max(0, this.cooldownAlertaEquipo - dec);
	}
}
