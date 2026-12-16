package com.yolger.guardia.entity;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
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
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

public class AldeanoGuardiaEntity extends PathfinderMob implements RangedAttackMob {
	private RangedAttackGoal metaArco;
	private MeleeAttackGoal metaCuerpoACuerpo;
	private UUID duenoUuid;
	private String nombreDueno = "";
	private String rangoMilitar = "SOLDADO";
	private String nombrePersonalizado = "";
	private boolean quieto = false;
	private boolean enFormacion = false;
	private int indiceEscuadron = 0;

	private int nivel = 1;
	private int xpActual = 0;
	private float ultimaVidaMostrada = -1.0F;

	private ItemStack armaGuardada = ItemStack.EMPTY;
	private ItemStack picoGuardado = ItemStack.EMPTY;
	private ItemStack hachaGuardada = ItemStack.EMPTY;
	private ItemStack palaGuardada = ItemStack.EMPTY;
	private int panesGuardados = 0;

	private final SimpleContainer mochila = new SimpleContainer(27);

	private String tipoTrabajo = "NINGUNA";
	private int cooldownComida = 0;
	private int cooldownRecoger = 0;
	private boolean avisoMochilaLlena = false;

	public int cooldownAlertaCreeper = 0;
	public int cooldownAlertaEquipo = 0;

	public AldeanoGuardiaEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
		super(entityType, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
			.add(Attributes.MAX_HEALTH, 30.0D)
			.add(Attributes.MOVEMENT_SPEED, 0.32D)
			.add(Attributes.ATTACK_DAMAGE, 4.0D)
			.add(Attributes.FOLLOW_RANGE, 24.0D);
	}

	public void setDueno(Player player) {
		this.duenoUuid = player.getUUID();
		this.nombreDueno = player.getName().getString();
		this.actualizarNickDueno();
	}

	public void setRangoMilitar(String rango) {
		this.rangoMilitar = rango != null ? rango : "SOLDADO";
		this.actualizarNickDueno();
	}

	public String getRangoMilitar() {
		return this.rangoMilitar;
	}

	public String getTituloRango() {
		return switch (this.rangoMilitar) {
			case "CAPITAN" -> "Capitán";
			case "GENERAL" -> "General";
			case "SUBGENERAL" -> "Subgeneral";
			default -> "Soldado";
		};
	}

	public void equiparArmaInicial(ItemStack arma) {
		this.armaGuardada = arma.copy();
		this.setItemSlot(EquipmentSlot.MAINHAND, this.armaGuardada.copy());
		this.actualizarModoCombate();
	}

	public int getNivel() {
		return this.nivel;
	}

	public ItemStack getArmaGuardada() {
		return this.armaGuardada;
	}

	public void setArmaGuardadaDirecto(ItemStack stack) {
		this.armaGuardada = stack;
	}

	public ItemStack getPicoGuardado() {
		return this.picoGuardado;
	}

	public ItemStack getHachaGuardada() {
		return this.hachaGuardada;
	}

	public ItemStack getPalaGuardada() {
		return this.palaGuardada;
	}

	public void actualizarNickDueno() {
		String baseNombre;
		if (this.nombrePersonalizado != null && !this.nombrePersonalizado.isEmpty()) {
			baseNombre = this.nombrePersonalizado;
		} else if (this.nombreDueno != null && !this.nombreDueno.isEmpty()) {
			baseNombre = this.getTituloRango() + " de " + this.nombreDueno;
		} else {
			baseNombre = this.getTituloRango();
		}

		int vidaActual = Math.max(0, (int) Math.ceil(this.getHealth()));
		int vidaMax = Math.max(1, (int) Math.ceil(this.getMaxHealth()));
		this.ultimaVidaMostrada = this.getHealth();

		this.setCustomName(Component.literal(baseNombre + " [Nv. " + this.nivel + "] ❤ " + vidaActual + "/" + vidaMax));
		this.setCustomNameVisible(true);
	}

	public void ganarXp(int cantidad) {
		if (this.nivel >= 30 || cantidad <= 0) {
			return;
		}
		this.xpActual += cantidad;
		boolean subio = false;
		while (this.nivel < 30 && this.xpActual >= GuardiaSistemas.xpParaSiguienteNivel(this.nivel)) {
			this.xpActual -= GuardiaSistemas.xpParaSiguienteNivel(this.nivel);
			this.nivel++;
			subio = true;
			GuardiaSistemas.aplicarAtributosPorNivel(this);
			if (this.nivel == 25) {
				this.setHealth(this.getMaxHealth());
			} else {
				this.heal(4.0F);
			}
			GuardiaSistemas.revisarRecompensasNivel30(this);
		}
		if (subio) {
			this.playSound(SoundEvents.PLAYER_LEVELUP, 1.0F, 1.0F);
			this.actualizarNickDueno();
			Player dueno = this.getDueno();
			if (dueno != null) {
				dueno.displayClientMessage(Component.literal("¡" + this.getTituloRango() + " subió al Nivel " + this.nivel + "!"), true);
			}
		}
	}

	public void guardarEnMochilaOSoltar(ItemStack stack) {
		if (stack.isEmpty()) {
			return;
		}
		ItemStack sobrante = this.mochila.addItem(stack.copy());
		if (!sobrante.isEmpty() && this.level() instanceof ServerLevel serverLevel) {
			this.spawnAtLocation(serverLevel, sobrante);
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

	public boolean esAliado(Entity entidad) {
		if (entidad == null) {
			return false;
		}
		if (entidad == this || entidad == this.getVehicle()) {
			return true;
		}
		if (this.duenoUuid != null && entidad.getUUID().equals(this.duenoUuid)) {
			return true;
		}
		if (entidad instanceof AldeanoGuardiaEntity otroGuardia) {
			return this.duenoUuid != null && this.duenoUuid.equals(otroGuardia.duenoUuid);
		}
		return false;
	}

	@Override
	public boolean canAttack(LivingEntity target) {
		if (this.esAliado(target)) {
			return false;
		}
		return super.canAttack(target);
	}

	@Override
	public void setTarget(LivingEntity target) {
		if (target != null && this.esAliado(target)) {
			return;
		}
		super.setTarget(target);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		Entity atacante = source.getEntity();
		if (this.esAliado(atacante)) {
			return false;
		}
		boolean resultado = super.hurtServer(level, source, amount);
		if (resultado) {
			this.actualizarNickDueno();
		}
		return resultado;
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		boolean golpeo = super.doHurtTarget(level, target);
		if (golpeo && target instanceof LivingEntity vivo) {
			this.ganarXp(8);
			GuardiaSistemas.ejecutarGolpeSismico(this, vivo);
		}
		return golpeo;
	}

	public boolean estaQuieto() {
		return this.quieto;
	}

	public boolean estaEnFormacion() {
		return this.enFormacion;
	}

	public String getTipoTrabajo() {
		return this.tipoTrabajo;
	}

	public void detenerTrabajoPorFaltaBloques() {
		this.tipoTrabajo = "NINGUNA";
		this.equiparHerramienta("COMBATE");
		Player dueno = this.getDueno();
		if (dueno != null) {
			dueno.displayClientMessage(Component.literal(this.getTituloRango() + ": No encontré más bloques cerca"), true);
		}
	}

	public void detenerPorPeligroLava() {
		this.tipoTrabajo = "NINGUNA";
		this.equiparHerramienta("COMBATE");
		Player dueno = this.getDueno();
		if (dueno != null) {
			dueno.displayClientMessage(Component.literal(this.getTituloRango() + ": ¡Lava o bedrock detectada! Excavación detenida"), true);
		}
	}

	public void teletransportarCercaDe(Player player) {
		if (!(this.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		BlockPos base = player.blockPosition();
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				if (dx == 0 && dz == 0) continue;
				BlockPos pos = base.offset(dx, 0, dz);
				if (serverLevel.getBlockState(pos.below()).isSolid()
					&& serverLevel.getBlockState(pos).isAir()
					&& serverLevel.getBlockState(pos.above()).isAir()) {
					this.teleportTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D);
					this.getNavigation().stop();
					return;
				}
			}
		}
		this.teleportTo(player.getX(), player.getY(), player.getZ());
		this.getNavigation().stop();
	}

	public void acudirALlamada(Player player, int indice) {
		this.indiceEscuadron = indice;
		this.tipoTrabajo = "NINGUNA";
		this.quieto = false;
		this.equiparHerramienta("COMBATE");
		if (this.isPassenger()) {
			this.stopRiding();
		}
		this.teletransportarCercaDe(player);
		this.playSound(SoundEvents.ENDERMAN_TELEPORT, 0.8F, 1.2F);
	}

	public Vec3 calcularPosicionEscolta(Player dueno) {
		if (!this.enFormacion) {
			return dueno.position();
		}
		float yawRad = (float) Math.toRadians(dueno.getYRot());
		double forwardX = -Math.sin(yawRad);
		double forwardZ = Math.cos(yawRad);
		double rightX = Math.cos(yawRad);
		double rightZ = Math.sin(yawRad);

		int slot = this.indiceEscuadron % 3;
		if (slot == 0) {
			return dueno.position().add(rightX * 2.5D - forwardX * 1.0D, 0.0D, rightZ * 2.5D - forwardZ * 1.0D);
		} else if (slot == 1) {
			return dueno.position().add(-rightX * 2.5D - forwardX * 1.0D, 0.0D, -rightZ * 2.5D - forwardZ * 1.0D);
		} else {
			return dueno.position().add(-forwardX * 3.0D, 0.0D, -forwardZ * 3.0D);
		}
	}

	public void abrirMochila(Player player) {
		if (this.level().isClientSide()) {
			return;
		}
		Component titulo = Component.literal("Mochila de " + this.getTituloRango());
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
			player.displayClientMessage(Component.literal(this.getTituloRango() + ": Aquí tienes todo lo recolectado"), true);
		} else {
			player.displayClientMessage(Component.literal(this.getTituloRango() + ": Mi mochila está vacía"), true);
		}
	}

	public void recibirOrdenChat(String texto, Player sender, int indice) {
		this.indiceEscuadron = indice;

		if (texto.equals("ven")) {
			this.acudirALlamada(sender, indice);
			sender.displayClientMessage(Component.literal("Escuadrón reunido a tu lado"), true);
			return;
		}

		if (texto.equals("formacion")) {
			this.enFormacion = !this.enFormacion;
			this.quieto = false;
			this.tipoTrabajo = "NINGUNA";
			this.equiparHerramienta("COMBATE");
			sender.displayClientMessage(Component.literal(this.enFormacion ? "Escuadrón en formación de escolta" : "Formación desactivada"), true);
			return;
		}

		if (texto.equals("caza")) {
			this.tipoTrabajo = "CAZA";
			this.quieto = false;
			this.avisoMochilaLlena = false;
			this.equiparHerramienta("COMBATE");
			sender.displayClientMessage(Component.literal(this.getTituloRango() + ": Cazando animales cercanos"), true);
			return;
		}

		if (texto.startsWith("ataca ")) {
			String objetivoNombre = texto.substring(6).trim();
			if (!objetivoNombre.isEmpty() && this.level() instanceof ServerLevel serverLevel) {
				Player blanco = null;
				for (Player p : serverLevel.players()) {
					String nick = p.getName().getString().toLowerCase();
					if (nick.equals(objetivoNombre) || nick.contains(objetivoNombre)) {
						blanco = p;
						break;
					}
				}
				if (blanco == null) {
					sender.displayClientMessage(Component.literal("No encontré al jugador '" + objetivoNombre + "'"), true);
				} else if (this.esAliado(blanco)) {
					sender.displayClientMessage(Component.literal("No puedo atacar a un aliado"), true);
				} else {
					this.tipoTrabajo = "NINGUNA";
					this.quieto = false;
					this.equiparHerramienta("COMBATE");
					this.setTarget(blanco);
					sender.displayClientMessage(Component.literal(this.getTituloRango() + ": Atacando a " + blanco.getName().getString()), true);
				}
			}
			return;
		}

		if (texto.equals("mochila")) {
			this.abrirMochila(sender);
			return;
		}

		if (texto.equals("dame")) {
			this.soltarMochilaA(sender);
			return;
		}

		if (texto.equals("monta")) {
			if (this.isPassenger()) {
				sender.displayClientMessage(Component.literal(this.getTituloRango() + ": Ya estoy montado"), true);
				return;
			}
			var caballos = this.level().getEntitiesOfClass(
				AbstractHorse.class,
				this.getBoundingBox().inflate(10.0D),
				c -> c.isAlive() && !c.isVehicle() && !c.isBaby()
			);
			if (!caballos.isEmpty()) {
				AbstractHorse caballo = caballos.get(0);
				if (!caballo.isTamed()) {
					caballo.tameWithName(sender);
				}
				this.startRiding(caballo, true, true);
				sender.displayClientMessage(Component.literal(this.getTituloRango() + ": Montado en caballo"), true);
			} else {
				sender.displayClientMessage(Component.literal(this.getTituloRango() + ": No hay caballos libres cerca"), true);
			}
			return;
		}

		if (texto.equals("baja")) {
			if (this.isPassenger()) {
				this.stopRiding();
				sender.displayClientMessage(Component.literal(this.getTituloRango() + ": Desmontado del caballo"), true);
			} else {
				sender.displayClientMessage(Component.literal(this.getTituloRango() + ": No estoy montado en nada"), true);
			}
			return;
		}

		if (texto.equals("para")) {
			this.tipoTrabajo = "NINGUNA";
			this.quieto = true;
			this.getNavigation().stop();
			this.equiparHerramienta("COMBATE");
			sender.displayClientMessage(Component.literal(this.getTituloRango() + ": Detenido y vigilando"), true);
			return;
		}

		if (texto.equals("sigueme")) {
			this.tipoTrabajo = "NINGUNA";
			this.quieto = false;
			this.equiparHerramienta("COMBATE");
			sender.displayClientMessage(Component.literal(this.getTituloRango() + ": Siguiéndote"), true);
			return;
		}

		if (texto.startsWith("tala") || texto.contains("madera") || texto.contains("tronco")) {
			this.tipoTrabajo = "MADERA";
			this.quieto = false;
			this.avisoMochilaLlena = false;
			this.equiparHerramienta("MADERA");
			sender.displayClientMessage(Component.literal(this.getTituloRango() + ": Buscando madera para talar"), true);
			return;
		}

		if (texto.startsWith("mina ")) {
			this.quieto = false;
			this.avisoMochilaLlena = false;
			if (texto.contains("tierra")) {
				this.tipoTrabajo = "TIERRA";
				this.equiparHerramienta("PALA");
				sender.displayClientMessage(Component.literal(this.getTituloRango() + ": Excavando tierra"), true);
				return;
			} else if (texto.contains("obsidiana") || texto.contains("odsidiana")) {
				this.tipoTrabajo = "OBSIDIANA";
				sender.displayClientMessage(Component.literal(this.getTituloRango() + ": Buscando obsidiana"), true);
			} else if (texto.contains("diamante")) {
				this.tipoTrabajo = "DIAMANTE";
				sender.displayClientMessage(Component.literal(this.getTituloRango() + ": Buscando diamantes"), true);
			} else if (texto.contains("hierro")) {
				this.tipoTrabajo = "HIERRO";
				sender.displayClientMessage(Component.literal(this.getTituloRango() + ": Buscando hierro"), true);
			} else if (texto.contains("carbon") || texto.contains("carbón")) {
				this.tipoTrabajo = "CARBON";
				sender.displayClientMessage(Component.literal(this.getTituloRango() + ": Buscando carbón"), true);
			} else if (texto.contains("oro")) {
				this.tipoTrabajo = "ORO";
				sender.displayClientMessage(Component.literal(this.getTituloRango() + ": Buscando oro"), true);
			} else {
				this.tipoTrabajo = "PIEDRA";
				sender.displayClientMessage(Component.literal(this.getTituloRango() + ": Minando piedra"), true);
			}
			this.equiparHerramienta("MINERIA");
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

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(3, new GuardiaMetas.TrabajarGoal(this));
		this.goalSelector.addGoal(4, new GuardiaMetas.SeguirDuenoGoal(this, 1.15D, 4.0F, 2.0F));
		this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8D));
		this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0F));
		this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new GuardiaMetas.DefenderDuenoGoal(this));
		this.targetSelector.addGoal(2, new GuardiaMetas.AyudarDuenoGoal(this));
		this.targetSelector.addGoal(3, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, Monster.class, true));
		this.targetSelector.addGoal(5, new GuardiaMetas.CazarAnimalesGoal(this));

		this.actualizarModoCombate();
	}

	@Override
	public void aiStep() {
		super.aiStep();

		if (this.level().isClientSide()) {
			return;
		}

		if (this.tickCount % 20 == 0) {
			GuardiaSistemas.aplicarHabilidadesPasivas(this);
		}
		if (Math.abs(this.getHealth() - this.ultimaVidaMostrada) >= 0.5F) {
			this.actualizarNickDueno();
		}
		GuardiaSistemas.verificarAlertasInteligentes(this);

		LivingEntity objetivo = this.getTarget();
		if (objetivo != null && (!objetivo.isAlive() || this.esAliado(objetivo))) {
			this.setTarget(null);
			objetivo = null;
		}

		if (objetivo != null && objetivo.isAlive()) {
			ItemStack mano = this.getMainHandItem();
			if ((mano.is(ItemTags.PICKAXES) || mano.is(ItemTags.AXES) || mano.is(ItemTags.SHOVELS)) && !this.armaGuardada.isEmpty()) {
				this.equiparHerramienta("COMBATE");
			}
		}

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
						dueno.displayClientMessage(Component.literal(this.getTituloRango() + ": ¡Mochila llena! Escribe 'dame' o Shift+clic"), true);
					}
				}
			}
		}

		if (this.getOffhandItem().getItem() instanceof ShieldItem) {
			LivingEntity amenaza = null;
			var creepers = this.level().getEntitiesOfClass(Creeper.class, this.getBoundingBox().inflate(7.0D));
			for (Creeper c : creepers) {
				if (c.getSwellDir() > 0) {
					amenaza = c;
					break;
				}
			}
			if (amenaza == null && objetivo != null && objetivo.isAlive() && this.getHealth() <= this.getMaxHealth() * 0.5F) {
				amenaza = objetivo;
			}
			boolean hayFlechaCerca = !this.level().getEntitiesOfClass(
				AbstractArrow.class,
				this.getBoundingBox().inflate(8.0D),
				f -> !f.onGround() && f.getOwner() != this && !this.esAliado(f.getOwner()) && f.getDeltaMovement().lengthSqr() > 0.05D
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

		if (this.cooldownComida > 0) {
			this.cooldownComida--;
		} else if (this.panesGuardados > 0 && this.getHealth() <= this.getMaxHealth() - 4.0F) {
			this.panesGuardados--;
			this.heal(5.0F);
			this.actualizarNickDueno();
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

		if (player.isShiftKeyDown() && hand == InteractionHand.MAIN_HAND) {
			if (!this.level().isClientSide()) {
				if (this.duenoUuid == null) {
					this.setDueno(player);
				}
				if (this.duenoUuid.equals(player.getUUID())) {
					this.abrirMochila(player);
				}
			}
			return InteractionResult.SUCCESS;
		}

		if (stack.isEmpty()) {
			if (!this.level().isClientSide() && hand == InteractionHand.MAIN_HAND) {
				if (this.duenoUuid == null) {
					this.setDueno(player);
				} else if (this.duenoUuid.equals(player.getUUID())) {
					this.tipoTrabajo = "NINGUNA";
					this.quieto = !this.quieto;
					this.getNavigation().stop();
					this.equiparHerramienta("COMBATE");
					player.displayClientMessage(Component.literal(this.quieto ? this.getTituloRango() + ": Vigilando" : this.getTituloRango() + ": Siguiéndote"), true);
				}
			}
			return InteractionResult.SUCCESS;
		}

		if (!this.level().isClientSide()) {
			if (this.duenoUuid == null) {
				this.setDueno(player);
			}

			if (stack.is(Items.NAME_TAG) && stack.has(DataComponents.CUSTOM_NAME)) {
				Component nuevoNombre = stack.get(DataComponents.CUSTOM_NAME);
				if (nuevoNombre != null) {
					this.nombrePersonalizado = nuevoNombre.getString();
					this.actualizarNickDueno();
					stack.consume(1, player);
					return InteractionResult.SUCCESS;
				}
			}

			if (stack.is(Items.BREAD)) {
				int espacio = 64 - this.panesGuardados;
				if (espacio > 0) {
					int cantidad = Math.min(espacio, stack.getCount());
					this.panesGuardados += cantidad;
					stack.consume(cantidad, player);
					this.playSound(SoundEvents.ITEM_PICKUP, 1.0F, 1.0F);
					player.displayClientMessage(Component.literal("Panes guardados: " + this.panesGuardados + "/64"), true);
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
				return InteractionResult.SUCCESS;
			}

			if (stack.is(ItemTags.PICKAXES)) {
				ItemStack anterior = this.picoGuardado;
				this.picoGuardado = stack.copyWithCount(1);
				stack.consume(1, player);
				if (!anterior.isEmpty()) this.spawnAtLocation((ServerLevel) this.level(), anterior);
				return InteractionResult.SUCCESS;
			}

			if (stack.is(ItemTags.AXES)) {
				ItemStack anterior = this.hachaGuardada;
				this.hachaGuardada = stack.copyWithCount(1);
				stack.consume(1, player);
				if (!anterior.isEmpty()) this.spawnAtLocation((ServerLevel) this.level(), anterior);
				return InteractionResult.SUCCESS;
			}

			if (stack.is(ItemTags.SHOVELS)) {
				ItemStack anterior = this.palaGuardada;
				this.palaGuardada = stack.copyWithCount(1);
				stack.consume(1, player);
				if (!anterior.isEmpty()) this.spawnAtLocation((ServerLevel) this.level(), anterior);
				return InteractionResult.SUCCESS;
			}

			EquipmentSlot slot = this.getEquipmentSlotForItem(stack);
			boolean esArmadura = slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR;
			boolean esArma = stack.is(ItemTags.SWORDS)
				|| stack.getItem() instanceof BowItem
				|| stack.getItem() instanceof CrossbowItem
				|| stack.getItem() instanceof MaceItem
				|| stack.getItem() instanceof TridentItem
				|| stack.is(ItemTags.SPEARS);

			if (esArmadura) {
				ItemStack nuevaPieza = stack.copyWithCount(1);
				if (this.nivel >= 30 && !this.rangoMilitar.equals("CAPITAN")) {
					GuardiaSistemas.encantarPiezaArmaduraNv30(this.level(), nuevaPieza);
				}
				ItemStack anterior = this.getItemBySlot(slot);
				this.setItemSlot(slot, nuevaPieza);
				stack.consume(1, player);
				if (!anterior.isEmpty()) {
					this.spawnAtLocation((ServerLevel) this.level(), anterior);
				}
				return InteractionResult.SUCCESS;
			}

			if (esArma) {
				if (this.rangoMilitar.equals("CAPITAN") && this.nivel >= 30 && GuardiaSistemas.esEspadaLegendaria(this.armaGuardada)) {
					player.displayClientMessage(Component.literal("El Capitán no suelta su Espada Legendaria"), true);
					return InteractionResult.SUCCESS;
				}
				ItemStack anterior = this.armaGuardada;
				this.armaGuardada = stack.copyWithCount(1);
				this.setItemSlot(EquipmentSlot.MAINHAND, this.armaGuardada.copy());
				stack.consume(1, player);
				if (!anterior.isEmpty()) {
					this.spawnAtLocation((ServerLevel) this.level(), anterior);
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

		ItemStack mano = this.getMainHandItem();
		if (mano.getItem() instanceof BowItem || mano.getItem() instanceof CrossbowItem) {
			this.goalSelector.addGoal(2, this.metaArco);
		} else {
			this.goalSelector.addGoal(2, this.metaCuerpoACuerpo);
		}
	}

	@Override
	public void performRangedAttack(LivingEntity objetivo, float fuerza) {
		ItemStack mano = this.getMainHandItem();
		boolean esBallesta = mano.getItem() instanceof CrossbowItem;
		ItemStack arma = esBallesta ? mano : this.getItemInHand(ProjectileUtil.getWeaponHoldingHand(this, Items.BOW));
		ItemStack flechaItem = this.getProjectile(arma);
		var flecha = ProjectileUtil.getMobArrow(this, flechaItem, esBallesta ? 1.0F : fuerza, arma);

		double dx = objetivo.getX() - this.getX();
		double dy = objetivo.getY(0.3333333333333333D) - flecha.getY();
		double dz = objetivo.getZ() - this.getZ();
		double distancia = Math.sqrt(dx * dx + dz * dz);

		flecha.shoot(dx, dy + distancia * (esBallesta ? 0.1D : 0.2D), dz, esBallesta ? 2.2F : 1.6F, esBallesta ? 4.0F : 8.0F);
		this.playSound(esBallesta ? SoundEvents.CROSSBOW_SHOOT : SoundEvents.SKELETON_SHOOT, 1.0F, 1.0F);
		this.level().addFreshEntity(flecha);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		if (this.duenoUuid != null) {
			output.putString("DuenoUUID", this.duenoUuid.toString());
		}
		output.putString("NombreDueno", this.nombreDueno);
		output.putString("RangoMilitar", this.rangoMilitar);
		output.putString("NombrePersonalizado", this.nombrePersonalizado);
		output.putBoolean("Quieto", this.quieto);
		output.putBoolean("EnFormacion", this.enFormacion);
		output.putInt("Nivel", this.nivel);
		output.putInt("XpActual", this.xpActual);
		output.putInt("PanesGuardados", this.panesGuardados);
		output.putString("TipoTrabajo", this.tipoTrabajo);
		ContainerHelper.saveAllItems(output, this.mochila.getItems());
		if (!this.armaGuardada.isEmpty()) output.store("ArmaGuardada", ItemStack.CODEC, this.armaGuardada);
		if (!this.picoGuardado.isEmpty()) output.store("PicoGuardado", ItemStack.CODEC, this.picoGuardado);
		if (!this.hachaGuardada.isEmpty()) output.store("HachaGuardada", ItemStack.CODEC, this.hachaGuardada);
		if (!this.palaGuardada.isEmpty()) output.store("PalaGuardada", ItemStack.CODEC, this.palaGuardada);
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
		this.rangoMilitar = input.getStringOr("RangoMilitar", "SOLDADO");
		this.nombrePersonalizado = input.getStringOr("NombrePersonalizado", "");
		this.quieto = input.getBooleanOr("Quieto", false);
		this.enFormacion = input.getBooleanOr("EnFormacion", false);
		this.nivel = Math.max(1, Math.min(30, input.getIntOr("Nivel", 1)));
		this.xpActual = input.getIntOr("XpActual", 0);
		this.panesGuardados = input.getIntOr("PanesGuardados", 0);
		this.tipoTrabajo = input.getStringOr("TipoTrabajo", "NINGUNA");
		ContainerHelper.loadAllItems(input, this.mochila.getItems());
		this.armaGuardada = input.read("ArmaGuardada", ItemStack.CODEC).orElse(ItemStack.EMPTY);
		this.picoGuardado = input.read("PicoGuardado", ItemStack.CODEC).orElse(ItemStack.EMPTY);
		this.hachaGuardada = input.read("HachaGuardada", ItemStack.CODEC).orElse(ItemStack.EMPTY);
		this.palaGuardada = input.read("PalaGuardada", ItemStack.CODEC).orElse(ItemStack.EMPTY);
		GuardiaSistemas.aplicarAtributosPorNivel(this);
		GuardiaSistemas.revisarRecompensasNivel30(this);
		this.actualizarNickDueno();
		this.actualizarModoCombate();
	}
}
