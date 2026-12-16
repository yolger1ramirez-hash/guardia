package com.yolger.guardia.entity;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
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
import net.minecraft.world.entity.ai.goal.RangedCrossbowAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.CrossbowAttackMob;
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
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

public class AldeanoGuardiaEntity extends PathfinderMob implements CrossbowAttackMob {
	private static final EntityDataAccessor<Boolean> DATA_IS_CHARGING_CROSSBOW = SynchedEntityData.defineId(
		AldeanoGuardiaEntity.class,
		EntityDataSerializers.BOOLEAN
	);

	private RangedAttackGoal metaArco;
	private RangedCrossbowAttackGoal<AldeanoGuardiaEntity> metaBallesta;
	private MeleeAttackGoal metaCuerpoACuerpo;

	private UUID duenoUuid;
	private String nombreDueno = "";
	private String rangoMilitar = "SOLDADO";
	private int numeroGuardia = 1;
	private String nombrePersonalizado = "";

	private int nivel = 1;
	private int xpActual = 0;

	private boolean quieto = false;
	private boolean modoFormacion = false;
	private int indiceFormacion = 0;

	private ItemStack armaGuardada = ItemStack.EMPTY;
	private ItemStack picoGuardado = ItemStack.EMPTY;
	private ItemStack hachaGuardada = ItemStack.EMPTY;
	private ItemStack palaGuardada = ItemStack.EMPTY;
	private int panesGuardados = 0;

	private final SimpleContainer mochila = new SimpleContainer(27);

	private String tipoTrabajo = "NINGUNA";
	private int cantidadObjetivo = 0;
	private int cantidadRecolectada = 0;

	private int cooldownComida = 0;
	private int cooldownRecoger = 0;
	private int cooldownAlertaCreeper = 0;
	private int cooldownAlertaEquipo = 0;
	private boolean avisoMochilaLlena = false;
	private float ultimaVidaMostrada = -1.0F;

	public AldeanoGuardiaEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
		super(entityType, level);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_IS_CHARGING_CROSSBOW, false);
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

	public void setRangoMilitar(String rango) {
		this.rangoMilitar = rango != null ? rango : "SOLDADO";
		GuardiaSistemas.aplicarAtributosPorNivel(this);
		this.actualizarNickDueno();
	}

	public String getRangoMilitar() {
		return this.rangoMilitar;
	}

	public void setNumeroGuardia(int numero) {
		this.numeroGuardia = Math.max(1, numero);
		this.actualizarNickDueno();
	}

	public int getNumeroGuardia() {
		return this.numeroGuardia;
	}

	public int getNivel() {
		return this.nivel;
	}

	public ItemStack getArmaGuardada() {
		return this.armaGuardada;
	}

	public int getCooldownAlertaCreeper() {
		return this.cooldownAlertaCreeper;
	}

	public void reducirCooldownAlertaCreeper(int ticks) {
		this.cooldownAlertaCreeper = Math.max(0, this.cooldownAlertaCreeper - ticks);
	}

	public void setCooldownAlertaCreeper(int ticks) {
		this.cooldownAlertaCreeper = ticks;
	}

	public int getCooldownAlertaEquipo() {
		return this.cooldownAlertaEquipo;
	}

	public void reducirCooldownAlertaEquipo(int ticks) {
		this.cooldownAlertaEquipo = Math.max(0, this.cooldownAlertaEquipo - ticks);
	}

	public void setCooldownAlertaEquipo(int ticks) {
		this.cooldownAlertaEquipo = ticks;
	}

	public void equiparArmaInicial(ItemStack arma) {
		this.armaGuardada = arma.copy();
		this.setItemSlot(EquipmentSlot.MAINHAND, this.armaGuardada.copy());
		this.actualizarModoCombate();
	}

	public void forzarEspadaLegendaria(ItemStack espada) {
		this.armaGuardada = espada.copy();
		this.setItemSlot(EquipmentSlot.MAINHAND, this.armaGuardada.copy());
		this.actualizarModoCombate();
	}

	public void guardarEnMochilaOEstado(ItemStack stack) {
		if (stack.isEmpty()) {
			return;
		}
		ItemStack sobrante = this.mochila.addItem(stack.copy());
		if (!sobrante.isEmpty() && this.level() instanceof ServerLevel serverLevel) {
			this.spawnAtLocation(serverLevel, sobrante);
		}
	}

	private String obtenerTextoRango() {
		return switch (this.rangoMilitar) {
			case "CAPITAN" -> "Capitán";
			case "GENERAL" -> "General";
			case "SUBGENERAL" -> "Subgeneral";
			default -> "Soldado";
		};
	}

	public String getNombreCorto() {
		if (this.nombrePersonalizado != null && !this.nombrePersonalizado.isEmpty()) {
			return this.nombrePersonalizado + " #" + this.numeroGuardia;
		}
		return this.obtenerTextoRango() + " " + this.numeroGuardia;
	}

	public void actualizarNickDueno() {
		String base;
		if (this.nombrePersonalizado != null && !this.nombrePersonalizado.isEmpty()) {
			base = this.nombrePersonalizado + " (#" + this.numeroGuardia + ")";
		} else if (this.nombreDueno != null && !this.nombreDueno.isEmpty()) {
			base = this.obtenerTextoRango() + " " + this.numeroGuardia + " de " + this.nombreDueno;
		} else {
			base = this.obtenerTextoRango() + " " + this.numeroGuardia;
		}

		int vidaActual = Math.max(0, Math.round(this.getHealth()));
		int vidaMax = Math.max(1, Math.round(this.getMaxHealth()));
		this.ultimaVidaMostrada = this.getHealth();

		this.setCustomName(Component.literal(base + " [Nv." + this.nivel + "] ❤" + vidaActual + "/" + vidaMax));
		this.setCustomNameVisible(true);
	}

	public void ganarXp(int cantidad) {
		if (this.level() == null || this.level().isClientSide() || this.nivel >= 30 || cantidad <= 0) {
			return;
		}
		this.xpActual += cantidad;
		boolean subio = false;
		while (this.nivel < 30 && this.xpActual >= GuardiaSistemas.xpParaSiguienteNivel(this.nivel)) {
			this.xpActual -= GuardiaSistemas.xpParaSiguienteNivel(this.nivel);
			this.nivel++;
			subio = true;
			GuardiaSistemas.aplicarAtributosPorNivel(this);
			if (this.nivel == 25 && this.rangoMilitar.equals("CAPITAN")) {
				this.heal(10.0F);
			}
		}
		if (subio) {
			this.heal(4.0F);
			this.playSound(SoundEvents.PLAYER_LEVELUP, 0.8F, 1.2F);
			GuardiaSistemas.revisarRecompensasNivel30(this);
			Player dueno = this.getDueno();
			if (dueno != null) {
				dueno.displayClientMessage(
					Component.literal("¡" + this.getNombreCorto() + " subió al Nivel " + this.nivel + "!"),
					true
				);
			}
		}
		this.actualizarNickDueno();
	}

	public void registrarBloqueRecolectado() {
		if (this.cantidadObjetivo <= 0) {
			return;
		}
		this.cantidadRecolectada++;
		if (this.cantidadRecolectada >= this.cantidadObjetivo) {
			int total = this.cantidadObjetivo;
			this.tipoTrabajo = "NINGUNA";
			this.cantidadObjetivo = 0;
			this.cantidadRecolectada = 0;
			this.equiparHerramienta("COMBATE");
			Player dueno = this.getDueno();
			if (dueno != null) {
				dueno.displayClientMessage(
					Component.literal(this.getNombreCorto() + ": Meta completada (" + total + "/" + total + ")."),
					false
				);
			}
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

	public boolean estaQuieto() {
		return this.quieto;
	}

	public boolean esModoFormacion() {
		return this.modoFormacion;
	}

	public int getIndiceFormacion() {
		return this.indiceFormacion;
	}

	public String getTipoTrabajo() {
		return this.tipoTrabajo;
	}

	public boolean esAliado(LivingEntity entidad) {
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
		if (this.esAliado(target)) {
			super.setTarget(null);
			return;
		}
		super.setTarget(target);
	}

	@Override
	public boolean hurtServer(ServerLevel serverLevel, DamageSource source, float amount) {
		Entity atacante = source.getEntity();
		if (atacante instanceof LivingEntity vivo && this.esAliado(vivo)) {
			return false;
		}
		boolean resultado = super.hurtServer(serverLevel, source, amount);
		this.actualizarNickDueno();
		return resultado;
	}

	@Override
	public boolean doHurtTarget(ServerLevel serverLevel, Entity target) {
		if (target instanceof LivingEntity vivo && this.esAliado(vivo)) {
			return false;
		}
		boolean golpeo = super.doHurtTarget(serverLevel, target);
		if (golpeo && target instanceof LivingEntity vivo) {
			GuardiaSistemas.ejecutarGolpeSismico(this, vivo);
			if (!vivo.isAlive()) {
				this.ganarXp(15);
			}
		}
		return golpeo;
	}

	@Override
	public void die(DamageSource damageSource) {
		GuardiaSistemas.gestionarAscensoAlMorir(this);
		super.die(damageSource);
	}

	public void teletransportarCercaDe(Player player, int indice) {
		if (!(this.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		double angulo = (indice * 1.1D);
		double offsetX = Math.cos(angulo) * 2.2D;
		double offsetZ = Math.sin(angulo) * 2.2D;
		BlockPos destino = BlockPos.containing(player.getX() + offsetX, player.getY(), player.getZ() + offsetZ);

		for (int dy = 2; dy >= -2; dy--) {
			BlockPos prueba = destino.offset(0, dy, 0);
			if (serverLevel.getBlockState(prueba).isAir()
				&& serverLevel.getBlockState(prueba.above()).isAir()
				&& !serverLevel.getBlockState(prueba.below()).isAir()) {
				if (this.getVehicle() != null) {
					this.stopRiding();
				}
				this.teleportTo(prueba.getX() + 0.5D, prueba.getY(), prueba.getZ() + 0.5D);
				this.getNavigation().stop();
				return;
			}
		}
		if (this.getVehicle() != null) {
			this.stopRiding();
		}
		this.teleportTo(player.getX(), player.getY(), player.getZ());
		this.getNavigation().stop();
	}

	public void acudirALlamada(Player player, int indice) {
		this.tipoTrabajo = "NINGUNA";
		this.cantidadObjetivo = 0;
		this.cantidadRecolectada = 0;
		this.quieto = false;
		this.modoFormacion = false;
		this.setTarget(null);
		this.equiparHerramienta("COMBATE");
		this.teletransportarCercaDe(player, indice);
	}

	public void abrirMochila(Player player) {
		if (this.level().isClientSide()) {
			return;
		}
		Component titulo = Component.literal("Mochila de " + this.getNombreCorto());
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
			player.displayClientMessage(Component.literal(this.getNombreCorto() + ": Aquí tienes todo lo recolectado"), true);
		} else {
			player.displayClientMessage(Component.literal(this.getNombreCorto() + ": Mi mochila está vacía"), true);
		}
	}

	private boolean esParaEsteGuardiaYLimpiar(String textoOriginal, String[] salidaOrden) {
		String limpio = textoOriginal.replace(",", " ").trim().replaceAll("\s+", " ");
		String[] tokens = limpio.split(" ");
		if (tokens.length == 0) {
			return false;
		}

		Set<Integer> numerosMencionados = new HashSet<>();
		int indiceInicioOrden = 0;

		while (indiceInicioOrden < tokens.length) {
			String tok = tokens[indiceInicioOrden];
			if (tok.matches("\d+")) {
				numerosMencionados.add(Integer.parseInt(tok));
				indiceInicioOrden++;
			} else if (tok.startsWith("#") && tok.substring(1).matches("\d+")) {
				numerosMencionados.add(Integer.parseInt(tok.substring(1)));
				indiceInicioOrden++;
			} else {
				break;
			}
		}

		if (!numerosMencionados.isEmpty()) {
			if (indiceInicioOrden >= tokens.length) {
				return false;
			}
			StringBuilder sb = new StringBuilder();
			for (int i = indiceInicioOrden; i < tokens.length; i++) {
				if (i > indiceInicioOrden) {
					sb.append(" ");
				}
				sb.append(tokens[i]);
			}
			salidaOrden[0] = sb.toString();
			return numerosMencionados.contains(this.numeroGuardia);
		}

		// Revisar si empieza por nombre personalizado (ej: "pedro mina diamante")
		if (this.nombrePersonalizado != null && !this.nombrePersonalizado.isEmpty()) {
			String nomLow = this.nombrePersonalizado.toLowerCase().trim();
			if (limpio.startsWith(nomLow + " ")) {
				salidaOrden[0] = limpio.substring(nomLow.length()).trim();
				return true;
			}
		}

		// Revisar si empieza por rango militar (ej: "capitan ven", "soldado 4 mina hierro")
		String[] rangosTexto = new String[] { "capitan", "capitán", "general", "subgeneral", "soldado" };
		for (String r : rangosTexto) {
			if (limpio.startsWith(r + " ")) {
				String rangoNormalizado = r.replace("á", "a").toUpperCase();
				String resto = limpio.substring(r.length()).trim();
				String[] restoTokens = resto.split(" ");
				if (restoTokens.length >= 2 && restoTokens[0].matches("\d+")) {
					int num = Integer.parseInt(restoTokens[0]);
					String ordenSinNum = resto.substring(restoTokens[0].length()).trim();
					salidaOrden[0] = ordenSinNum;
					return this.rangoMilitar.equals(rangoNormalizado) && this.numeroGuardia == num;
				}
				salidaOrden[0] = resto;
				return this.rangoMilitar.equals(rangoNormalizado);
			}
		}

		// Sin destinatario especifico: la orden aplica a todos los guardias del dueno
		salidaOrden[0] = limpio;
		return true;
	}

	private int extraerCantidadDeOrden(String orden) {
		String[] partes = orden.split(" ");
		for (int i = 1; i < partes.length; i++) {
			if (partes[i].matches("\d+")) {
				int val = Integer.parseInt(partes[i]);
				if (val > 0) {
					return val;
				}
			}
		}
		return 0;
	}

	public void recibirOrdenChat(String texto, Player sender, int indice) {
		String[] ordenExtraida = new String[1];
		if (!this.esParaEsteGuardiaYLimpiar(texto, ordenExtraida)) {
			return;
		}
		String orden = ordenExtraida[0];

		if (orden.equals("ven")) {
			this.acudirALlamada(sender, indice);
			sender.displayClientMessage(Component.literal(this.getNombreCorto() + ": A tus órdenes"), true);
			return;
		}

		if (orden.equals("formacion")) {
			this.tipoTrabajo = "NINGUNA";
			this.cantidadObjetivo = 0;
			this.cantidadRecolectada = 0;
			this.quieto = true;
			this.modoFormacion = true;
			this.indiceFormacion = indice;
			this.setTarget(null);
			this.equiparHerramienta("COMBATE");
			this.colocarEnFormacionMilitar(sender, indice);
			sender.displayClientMessage(Component.literal("Escuadrón en formación militar firme"), true);
			return;
		}

		if (orden.equals("caza")) {
			this.tipoTrabajo = "CAZA";
			this.cantidadObjetivo = 0;
			this.cantidadRecolectada = 0;
			this.quieto = false;
			this.modoFormacion = false;
			this.equiparHerramienta("COMBATE");
			sender.displayClientMessage(Component.literal(this.getNombreCorto() + ": Cazando animales cercanos"), true);
			return;
		}

		if (orden.startsWith("ataca ")) {
			String objetivoNombre = orden.substring(6).trim();
			if (objetivoNombre.isEmpty() || !(this.level() instanceof ServerLevel serverLevel)) {
				return;
			}
			ServerPlayer objetivoJugador = null;
			for (ServerPlayer sp : serverLevel.getServer().getPlayerList().getPlayers()) {
				String nick = sp.getName().getString().toLowerCase();
				if (nick.equals(objetivoNombre) || nick.contains(objetivoNombre)) {
					objetivoJugador = sp;
					break;
				}
			}
			if (objetivoJugador == null || this.esAliado(objetivoJugador)) {
				sender.displayClientMessage(Component.literal("No se encontró un objetivo válido: " + objetivoNombre), true);
				return;
			}
			this.tipoTrabajo = "NINGUNA";
			this.cantidadObjetivo = 0;
			this.cantidadRecolectada = 0;
			this.quieto = false;
			this.modoFormacion = false;
			this.equiparHerramienta("COMBATE");
			this.setTarget(objetivoJugador);
			sender.displayClientMessage(Component.literal(this.getNombreCorto() + ": Atacando a " + objetivoJugador.getName().getString()), true);
			return;
		}

		if (orden.equals("monta")) {
			if (this.isPassenger()) {
				sender.displayClientMessage(Component.literal(this.getNombreCorto() + ": Ya estoy montado"), true);
				return;
			}
			var caballos = this.level().getEntitiesOfClass(
				AbstractHorse.class,
				this.getBoundingBox().inflate(10.0D),
				c -> c.isAlive() && !c.isVehicle()
			);
			if (!caballos.isEmpty()) {
				AbstractHorse caballo = caballos.get(0);
				if (!caballo.isTamed()) {
					caballo.tameWithName(sender);
				}
				this.quieto = false;
				this.modoFormacion = false;
				this.startRiding(caballo, true, true);
				sender.displayClientMessage(Component.literal(this.getNombreCorto() + ": Montando caballo"), true);
			} else {
				sender.displayClientMessage(Component.literal("No hay caballos libres cerca"), true);
			}
			return;
		}

		if (orden.equals("baja")) {
			if (this.isPassenger()) {
				this.stopRiding();
				sender.displayClientMessage(Component.literal(this.getNombreCorto() + ": Bajando del caballo"), true);
			}
			return;
		}

		if (orden.equals("mochila")) {
			this.abrirMochila(sender);
			return;
		}

		if (orden.equals("dame")) {
			this.soltarMochilaA(sender);
			return;
		}

		if (orden.equals("para")) {
			this.tipoTrabajo = "NINGUNA";
			this.cantidadObjetivo = 0;
			this.cantidadRecolectada = 0;
			this.quieto = true;
			this.modoFormacion = false;
			this.getNavigation().stop();
			this.equiparHerramienta("COMBATE");
			sender.displayClientMessage(Component.literal(this.getNombreCorto() + ": Detenido y vigilando"), true);
			return;
		}

		if (orden.equals("sigueme")) {
			this.tipoTrabajo = "NINGUNA";
			this.cantidadObjetivo = 0;
			this.cantidadRecolectada = 0;
			this.quieto = false;
			this.modoFormacion = false;
			this.equiparHerramienta("COMBATE");
			sender.displayClientMessage(Component.literal(this.getNombreCorto() + ": Siguiéndote"), true);
			return;
		}

		if (orden.startsWith("tala") || orden.contains("madera") || orden.contains("tronco")) {
			this.tipoTrabajo = "MADERA";
			this.cantidadObjetivo = this.extraerCantidadDeOrden(orden);
			this.cantidadRecolectada = 0;
			this.quieto = false;
			this.modoFormacion = false;
			this.avisoMochilaLlena = false;
			this.equiparHerramienta("MADERA");
			String sufijo = this.cantidadObjetivo > 0 ? " (" + this.cantidadObjetivo + " bloques)" : "";
			sender.displayClientMessage(Component.literal(this.getNombreCorto() + ": Talando madera" + sufijo), true);
			return;
		}

		if (orden.startsWith("mina") || orden.startsWith("minar")) {
			this.quieto = false;
			this.modoFormacion = false;
			this.avisoMochilaLlena = false;
			this.cantidadObjetivo = this.extraerCantidadDeOrden(orden);
			this.cantidadRecolectada = 0;
			String sufijo = this.cantidadObjetivo > 0 ? " (" + this.cantidadObjetivo + ")" : "";

			if (orden.contains("tierra")) {
				this.tipoTrabajo = "TIERRA";
				this.equiparHerramienta("PALA");
				sender.displayClientMessage(Component.literal(this.getNombreCorto() + ": Excavando tierra" + sufijo), true);
				return;
			} else if (orden.contains("obsidiana") || orden.contains("odsidiana")) {
				this.tipoTrabajo = "OBSIDIANA";
				sender.displayClientMessage(Component.literal(this.getNombreCorto() + ": Buscando obsidiana" + sufijo), true);
			} else if (orden.contains("diamante")) {
				this.tipoTrabajo = "DIAMANTE";
				sender.displayClientMessage(Component.literal(this.getNombreCorto() + ": Buscando diamantes" + sufijo), true);
			} else if (orden.contains("hierro")) {
				this.tipoTrabajo = "HIERRO";
				sender.displayClientMessage(Component.literal(this.getNombreCorto() + ": Buscando hierro" + sufijo), true);
			} else if (orden.contains("carbon") || orden.contains("carbón")) {
				this.tipoTrabajo = "CARBON";
				sender.displayClientMessage(Component.literal(this.getNombreCorto() + ": Buscando carbón" + sufijo), true);
			} else if (orden.contains("oro")) {
				this.tipoTrabajo = "ORO";
				sender.displayClientMessage(Component.literal(this.getNombreCorto() + ": Buscando oro" + sufijo), true);
			} else {
				this.tipoTrabajo = "PIEDRA";
				sender.displayClientMessage(Component.literal(this.getNombreCorto() + ": Minando piedra" + sufijo), true);
			}
			this.equiparHerramienta("MINERIA");
		}
	}

	private void colocarEnFormacionMilitar(Player sender, int indice) {
		if (!(this.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		int columnas = 4;
		int fila = indice / columnas;
		int col = indice % columnas;

		float yawRad = (float) Math.toRadians(sender.getYRot());
		double frenteX = -Math.sin(yawRad);
		double frenteZ = Math.cos(yawRad);
		double derechaX = -frenteZ;
		double derechaZ = frenteX;

		double distFrente = 3.0D + (fila * 2.0D);
		double offsetLateral = (col - 1.5D) * 1.8D;

		double tx = sender.getX() + (frenteX * distFrente) + (derechaX * offsetLateral);
		double tz = sender.getZ() + (frenteZ * distFrente) + (derechaZ * offsetLateral);
		BlockPos base = BlockPos.containing(tx, sender.getY(), tz);

		if (this.getVehicle() != null) {
			this.stopRiding();
		}

		for (int dy = 2; dy >= -2; dy--) {
			BlockPos prueba = base.offset(0, dy, 0);
			if (serverLevel.getBlockState(prueba).isAir()
				&& serverLevel.getBlockState(prueba.above()).isAir()
				&& !serverLevel.getBlockState(prueba.below()).isAir()) {
				this.teleportTo(prueba.getX() + 0.5D, prueba.getY(), prueba.getZ() + 0.5D);
				this.setYRot(sender.getYRot());
				this.setYHeadRot(sender.getYRot());
				this.getNavigation().stop();
				return;
			}
		}
		this.teleportTo(tx, sender.getY(), tz);
		this.setYRot(sender.getYRot());
		this.setYHeadRot(sender.getYRot());
		this.getNavigation().stop();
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

		if (Math.abs(this.getHealth() - this.ultimaVidaMostrada) >= 0.5F) {
			this.actualizarNickDueno();
		}

		if (this.tickCount % 60 == 0) {
			GuardiaSistemas.aplicarHabilidadesPasivas(this);
		}
		GuardiaSistemas.verificarAlertasInteligentes(this);

		LivingEntity objetivo = this.getTarget();
		if (objetivo != null && this.esAliado(objetivo)) {
			this.setTarget(null);
			objetivo = null;
		}

		if (objetivo != null && objetivo.isAlive()) {
			ItemStack mano = this.getMainHandItem();
			if ((mano.is(ItemTags.PICKAXES) || mano.is(ItemTags.AXES) || mano.is(ItemTags.SHOVELS)) && !this.armaGuardada.isEmpty()) {
				this.equiparHerramienta("COMBATE");
			}
			if (this.getVehicle() instanceof AbstractHorse caballo && this.distanceToSqr(objetivo) > 16.0D) {
				caballo.getNavigation().moveTo(objetivo, 1.25D);
			}
		}

		// Recoger items del suelo automaticamente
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
						dueno.displayClientMessage(
							Component.literal(this.getNombreCorto() + ": ¡Mochila llena! Shift + clic derecho o escribe 'dame'"),
							true
						);
					}
				}
			}
		}

		// Escudo inteligente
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
				boolean esArquero = objetivo instanceof RangedAttackMob || objetivo.getMainHandItem().getItem() instanceof BowItem;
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

		// Comer pan automaticamente si le baja la vida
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

		// Etiqueta de nombre (Name Tag)
		if (stack.is(Items.NAME_TAG) && stack.has(DataComponents.CUSTOM_NAME)) {
			if (!this.level().isClientSide()) {
				if (this.duenoUuid == null) {
					this.setDueno(player);
				}
				Component nuevoNombre = stack.get(DataComponents.CUSTOM_NAME);
				if (nuevoNombre != null) {
					this.nombrePersonalizado = nuevoNombre.getString();
					this.actualizarNickDueno();
					stack.consume(1, player);
					player.displayClientMessage(Component.literal("Nombre asignado: " + this.nombrePersonalizado), true);
				}
			}
			return InteractionResult.SUCCESS;
		}

		// Shift + clic derecho: abrir mochila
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
					player.displayClientMessage(Component.literal("Ahora " + this.getNombreCorto() + " te sigue"), true);
				} else if (this.duenoUuid.equals(player.getUUID())) {
					this.tipoTrabajo = "NINGUNA";
					this.cantidadObjetivo = 0;
					this.cantidadRecolectada = 0;
					this.quieto = !this.quieto;
					this.modoFormacion = false;
					this.getNavigation().stop();
					this.equiparHerramienta("COMBATE");
					player.displayClientMessage(
						Component.literal(this.getNombreCorto() + (this.quieto ? ": Vigilando este punto" : ": Siguiéndote")),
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

			if (esArmadura) {
				ItemStack anterior = this.getItemBySlot(slot);
				ItemStack nuevaPieza = stack.copyWithCount(1);
				if (this.nivel >= 30 && !this.rangoMilitar.equals("CAPITAN")) {
					GuardiaSistemas.encantarPiezaArmaduraNv30(this.level(), nuevaPieza);
				}
				this.setItemSlot(slot, nuevaPieza);
				stack.consume(1, player);
				if (!anterior.isEmpty()) {
					this.spawnAtLocation((ServerLevel) this.level(), anterior);
				}
				return InteractionResult.SUCCESS;
			}

			if (esEspada || esArco || esBallesta || esArmaExtra) {
				if (this.rangoMilitar.equals("CAPITAN") && this.nivel >= 30 && GuardiaSistemas.esEspadaLegendaria(this.armaGuardada)) {
					player.displayClientMessage(
						Component.literal("El Capitán Nv. 30 no abandona su Espada Legendaria."),
						true
					);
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
		if (this.metaBallesta == null) {
			this.metaBallesta = new RangedCrossbowAttackGoal<>(this, 1.0D, 15.0F);
		}
		if (this.metaCuerpoACuerpo == null) {
			this.metaCuerpoACuerpo = new MeleeAttackGoal(this, 1.15D, false);
		}

		this.goalSelector.removeGoal(this.metaArco);
		this.goalSelector.removeGoal(this.metaBallesta);
		this.goalSelector.removeGoal(this.metaCuerpoACuerpo);

		ItemStack mano = this.getMainHandItem();
		if (mano.getItem() instanceof CrossbowItem) {
			this.goalSelector.addGoal(2, this.metaBallesta);
		} else if (mano.getItem() instanceof BowItem) {
			this.goalSelector.addGoal(2, this.metaArco);
		} else {
			this.goalSelector.addGoal(2, this.metaCuerpoACuerpo);
		}
	}

	@Override
	public void setChargingCrossbow(boolean charging) {
		this.entityData.set(DATA_IS_CHARGING_CROSSBOW, charging);
	}

	@Override
	public void onCrossbowAttackPerformed() {
		this.noActionTime = 0;
	}

	@Override
	public void performRangedAttack(LivingEntity objetivo, float fuerza) {
		ItemStack mano = this.getMainHandItem();
		if (mano.getItem() instanceof CrossbowItem) {
			ItemStack proyectil = new ItemStack(Items.ARROW);
			var flecha = ProjectileUtil.getMobArrow(this, proyectil, fuerza, mano);
			double dx = objetivo.getX() - this.getX();
			double dy = objetivo.getY(0.3333333333333333D) - flecha.getY();
			double dz = objetivo.getZ() - this.getZ();
			double distancia = Math.sqrt(dx * dx + dz * dz);
			flecha.shoot(dx, dy + distancia * 0.2D, dz, 1.6F, 6.0F);
			this.playSound(SoundEvents.CROSSBOW_SHOOT, 1.0F, 1.0F);
			this.level().addFreshEntity(flecha);
			mano.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY);
			return;
		}

		ItemStack arco = this.getItemInHand(ProjectileUtil.getWeaponHoldingHand(this, Items.BOW));
		ItemStack flechaItem = this.getProjectile(arco);
		var flecha = ProjectileUtil.getMobArrow(this, flechaItem, fuerza, arco);

		double dx = objetivo.getX() - this.getX();
		double dy = objetivo.getY(0.3333333333333333D) - flecha.getY();
		double dz = objetivo.getZ() - this.getZ();
		double distancia = Math.sqrt(dx * dx + dz * dz);

		flecha.shoot(dx, dy + distancia * 0.2D, dz, 1.6F, 8.0F);
		this.playSound(SoundEvents.SKELETON_SHOOT, 1.0F, 1.0F);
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
		output.putString("RangoMilitar", this.rangoMilitar);
		output.putInt("NumeroGuardia", this.numeroGuardia);
		if (this.nombrePersonalizado != null && !this.nombrePersonalizado.isEmpty()) {
			output.putString("NombrePersonalizado", this.nombrePersonalizado);
		}
		output.putInt("Nivel", this.nivel);
		output.putInt("XpActual", this.xpActual);
		output.putBoolean("Quieto", this.quieto);
		output.putBoolean("ModoFormacion", this.modoFormacion);
		output.putInt("IndiceFormacion", this.indiceFormacion);
		output.putInt("PanesGuardados", this.panesGuardados);
		output.putString("TipoTrabajo", this.tipoTrabajo);
		output.putInt("CantidadObjetivo", this.cantidadObjetivo);
		output.putInt("CantidadRecolectada", this.cantidadRecolectada);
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
		this.rangoMilitar = input.getStringOr("RangoMilitar", "SOLDADO");
		this.numeroGuardia = input.getIntOr("NumeroGuardia", 1);
		this.nombrePersonalizado = input.getStringOr("NombrePersonalizado", "");
		this.nivel = Math.max(1, Math.min(30, input.getIntOr("Nivel", 1)));
		this.xpActual = input.getIntOr("XpActual", 0);
		this.quieto = input.getBooleanOr("Quieto", false);
		this.modoFormacion = input.getBooleanOr("ModoFormacion", false);
		this.indiceFormacion = input.getIntOr("IndiceFormacion", 0);
		this.panesGuardados = input.getIntOr("PanesGuardados", 0);
		this.tipoTrabajo = input.getStringOr("TipoTrabajo", "NINGUNA");
		this.cantidadObjetivo = input.getIntOr("CantidadObjetivo", 0);
		this.cantidadRecolectada = input.getIntOr("CantidadRecolectada", 0);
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
