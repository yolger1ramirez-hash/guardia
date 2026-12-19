package com.yolger.guardia.entity;

import com.yolger.guardia.TemplateMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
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
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

public class AldeanoGuardiaEntity extends PathfinderMob implements RangedAttackMob {
	public UUID duenoUUID;
	public String nombreDueno = "";
	public String nombrePropio = "Guardia";
	public int numeroGuardia = 1;
	public String rangoMilitar = "SOLDADO";
	public boolean quieto = false;
	public boolean modoPatrulla = false;
	public BlockPos centroPatrulla = null;
	public String modoTrabajo = "NINGUNO";
	public int metaBloques = 0;
	public int bloquesRecolectados = 0;
	public String nombreObjetivoJugador = "";
	public final SimpleContainer mochila = new SimpleContainer(27);

	public int nivel = 1;
	public int xpActual = 0;
	public int enemigosAbatidos = 0;
	public int mineralesMinadosTotal = 0;
	public ItemStack armaGuardada = ItemStack.EMPTY;

	private int cooldownComida = 0;
	private int cooldownCaza = 0;
	private int cooldownSaltoCritico = 0;
	private int cooldownCamaraderia = 0;
	private boolean anuncioNocheHecho = false;
	private boolean anuncioLluviaHecho = false;
	private boolean sinComidaAvisado = false;

	private MeleeAttackGoal metaCuerpoACuerpo;
	private RangedAttackGoal metaDistancia;
	private boolean usandoDistancia = false;

	public AldeanoGuardiaEntity(EntityType<? extends PathfinderMob> type, Level level) {
		super(type, level);
		this.setCanPickUpLoot(true);
		if (this.getNavigation() instanceof GroundPathNavigation nav) {
			nav.setCanOpenDoors(true);
			nav.setCanPassDoors(true);
		}
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Mob.createMobAttributes()
			.add(Attributes.MAX_HEALTH, 30.0D)
			.add(Attributes.MOVEMENT_SPEED, 0.34D)
			.add(Attributes.ATTACK_DAMAGE, 4.0D)
			.add(Attributes.FOLLOW_RANGE, 64.0D)
			.add(Attributes.ARMOR, 2.0D)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.35D);
	}

	public void setDueno(Player player) {
		this.duenoUUID = player.getUUID();
		this.nombreDueno = player.getName().getString();
		this.actualizarNombreVisible();
	}

	public void setNombrePropio(String nombre) {
		this.nombrePropio = nombre;
		this.actualizarNombreVisible();
	}

	public String getNombrePropio() {
		if (this.hasCustomName() && this.getCustomName() != null) {
			String raw = this.getCustomName().getString();
			if (!raw.contains("[Nv.")) {
				this.nombrePropio = raw;
			}
		}
		return this.nombrePropio;
	}

	public void setNumeroGuardia(int numero) {
		this.numeroGuardia = Math.max(1, numero);
		this.actualizarNombreVisible();
	}

	public void setRangoMilitar(String rango) {
		this.rangoMilitar = rango;
		GuardiaSistemas.aplicarAtributosPorNivel(this);
		this.actualizarNombreVisible();
	}

	public String getTituloRango() {
		return switch (this.rangoMilitar) {
			case "CAPITAN" -> "Capitán";
			case "GENERAL" -> "General";
			case "SUBGENERAL" -> "Subgeneral";
			default -> "Soldado";
		};
	}

	public String getPrefijoChat() {
		return "§6[" + this.getTituloRango() + " " + this.getNombrePropio() + "]: §f";
	}

	public void actualizarNombreVisible() {
		int vidaActual = Math.max(0, (int) Math.ceil(this.getHealth()));
		int vidaMax = (int) Math.ceil(this.getMaxHealth());
		String colorRango = switch (this.rangoMilitar) {
			case "CAPITAN" -> "§6";
			case "GENERAL" -> "§b";
			case "SUBGENERAL" -> "§a";
			default -> "§f";
		};
		String texto = colorRango + this.getTituloRango() + " " + this.getNombrePropio()
			+ " §e[Nv." + this.nivel + "] §c❤" + vidaActual + "/" + vidaMax;
		this.setCustomName(Component.literal(texto));
		this.setCustomNameVisible(true);
	}

	public void ganarExperiencia(int cantidad) {
		if (this.level().isClientSide() || cantidad <= 0) return;
		this.xpActual += cantidad;
		boolean subio = false;
		while (this.nivel < 30 && this.xpActual >= GuardiaSistemas.xpParaSiguienteNivel(this.nivel)) {
			this.xpActual -= GuardiaSistemas.xpParaSiguienteNivel(this.nivel);
			this.nivel++;
			subio = true;
			GuardiaSistemas.aplicarAtributosPorNivel(this);
			this.heal(4.0F);
		}
		if (subio) {
			GuardiaSistemas.revisarRecompensasNivel30(this);
			this.level().playSound(null, this.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 0.9F, 1.1F);
			if (this.level() instanceof ServerLevel sl) {
				sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, this.getX(), this.getY() + 1.5D, this.getZ(), 15, 0.5D, 0.5D, 0.5D, 0.1D);
				this.intentarFelicitacionCompanero(sl);
			}
			Player dueno = this.getDuenoPlayer();
			if (dueno != null) {
				dueno.displayClientMessage(Component.literal(this.getPrefijoChat() + "¡Subí al §aNivel " + this.nivel + "§f!"), false);
			}
		}
		this.actualizarNombreVisible();
	}

	private void intentarFelicitacionCompanero(ServerLevel sl) {
		if (this.cooldownCamaraderia > 0 || this.duenoUUID == null) return;
		List<AldeanoGuardiaEntity> cercanos = sl.getEntitiesOfClass(
			AldeanoGuardiaEntity.class,
			this.getBoundingBox().inflate(18.0D),
			g -> g != this && g.isAlive() && this.duenoUUID.equals(g.duenoUUID)
		);
		if (!cercanos.isEmpty()) {
			AldeanoGuardiaEntity amigo = cercanos.get(this.random.nextInt(cercanos.size()));
			Player dueno = this.getDuenoPlayer();
			if (dueno != null) {
				dueno.displayClientMessage(Component.literal(amigo.getPrefijoChat() + "¡Felicidades por ese Nivel " + this.nivel + ", " + this.getNombrePropio() + "!"), false);
				this.cooldownCamaraderia = 400;
			}
		}
	}

	public Player getDuenoPlayer() {
		if (this.duenoUUID == null || !(this.level() instanceof ServerLevel sl)) return null;
		return sl.getServer().getPlayerList().getPlayer(this.duenoUUID);
	}

	public boolean esAliado(Entity entidad) {
		if (entidad == null) return false;
		if (entidad == this) return true;
		if (entidad instanceof Player p && this.duenoUUID != null && this.duenoUUID.equals(p.getUUID())) {
			return true;
		}
		if (entidad instanceof AldeanoGuardiaEntity otro) {
			return this.duenoUUID != null && this.duenoUUID.equals(otro.duenoUUID);
		}
		return false;
	}

	@Override
	protected void registerGoals() {
		this.metaCuerpoACuerpo = new MeleeAttackGoal(this, 1.25D, true);
		this.metaDistancia = new RangedAttackGoal(this, 1.1D, 22, 18.0F);

		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new OpenDoorGoal(this, true));
		this.goalSelector.addGoal(2, this.metaCuerpoACuerpo);
		this.goalSelector.addGoal(3, new GuardiaMetas.TrabajarGoal(this));
		this.goalSelector.addGoal(4, new GuardiaMetas.PatrullarZonaGoal(this));
		this.goalSelector.addGoal(5, new GuardiaMetas.SeguirDuenoGoal(this, 1.2D, 4.0F, 2.0F));
		this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8D));
		this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0F));
		this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new GuardiaMetas.DefenderDuenoGoal(this));
		this.targetSelector.addGoal(2, new GuardiaMetas.AyudarDuenoGoal(this));
		this.targetSelector.addGoal(3, new GuardiaMetas.RelevoCompaneroGoal(this));
		this.targetSelector.addGoal(4, new HurtByTargetGoal(this, AldeanoGuardiaEntity.class).setAlertOthers());
		this.targetSelector.addGoal(5, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
			(target, level) -> !this.nombreObjetivoJugador.isEmpty() && target.getName().getString().equalsIgnoreCase(this.nombreObjetivoJugador)));
		this.targetSelector.addGoal(6, new NearestAttackableTargetGoal<>(this, Monster.class, 10, true, false,
			(target, level) -> !(target instanceof Creeper) || this.nivel >= 8));
		this.targetSelector.addGoal(7, new GuardiaMetas.CazarAnimalesGoal(this));
	}

	@Override
	public void aiStep() {
		super.aiStep();
		if (this.level().isClientSide()) return;

		if (this.cooldownComida > 0) this.cooldownComida--;
		if (this.cooldownCaza > 0) this.cooldownCaza--;
		if (this.cooldownSaltoCritico > 0) this.cooldownSaltoCritico--;
		if (this.cooldownCamaraderia > 0) this.cooldownCamaraderia--;

		if (this.tickCount % 10 == 0) {
			this.actualizarEstiloCombate();
			this.recogerItemsCercanos();
			this.revisarCuracionTactica();
			this.actualizarNombreVisible();
		}

		if (this.tickCount % 40 == 0) {
			GuardiaSistemas.aplicarHabilidadesPasivas(this);
			GuardiaSistemas.verificarAlertasInteligentes(this);
			this.verificarAlertasAmbientalesYComida();
		}

		this.ejecutarTacticasDeCombate();
	}

	private void ejecutarTacticasDeCombate() {
		LivingEntity objetivo = this.getTarget();
		if (objetivo == null || !objetivo.isAlive()) return;

		double distSq = this.distanceToSqr(objetivo);

		// Evasión táctica si un Creeper está a punto de explotar
		if (objetivo instanceof Creeper creeper && creeper.getSwellDir() > 0 && distSq < 25.0D) {
			Vec3 huida = this.position().subtract(creeper.position()).normalize();
			this.getNavigation().moveTo(this.getX() + huida.x * 6.0D, this.getY(), this.getZ() + huida.z * 6.0D, 1.35D);
			return;
		}

		// Kiting inteligente con arco/ballesta si el enemigo está muy cerca
		if (this.usandoDistancia && distSq < 20.0D) {
			Vec3 retroceso = this.position().subtract(objetivo.position()).normalize();
			this.getNavigation().moveTo(this.getX() + retroceso.x * 5.0D, this.getY(), this.getZ() + retroceso.z * 5.0D, 1.25D);
			this.getLookControl().setLookAt(objetivo, 30.0F, 30.0F);
			return;
		}

		// Golpes críticos con salto en pelea cuerpo a cuerpo
		if (!this.usandoDistancia && distSq <= 12.0D && this.onGround() && this.cooldownSaltoCritico <= 0) {
			this.jumpFromGround();
			this.cooldownSaltoCritico = 35;
		}
	}

	private void verificarAlertasAmbientalesYComida() {
		Player dueno = this.getDuenoPlayer();
		if (dueno == null) return;

		if (this.rangoMilitar.equals("CAPITAN")) {
			long hora = this.level().getDayTime() % 24000L;
			if (hora >= 13000L && hora <= 23000L) {
				if (!this.anuncioNocheHecho) {
					this.anuncioNocheHecho = true;
					dueno.displayClientMessage(Component.literal(this.getPrefijoChat() + "Cae la noche, " + this.nombreDueno + ". Mantendremos las armas listas."), false);
				}
			} else {
				this.anuncioNocheHecho = false;
			}

			if (this.level().isRaining()) {
				if (!this.anuncioLluviaHecho) {
					this.anuncioLluviaHecho = true;
					dueno.displayClientMessage(Component.literal(this.getPrefijoChat() + "Empezó a llover. Ten cuidado con los esqueletos y tridentes."), false);
				}
			} else {
				this.anuncioLluviaHecho = false;
			}
		}

		int panes = this.contarComidaEnMochila();
		if (panes == 0) {
			if (!this.sinComidaAvisado) {
				this.sinComidaAvisado = true;
				dueno.displayClientMessage(Component.literal(this.getPrefijoChat() + "Jefe, me quedé sin pan en la mochila."), false);
			}
		} else {
			this.sinComidaAvisado = false;
		}
	}

	private void actualizarEstiloCombate() {
		ItemStack mano = this.getMainHandItem();
		boolean esArcoOBallesta = mano.getItem() instanceof BowItem || mano.getItem() instanceof CrossbowItem;
		if (esArcoOBallesta && !this.usandoDistancia) {
			this.goalSelector.removeGoal(this.metaCuerpoACuerpo);
			this.goalSelector.addGoal(2, this.metaDistancia);
			this.usandoDistancia = true;
		} else if (!esArcoOBallesta && this.usandoDistancia) {
			this.goalSelector.removeGoal(this.metaDistancia);
			this.goalSelector.addGoal(2, this.metaCuerpoACuerpo);
			this.usandoDistancia = false;
		}
	}

	private void revisarCuracionTactica() {
		if (this.cooldownComida > 0 || this.getHealth() >= this.getMaxHealth() - 2.0F) return;
		for (int i = 0; i < this.mochila.getContainerSize(); i++) {
			ItemStack st = this.mochila.getItem(i);
			if (!st.isEmpty() && st.has(DataComponents.FOOD)) {
				st.shrink(1);
				this.heal(6.0F);
				this.cooldownComida = 50;
				this.level().playSound(null, this.blockPosition(), SoundEvents.GENERIC_EAT.value(), SoundSource.NEUTRAL, 0.8F, 1.0F);
				if (this.level() instanceof ServerLevel sl) {
					sl.sendParticles(ParticleTypes.HEART, this.getX(), this.getY() + 1.6D, this.getZ(), 4, 0.3D, 0.3D, 0.3D, 0.05D);
				}
				break;
			}
		}
	}

	private void recogerItemsCercanos() {
		List<ItemEntity> items = this.level().getEntitiesOfClass(ItemEntity.class, this.getBoundingBox().inflate(3.5D), ItemEntity::isAlive);
		for (ItemEntity itemEntity : items) {
			ItemStack stack = itemEntity.getItem();
			if (stack.isEmpty()) continue;
			if (this.intentarAutoEquipar(stack)) {
				itemEntity.discard();
				continue;
			}
			ItemStack sobrante = this.mochila.addItem(stack.copy());
			if (sobrante.isEmpty()) {
				itemEntity.discard();
			} else {
				itemEntity.setItem(sobrante);
			}
		}
	}

	private boolean intentarAutoEquipar(ItemStack stack) {
		if (stack.getItem() instanceof ShieldItem && this.getOffhandItem().isEmpty()) {
			this.setItemSlot(EquipmentSlot.OFFHAND, stack.copy());
			return true;
		}
		EquipmentSlot slot = this.getEquipmentSlotForItem(stack);
		if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR) {
			ItemStack actual = this.getItemBySlot(slot);
			if (actual.isEmpty()) {
				ItemStack pieza = stack.copy();
				if (this.nivel >= 30) {
					GuardiaSistemas.encantarPiezaArmaduraNv30(this.level(), pieza);
				}
				this.setItemSlot(slot, pieza);
				return true;
			}
		}
		if (this.getMainHandItem().isEmpty() && (stack.is(ItemTags.SWORDS) || stack.is(ItemTags.PICKAXES) || stack.is(ItemTags.AXES) || stack.getItem() instanceof BowItem || stack.getItem() instanceof CrossbowItem)) {
			this.setItemSlot(EquipmentSlot.MAINHAND, stack.copy());
			return true;
		}
		return false;
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		boolean golpeo = super.doHurtTarget(level, target);
		if (golpeo && target instanceof LivingEntity vivo) {
			GuardiaSistemas.ejecutarGolpeSismico(this, vivo);
			if (!vivo.isAlive()) {
				this.enemigosAbatidos++;
				this.ganarExperiencia(vivo instanceof Monster ? 15 : 5);
				if (vivo instanceof Creeper && this.cooldownCamaraderia <= 0 && this.duenoUUID != null) {
					List<AldeanoGuardiaEntity> amigos = level.getEntitiesOfClass(
						AldeanoGuardiaEntity.class,
						this.getBoundingBox().inflate(16.0D),
						g -> g != this && g.isAlive() && this.duenoUUID.equals(g.duenoUUID)
					);
					if (!amigos.isEmpty()) {
						Player dueno = this.getDuenoPlayer();
						if (dueno != null) {
							dueno.displayClientMessage(Component.literal(amigos.get(0).getPrefijoChat() + "¡Bien abatido ese Creeper, " + this.getNombrePropio() + "!"), false);
							this.cooldownCamaraderia = 300;
						}
					}
				}
			}
		}
		return golpeo;
	}

	@Override
	public void performRangedAttack(LivingEntity target, float velocity) {
		ItemStack arma = this.getMainHandItem();
		ItemStack flecha = new ItemStack(Items.ARROW);
		AbstractArrow proyectil = ProjectileUtil.getMobArrow(this, flecha, velocity, arma);
		double dx = target.getX() - this.getX();
		double dy = target.getY(0.3333333333333333D) - proyectil.getY();
		double dz = target.getZ() - this.getZ();
		double dist = Math.sqrt(dx * dx + dz * dz);
		proyectil.shoot(dx, dy + dist * 0.2D, dz, 1.6F, (float) (14 - this.level().getDifficulty().getId() * 4));
		this.playSound(SoundEvents.SKELETON_SHOOT, 1.0F, 1.0F / (this.getRandom().nextFloat() * 0.4F + 0.8F));
		this.level().addFreshEntity(proyectil);
	}

	@Override
	public InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (this.level().isClientSide()) return InteractionResult.SUCCESS;
		if (this.duenoUUID != null && !this.duenoUUID.equals(player.getUUID())) {
			player.displayClientMessage(Component.literal("§cEste guardia pertenece a " + this.nombreDueno + "."), true);
			return InteractionResult.FAIL;
		}
		if (this.duenoUUID == null) {
			this.setDueno(player);
		}

		ItemStack enMano = player.getItemInHand(hand);
		if (player.isShiftKeyDown()) {
			player.openMenu(new MenuProvider() {
				@Override
				public Component getDisplayName() {
					return Component.literal("Mochila de " + AldeanoGuardiaEntity.this.getTituloRango() + " " + AldeanoGuardiaEntity.this.getNombrePropio());
				}

				@Override
				public AbstractContainerMenu createMenu(int id, Inventory inv, Player p) {
					return ChestMenu.threeRows(id, inv, AldeanoGuardiaEntity.this.mochila);
				}
			});
			return InteractionResult.CONSUME;
		}

		if (!enMano.isEmpty()) {
			if (enMano.is(Items.SADDLE) && this.getVehicle() == null) {
				List<AbstractHorse> caballos = this.level().getEntitiesOfClass(AbstractHorse.class, this.getBoundingBox().inflate(6.0D), c -> c.isAlive() && !c.isVehicle());
				if (!caballos.isEmpty()) {
					this.startRiding(caballos.get(0), true, true);
					player.displayClientMessage(Component.literal(this.getPrefijoChat() + "¡Montado y listo!"), false);
					return InteractionResult.CONSUME;
				}
			}

			if (this.intentarAutoEquipar(enMano)) {
				if (!player.getAbilities().instabuild) enMano.shrink(1);
				this.playSound(SoundEvents.ARMOR_EQUIP_IRON.value(), 1.0F, 1.0F);
				return InteractionResult.CONSUME;
			}

			ItemStack sobrante = this.mochila.addItem(enMano.copy());
			if (sobrante.getCount() != enMano.getCount()) {
				if (!player.getAbilities().instabuild) player.setItemInHand(hand, sobrante);
				player.displayClientMessage(Component.literal(this.getPrefijoChat() + "Guardado en mi mochila."), true);
				return InteractionResult.CONSUME;
			}
		}

		this.quieto = !this.quieto;
		this.modoPatrulla = false;
		if (this.quieto) {
			this.getNavigation().stop();
			player.displayClientMessage(Component.literal(this.getPrefijoChat() + "Manteniendo posición firme."), false);
		} else {
			player.displayClientMessage(Component.literal(this.getPrefijoChat() + "En movimiento, te sigo."), false);
		}
		return InteractionResult.CONSUME;
	}

	public boolean procesarOrdenDesdeChat(Player player, String mensajeOriginal) {
		if (this.duenoUUID == null || !this.duenoUUID.equals(player.getUUID())) return false;

		String limpio = normalizarTexto(mensajeOriginal);
		if (limpio.isEmpty()) return false;

		ResultadoDestinatario dest = analizarDestinatarios(limpio);
		if (!dest.aplicaAEsteGuardia) return false;

		String orden = dest.textoRestante.trim();
		if (orden.isEmpty()) {
			player.displayClientMessage(Component.literal(this.getPrefijoChat() + "¿Sí, " + this.nombreDueno + "? Dime qué necesitas."), false);
			return true;
		}

		// Soporte para frases compuestas con conectores ("donde estas y que haces")
		String[] segmentos = orden.split("\s+(?:y|tambien|ademas)\s+|,\s*");
		boolean respondioAlgo = false;
		List<String> respuestasChat = new ArrayList<>();

		for (String seg : segmentos) {
			String parte = seg.trim();
			if (parte.isEmpty()) continue;

			if (ejecutarComandoTactico(player, parte, respuestasChat)) {
				respondioAlgo = true;
			} else if (responderDialogoOEstructura(player, parte, respuestasChat)) {
				respondioAlgo = true;
			}
		}

		if (respondioAlgo && !respuestasChat.isEmpty()) {
			player.displayClientMessage(Component.literal(this.getPrefijoChat() + String.join(" ", respuestasChat)), false);
		}
		return respondioAlgo;
	}

	private boolean ejecutarComandoTactico(Player player, String orden, List<String> respuestas) {
		if (orden.equals("ven") || orden.equals("ven aqui") || orden.equals("acercate")) {
			this.quieto = false;
			this.modoPatrulla = false;
			this.modoTrabajo = "NINGUNO";
			this.getNavigation().stop();
			this.teleportTo(player.getX() + (this.random.nextDouble() - 0.5D) * 2.0D, player.getY(), player.getZ() + (this.random.nextDouble() - 0.5D) * 2.0D);
			respuestas.add("¡Aquí estoy!");
			return true;
		}

		if (orden.equals("para") || orden.equals("quieto") || orden.equals("alto") || orden.equals("detente")) {
			this.quieto = true;
			this.modoPatrulla = false;
			this.modoTrabajo = "NINGUNO";
			this.setTarget(null);
			this.getNavigation().stop();
			respuestas.add("Alto total, mantengo posición.");
			return true;
		}

		if (orden.equals("sigueme") || orden.equals("adelante") || orden.equals("escolta")) {
			this.quieto = false;
			this.modoPatrulla = false;
			this.modoTrabajo = "NINGUNO";
			this.nombreObjetivoJugador = "";
			this.getNavigation().stop();
			respuestas.add("¡Te cubro las espaldas!");
			return true;
		}

		if (orden.equals("patrulla") || orden.equals("vigila") || orden.equals("ronda")) {
			this.quieto = false;
			this.modoPatrulla = true;
			this.modoTrabajo = "NINGUNO";
			this.centroPatrulla = player.blockPosition();
			this.getNavigation().stop();
			respuestas.add("Iniciando ronda de patrulla por la zona.");
			return true;
		}

		if (orden.equals("formacion") || orden.equals("formarse") || orden.equals("fila")) {
			this.colocarEnFormacionMilitar(player);
			respuestas.add("¡En formación firme!");
			return true;
		}

		if (orden.startsWith("ataca ")) {
			String objetivo = orden.substring(6).trim();
			this.quieto = false;
			this.modoPatrulla = false;
			this.modoTrabajo = "NINGUNO";
			this.nombreObjetivoJugador = objetivo;
			this.getNavigation().stop();
			respuestas.add("¡Objetivo fijado: " + objetivo + "!");
			return true;
		}

		if (orden.startsWith("mina") || orden.startsWith("pica") || orden.startsWith("busca")) {
			int cantidad = extraerCantidad(orden);
			String mat = detectarMaterialMineria(orden);
			this.quieto = false;
			this.modoPatrulla = false;
			this.modoTrabajo = mat;
			this.metaBloques = cantidad;
			this.bloquesRecolectados = 0;
			this.getNavigation().stop();
			this.equiparHerramientaParaTrabajo(true);
			String txtCant = cantidad > 0 ? " (" + cantidad + " bloques)" : "";
			respuestas.add("¡Voy a minar " + mat.toLowerCase(Locale.ROOT) + txtCant + "!");
			return true;
		}

		if (orden.startsWith("tala") || orden.startsWith("corta madera") || orden.startsWith("madera")) {
			int cantidad = extraerCantidad(orden);
			this.quieto = false;
			this.modoPatrulla = false;
			this.modoTrabajo = "MADERA";
			this.metaBloques = cantidad;
			this.bloquesRecolectados = 0;
			this.getNavigation().stop();
			this.equiparHerramientaParaTrabajo(false);
			String txtCant = cantidad > 0 ? " (" + cantidad + " troncos)" : "";
			respuestas.add("¡Voy a talar madera" + txtCant + "!");
			return true;
		}

		if (orden.startsWith("caza") || orden.equals("comida")) {
			this.quieto = false;
			this.modoPatrulla = false;
			this.modoTrabajo = "CAZA";
			this.getNavigation().stop();
			respuestas.add("¡Salgo a cazar animales para conseguir comida!");
			return true;
		}

		return false;
	}

	private boolean responderDialogoOEstructura(Player player, String pregunta, List<String> respuestas) {
		// 1. Búsqueda de estructuras en el mundo
		if (pregunta.contains("donde queda") || pregunta.contains("donde hay") || pregunta.contains("donde esta")
			|| pregunta.contains("busca") || pregunta.contains("encuentra")) {
			TagKey<Structure> tagEstructura = detectarEstructuraPedida(pregunta);
			String nombreEstructura = nombreLegibleEstructura(pregunta);
			if (tagEstructura != null && this.level() instanceof ServerLevel sl) {
				BlockPos hallada = sl.findNearestMapStructure(tagEstructura, this.blockPosition(), 100, false);
				if (hallada != null) {
					int dist = (int) Math.sqrt(this.blockPosition().distSqr(hallada));
					String rumbo = calcularPuntoCardinal(this.blockPosition(), hallada);
					respuestas.add("Mi mapa marca una §a" + nombreEstructura + "§f a §e" + dist + " bloques§f hacia el §b" + rumbo + "§f (X: " + hallada.getX() + ", Z: " + hallada.getZ() + ").");
				} else {
					respuestas.add("Negativo, no sé dónde queda ninguna " + nombreEstructura + " en esta dimensión ni tengo rastro en mi mapa.");
				}
				return true;
			}
		}

		// 2. Ubicación y distancia
		if (pregunta.contains("donde estas") || pregunta.contains("ubicacion") || pregunta.contains("coordenadas")) {
			int dist = (int) this.distanceTo(player);
			respuestas.add("Estoy a §e" + dist + " bloques§f de ti, en §bX:" + this.getBlockX() + " Y:" + this.getBlockY() + " Z:" + this.getBlockZ() + "§f.");
			return true;
		}

		// 3. Qué está haciendo
		if (pregunta.contains("que haces") || pregunta.contains("trabajo") || pregunta.contains("cuanto llevas")) {
			if (!this.modoTrabajo.equals("NINGUNO")) {
				String prog = this.metaBloques > 0 ? " (" + this.bloquesRecolectados + "/" + this.metaBloques + ")" : " (" + this.bloquesRecolectados + " recolectados)";
				respuestas.add("Estoy trabajando en §e" + this.modoTrabajo + prog + "§f.");
			} else if (this.modoPatrulla) {
				respuestas.add("Estoy patrullando y vigilando el perímetro.");
			} else if (this.quieto) {
				respuestas.add("Estoy firme manteniendo mi posición.");
			} else {
				respuestas.add("Estoy escoltándote y atento a cualquier amenaza.");
			}
			return true;
		}

		// 4. Salud, reporte y estado
		if (pregunta.contains("como estas") || pregunta.contains("reporte") || pregunta.contains("vida") || pregunta.contains("estado")) {
			int hp = (int) Math.ceil(this.getHealth());
			int max = (int) Math.ceil(this.getMaxHealth());
			respuestas.add("Estoy al §c" + hp + "/" + max + " HP§f (Nivel " + this.nivel + "), con " + this.contarComidaEnMochila() + " panes en la mochila.");
			return true;
		}

		// 5. Historia / hazañas / memoria
		if (pregunta.contains("historia") || pregunta.contains("hecho") || pregunta.contains("hazanas") || pregunta.contains("cuantos mataste")) {
			respuestas.add("Llevo §c" + this.enemigosAbatidos + " monstruos abatidos§f y §b" + this.mineralesMinadosTotal + " minerales extraídos§f desde que me reclutaste.");
			return true;
		}

		// 6. Inventario / equipo
		if (pregunta.contains("que llevas") || pregunta.contains("que tienes") || pregunta.contains("inventario") || pregunta.contains("arma") || pregunta.contains("pan")) {
			String arma = this.getMainHandItem().isEmpty() ? "mis puños" : this.getMainHandItem().getHoverName().getString();
			respuestas.add("Llevo §e" + arma + "§f y guardo §a" + this.contarComidaEnMochila() + " panes§f en mi mochila.");
			return true;
		}

		// 7. Saludos y charla social
		if (pregunta.contains("hola") || pregunta.contains("buenos dias") || pregunta.contains("buenas tardes") || pregunta.contains("buenas noches")) {
			respuestas.add("¡Saludos, " + this.nombreDueno + "! Listo para recibir tus órdenes.");
			return true;
		}

		if (pregunta.contains("gracias") || pregunta.contains("buen trabajo") || pregunta.contains("eres el mejor") || pregunta.contains("genial")) {
			respuestas.add("¡Es un honor servir en tu escuadrón, jefe!");
			return true;
		}

		if (pregunta.contains("quien eres") || pregunta.contains("tu nombre") || pregunta.contains("rango")) {
			respuestas.add("Soy el §6" + this.getTituloRango() + " " + this.getNombrePropio() + "§f, Nivel " + this.nivel + ", leal únicamente a " + this.nombreDueno + ".");
			return true;
		}

		if (pregunta.contains("peligro") || pregunta.contains("monstruos") || pregunta.contains("enemigos")) {
			List<Monster> hostiles = this.level().getEntitiesOfClass(Monster.class, this.getBoundingBox().inflate(24.0D), LivingEntity::isAlive);
			if (hostiles.isEmpty()) {
				respuestas.add("Área despejada, no detecto monstruos cerca.");
			} else {
				respuestas.add("¡Alerta! Detecto §c" + hostiles.size() + " enemigos§f en un radio de 24 bloques.");
			}
			return true;
		}

		return false;
	}

	private void colocarEnFormacionMilitar(Player player) {
		this.quieto = true;
		this.modoPatrulla = false;
		this.modoTrabajo = "NINGUNO";
		this.getNavigation().stop();

		if (!(this.level() instanceof ServerLevel sl) || this.duenoUUID == null) return;
		List<AldeanoGuardiaEntity> escuadron = new ArrayList<>();
		for (Entity e : sl.getAllEntities()) {
			if (e instanceof AldeanoGuardiaEntity g && g.isAlive() && this.duenoUUID.equals(g.duenoUUID)) {
				escuadron.add(g);
			}
		}
		int idx = escuadron.indexOf(this);
		if (idx < 0) idx = 0;

		int columnas = 4;
		int fila = idx / columnas;
		int col = idx % columnas;

		float yawRad = (float) Math.toRadians(player.getYRot());
		double frenteX = -Math.sin(yawRad);
		double frenteZ = Math.cos(yawRad);
		double derX = -frenteZ;
		double derZ = frenteX;

		double offsetFrente = 3.0D + (fila * 2.0D);
		double offsetLado = (col - 1.5D) * 2.0D;

		double destX = player.getX() + frenteX * offsetFrente + derX * offsetLado;
		double destZ = player.getZ() + frenteZ * offsetFrente + derZ * offsetLado;
		this.teleportTo(destX, player.getY(), destZ);
		this.setYRot(player.getYRot());
		this.setYHeadRot(player.getYRot());
	}

	public void equiparHerramientaParaTrabajo(boolean esMineria) {
		ItemStack actual = this.getMainHandItem();
		if (esMineria && actual.is(ItemTags.PICKAXES)) return;
		if (!esMineria && actual.is(ItemTags.AXES)) return;

		for (int i = 0; i < this.mochila.getContainerSize(); i++) {
			ItemStack st = this.mochila.getItem(i);
			if ((esMineria && st.is(ItemTags.PICKAXES)) || (!esMineria && st.is(ItemTags.AXES))) {
				ItemStack anterior = actual.copy();
				this.setItemSlot(EquipmentSlot.MAINHAND, st.copy());
				this.mochila.setItem(i, anterior);
				return;
			}
		}
	}

	public int contarComidaEnMochila() {
		int total = 0;
		for (int i = 0; i < this.mochila.getContainerSize(); i++) {
			ItemStack st = this.mochila.getItem(i);
			if (!st.isEmpty() && st.has(DataComponents.FOOD)) {
				total += st.getCount();
			}
		}
		return total;
	}

	@Override
	public void die(DamageSource source) {
		if (!this.level().isClientSide() && this.level() instanceof ServerLevel sl) {
			Player dueno = this.getDuenoPlayer();
			if (dueno != null) {
				dueno.displayClientMessage(Component.literal("§c[Aviso] " + this.getTituloRango() + " " + this.getNombrePropio() + " [Nv." + this.nivel + "] ha caído en batalla."), false);
			}
			GuardiaSistemas.manejarAscensoTrasMuerte(sl, this);
		}
		super.die(source);
	}

	private ResultadoDestinatario analizarDestinatarios(String texto) {
		String[] tokens = texto.split("\s+");
		List<String> nombresMencionados = new ArrayList<>();
		boolean mencionoRango = false;
		String rangoBuscado = "";
		int indiceCorte = 0;

		for (int i = 0; i < tokens.length; i++) {
			String tok = tokens[i].replace(",", "").trim();
			if (tok.isEmpty()) continue;
			if (tok.equals("y") && !nombresMencionados.isEmpty() && i + 1 < tokens.length && esNombreDeAlgunGuardia(tokens[i + 1].replace(",", ""))) {
				indiceCorte = i + 1;
				continue;
			}
			if (tok.equals("capitan") || tok.equals("general") || tok.equals("subgeneral") || tok.equals("soldado")) {
				mencionoRango = true;
				rangoBuscado = tok.toUpperCase(Locale.ROOT);
				indiceCorte = i + 1;
			} else if (esNombreDeAlgunGuardia(tok)) {
				nombresMencionados.add(tok);
				indiceCorte = i + 1;
			} else {
				break;
			}
		}

		if (nombresMencionados.isEmpty() && !mencionoRango) {
			return new ResultadoDestinatario(true, texto);
		}

		StringBuilder resto = new StringBuilder();
		for (int i = indiceCorte; i < tokens.length; i++) {
			if (resto.length() > 0) resto.append(" ");
			resto.append(tokens[i]);
		}

		String miNombreNorm = normalizarTexto(this.getNombrePropio());
		boolean coincideNombre = nombresMencionados.contains(miNombreNorm);
		boolean coincideRango = mencionoRango && this.rangoMilitar.equals(rangoBuscado);

		return new ResultadoDestinatario(coincideNombre || coincideRango, resto.toString());
	}

	private boolean esNombreDeAlgunGuardia(String token) {
		if (token.isEmpty() || !(this.level() instanceof ServerLevel sl) || this.duenoUUID == null) return false;
		for (Entity e : sl.getAllEntities()) {
			if (e instanceof AldeanoGuardiaEntity g && g.isAlive() && this.duenoUUID.equals(g.duenoUUID)) {
				if (normalizarTexto(g.getNombrePropio()).equals(token)) {
					return true;
				}
			}
		}
		return false;
	}

	private static int extraerCantidad(String orden) {
		for (String p : orden.split("\s+")) {
			if (esSoloDigitos(p)) {
				try {
					return Math.max(1, Math.min(512, Integer.parseInt(p)));
				} catch (NumberFormatException ignored) {
				}
			}
		}
		return 0;
	}

	private static boolean esSoloDigitos(String s) {
		if (s == null || s.isEmpty()) return false;
		for (int i = 0; i < s.length(); i++) {
			if (!Character.isDigit(s.charAt(i))) return false;
		}
		return true;
	}

	private static String detectarMaterialMineria(String orden) {
		if (orden.contains("diamante")) return "DIAMANTE";
		if (orden.contains("hierro")) return "HIERRO";
		if (orden.contains("oro")) return "ORO";
		if (orden.contains("carbon")) return "CARBON";
		if (orden.contains("esmeralda")) return "ESMERALDA";
		if (orden.contains("obsidiana")) return "OBSIDIANA";
		if (orden.contains("tierra")) return "TIERRA";
		return "PIEDRA";
	}

	private static TagKey<Structure> detectarEstructuraPedida(String p) {
		if (p.contains("aldea")) return StructureTags.VILLAGE;
		if (p.contains("portal") || p.contains("fortaleza del end") || p.contains("stronghold")) return StructureTags.EYE_OF_ENDER_LOCATED;
		if (p.contains("mansion")) return StructureTags.ON_WOODLAND_EXPLORER_MAPS;
		if (p.contains("monumento") || p.contains("templo marino")) return StructureTags.ON_OCEAN_EXPLORER_MAPS;
		if (p.contains("tesoro")) return StructureTags.ON_TREASURE_MAPS;
		if (p.contains("ruina") || p.contains("portal en ruinas")) return StructureTags.RUINED_PORTAL;
		if (p.contains("barco")) return StructureTags.SHIPWRECK;
		if (p.contains("mina abandonada") || p.contains("mineshaft")) return StructureTags.MINESHAFT;
		return null;
	}

	private static String nombreLegibleEstructura(String p) {
		if (p.contains("aldea")) return "Aldea";
		if (p.contains("portal") || p.contains("stronghold")) return "Fortaleza del End";
		if (p.contains("mansion")) return "Mansión del Bosque";
		if (p.contains("monumento") || p.contains("templo marino")) return "Monumento Oceánico";
		if (p.contains("tesoro")) return "Tesoro Enterrado";
		if (p.contains("ruina")) return "Portal en Ruinas";
		if (p.contains("barco")) return "Barco Hundido";
		if (p.contains("mina")) return "Mina Abandonada";
		return "estructura";
	}

	private static String calcularPuntoCardinal(BlockPos origen, BlockPos destino) {
		int dx = destino.getX() - origen.getX();
		int dz = destino.getZ() - origen.getZ();
		if (Math.abs(dx) > Math.abs(dz) * 2) return dx > 0 ? "Este" : "Oeste";
		if (Math.abs(dz) > Math.abs(dx) * 2) return dz > 0 ? "Sur" : "Norte";
		String ns = dz > 0 ? "Sur" : "Norte";
		String eo = dx > 0 ? "este" : "oeste";
		return ns + eo;
	}

	public static String normalizarTexto(String s) {
		return s.toLowerCase(Locale.ROOT)
			.replace("á", "a").replace("é", "e").replace("í", "i").replace("ó", "o").replace("ú", "u")
			.replace("¿", "").replace("?", "").replace("¡", "").replace("!", "").trim();
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		if (this.duenoUUID != null) output.putString("DuenoUUID", this.duenoUUID.toString());
		output.putString("NombreDueno", this.nombreDueno);
		output.putString("NombrePropio", this.nombrePropio);
		output.putInt("NumeroGuardia", this.numeroGuardia);
		output.putString("RangoMilitar", this.rangoMilitar);
		output.putBoolean("Quieto", this.quieto);
		output.putBoolean("ModoPatrulla", this.modoPatrulla);
		output.putString("ModoTrabajo", this.modoTrabajo);
		output.putInt("MetaBloques", this.metaBloques);
		output.putInt("BloquesRecolectados", this.bloquesRecolectados);
		output.putInt("Nivel", this.nivel);
		output.putInt("XpActual", this.xpActual);
		output.putInt("EnemigosAbatidos", this.enemigosAbatidos);
		output.putInt("MineralesMinadosTotal", this.mineralesMinadosTotal);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		Optional<String> uuidStr = input.getString("DuenoUUID");
		if (uuidStr.isPresent() && !uuidStr.get().isEmpty()) {
			try {
				this.duenoUUID = UUID.fromString(uuidStr.get());
			} catch (IllegalArgumentException ignored) {
			}
		}
		this.nombreDueno = input.getStringOr("NombreDueno", "");
		this.nombrePropio = input.getStringOr("NombrePropio", "Guardia");
		this.numeroGuardia = input.getIntOr("NumeroGuardia", 1);
		this.rangoMilitar = input.getStringOr("RangoMilitar", "SOLDADO");
		this.quieto = input.getBooleanOr("Quieto", false);
		this.modoPatrulla = input.getBooleanOr("ModoPatrulla", false);
		this.modoTrabajo = input.getStringOr("ModoTrabajo", "NINGUNO");
		this.metaBloques = input.getIntOr("MetaBloques", 0);
		this.bloquesRecolectados = input.getIntOr("BloquesRecolectados", 0);
		this.nivel = input.getIntOr("Nivel", 1);
		this.xpActual = input.getIntOr("XpActual", 0);
		this.enemigosAbatidos = input.getIntOr("EnemigosAbatidos", 0);
		this.mineralesMinadosTotal = input.getIntOr("MineralesMinadosTotal", 0);
		GuardiaSistemas.aplicarAtributosPorNivel(this);
		this.actualizarNombreVisible();
	}

	private record ResultadoDestinatario(boolean aplicaAEsteGuardia, String textoRestante) {
	}
}
