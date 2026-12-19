package com.yolger.guardia.entity;

import com.yolger.guardia.TemplateMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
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
import net.minecraft.tags.TagKey;
import net.minecraft.world.DifficultyInstance;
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
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class AldeanoGuardiaEntity extends PathfinderMob implements RangedAttackMob {

	private static final EntityDataAccessor<Integer> NIVEL = SynchedEntityData.defineId(AldeanoGuardiaEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> RANGO = SynchedEntityData.defineId(AldeanoGuardiaEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> NUMERO_GUARDIA = SynchedEntityData.defineId(AldeanoGuardiaEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<String> NOMBRE_PROPIO = SynchedEntityData.defineId(AldeanoGuardiaEntity.class, EntityDataSerializers.STRING);

	private final SimpleContainer mochila = new SimpleContainer(27);
	private UUID ownerUUID;
	private String ownerName = "";
	private int experiencia = 0;

	private boolean quieto = false;
	private boolean enPatrulla = false;
	private boolean cazandoAnimales = false;
	private String modoTrabajo = null;
	private int metaCantidadTrabajo = 0;
	private int progresoCantidadTrabajo = 0;
	private String objetivoJugadorNombre = null;

	private int monstruosAbatidos = 0;
	private int bloquesMinadosTotal = 0;
	private int cooldownCuracion = 0;
	private int cooldownSaltoCritico = 0;
	private int cooldownAvisoHambre = 0;

	private MeleeAttackGoal metaCuerpoACuerpo;
	private RangedAttackGoal metaDistancia;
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
			.add(Attributes.MAX_HEALTH, 30.0D)
			.add(Attributes.MOVEMENT_SPEED, 0.34D)
			.add(Attributes.ATTACK_DAMAGE, 4.0D)
			.add(Attributes.FOLLOW_RANGE, 48.0D)
			.add(Attributes.ARMOR, 2.0D)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.25D);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(NIVEL, 1);
		builder.define(RANGO, 0);
		builder.define(NUMERO_GUARDIA, 1);
		builder.define(NOMBRE_PROPIO, "Guardia");
	}

	@Override
	protected void registerGoals() {
		this.metaCuerpoACuerpo = new MeleeAttackGoal(this, 1.22D, true);
		this.metaDistancia = new RangedAttackGoal(this, 1.05D, 22, 18.0F);

		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new OpenDoorGoal(this, true));
		this.goalSelector.addGoal(2, this.metaCuerpoACuerpo);
		this.goalSelector.addGoal(3, new GuardiaMetas.RelevoCompaneroGoal(this));
		this.goalSelector.addGoal(4, new GuardiaMetas.TrabajarGoal(this));
		this.goalSelector.addGoal(5, new GuardiaMetas.CazarAnimalesGoal(this));
		this.goalSelector.addGoal(6, new GuardiaMetas.PatrullarZonaGoal(this));
		this.goalSelector.addGoal(7, new GuardiaMetas.SeguirDuenoGoal(this));
		this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8.0F));
		this.goalSelector.addGoal(9, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this, AldeanoGuardiaEntity.class).setAlertOthers());
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
			(target, level) -> target instanceof Player p && this.objetivoJugadorNombre != null
				&& p.getGameProfile().name().equalsIgnoreCase(this.objetivoJugadorNombre)));
		this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Monster.class, 10, true, false,
			(target, level) -> !(target instanceof Creeper) || this.getHealth() > 14.0F));
		this.targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, Animal.class, 10, true, false,
			(target, level) -> this.cazandoAnimales && !(target instanceof AbstractHorse)));
	}

	@Override
	public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, @Nullable SpawnGroupData spawnData) {
		SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnData);
		if (this.getMainHandItem().isEmpty()) {
			this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
		}
		this.actualizarNombreVisible();
		return data;
	}

	public void asignarDueno(Player player) {
		this.ownerUUID = player.getUUID();
		this.ownerName = player.getGameProfile().name();
		this.actualizarNombreVisible();
	}

	@Nullable
	public Player obtenerDueno() {
		if (this.ownerUUID == null || !(this.level() instanceof ServerLevel sl)) return null;
		return sl.getPlayerByUUID(this.ownerUUID);
	}

	@Nullable
	public UUID getOwnerUUID() {
		return this.ownerUUID;
	}

	public int getNivel() {
		return this.entityData.get(NIVEL);
	}

	public void setNivel(int nivel) {
		int clamped = Math.max(1, Math.min(30, nivel));
		this.entityData.set(NIVEL, clamped);
		GuardiaSistemas.aplicarAtributosPorNivel(this);
		this.actualizarNombreVisible();
	}

	public int getRango() {
		return this.entityData.get(RANGO);
	}

	public void setRango(int rango) {
		this.entityData.set(RANGO, Math.max(0, Math.min(3, rango)));
		GuardiaSistemas.aplicarAtributosPorNivel(this);
		this.actualizarNombreVisible();
	}

	public int getNumeroGuardia() {
		return this.entityData.get(NUMERO_GUARDIA);
	}

	public void setNumeroGuardia(int num) {
		this.entityData.set(NUMERO_GUARDIA, Math.max(1, num));
		this.actualizarNombreVisible();
	}

	public String getNombrePropio() {
		String n = this.entityData.get(NOMBRE_PROPIO);
		return (n == null || n.isEmpty()) ? "Guardia" : n;
	}

	public void setNombrePropio(String nombre) {
		if (nombre != null && !nombre.trim().isEmpty()) {
			this.entityData.set(NOMBRE_PROPIO, nombre.trim());
			this.actualizarNombreVisible();
		}
	}

	public SimpleContainer getMochila() {
		return this.mochila;
	}

	public boolean estaQuieto() {
		return this.quieto;
	}

	public boolean estaEnPatrulla() {
		return this.enPatrulla;
	}

	@Nullable
	public String getModoTrabajo() {
		return this.modoTrabajo;
	}

	public int getMetaCantidadTrabajo() {
		return this.metaCantidadTrabajo;
	}

	public int getProgresoCantidadTrabajo() {
		return this.progresoCantidadTrabajo;
	}

	public void registrarBloqueTrabajado() {
		this.bloquesMinadosTotal++;
		if (this.metaCantidadTrabajo > 0) {
			this.progresoCantidadTrabajo++;
			if (this.progresoCantidadTrabajo >= this.metaCantidadTrabajo) {
				String tarea = this.modoTrabajo != null ? this.modoTrabajo : "trabajo";
				int meta = this.metaCantidadTrabajo;
				this.modoTrabajo = null;
				this.metaCantidadTrabajo = 0;
				this.progresoCantidadTrabajo = 0;
				Player dueno = this.obtenerDueno();
				if (dueno != null) {
					dueno.displayClientMessage(Component.literal("§a[" + this.getEtiquetaCorta() + "]: ¡Meta completada! (" + meta + "/" + meta + " de " + tarea + ")"), false);
				}
			}
		}
	}

	public void ganarExperiencia(int cantidad) {
		if (this.getNivel() >= 30) return;
		this.experiencia += cantidad;
		int xpNecesaria = GuardiaSistemas.xpParaSiguienteNivel(this.getNivel());
		while (this.experiencia >= xpNecesaria && this.getNivel() < 30) {
			this.experiencia -= xpNecesaria;
			int nuevoNivel = this.getNivel() + 1;
			this.setNivel(nuevoNivel);
			this.heal(6.0F);
			if (this.level() instanceof ServerLevel sl) {
				sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, this.getX(), this.getY() + 1.2D, this.getZ(), 16, 0.5D, 0.5D, 0.5D, 0.1D);
				sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 0.9F, 1.2F);
				this.felicitarCompaneroNivel(sl, nuevoNivel);
			}
			Player dueno = this.obtenerDueno();
			if (dueno != null) {
				dueno.displayClientMessage(Component.literal("§e[" + this.getEtiquetaCorta() + "] ¡Subió al Nivel " + nuevoNivel + "!"), false);
			}
			xpNecesaria = GuardiaSistemas.xpParaSiguienteNivel(this.getNivel());
		}
	}

	private void felicitarCompaneroNivel(ServerLevel sl, int nivelAlcanzado) {
		if (nivelAlcanzado % 5 != 0) return;
		List<AldeanoGuardiaEntity> cercanos = sl.getEntitiesOfClass(AldeanoGuardiaEntity.class, this.getBoundingBox().inflate(18.0D),
			g -> g != this && g.isAlive() && this.ownerUUID != null && this.ownerUUID.equals(g.getOwnerUUID()));
		if (!cercanos.isEmpty()) {
			AldeanoGuardiaEntity compa = cercanos.get(this.random.nextInt(cercanos.size()));
			Player dueno = this.obtenerDueno();
			if (dueno != null) {
				dueno.displayClientMessage(Component.literal("§7[" + compa.getEtiquetaCorta() + "]: ¡Bien hecho, " + this.getNombrePropio() + "! Nivel " + nivelAlcanzado + " merecido."), false);
			}
		}
	}

	public String getNombreRango() {
		return switch (this.getRango()) {
			case 3 -> "Capitán";
			case 2 -> "General";
			case 1 -> "Subgeneral";
			default -> "Soldado";
		};
	}

	public String getEtiquetaCorta() {
		return this.getNombreRango() + " " + this.getNombrePropio();
	}

	public void actualizarNombreVisible() {
		int vida = (int) Math.ceil(this.getHealth());
		int maxVida = (int) Math.ceil(this.getMaxHealth());
		String colorRango = switch (this.getRango()) {
			case 3 -> "§6§l";
			case 2 -> "§b";
			case 1 -> "§a";
			default -> "§f";
		};
		String sufijoDueno = (this.ownerName != null && !this.ownerName.isEmpty()) ? " §7de " + this.ownerName : "";
		String texto = colorRango + this.getNombreRango() + " " + this.getNombrePropio()
			+ " §e[Nv." + this.getNivel() + "] §c❤ " + vida + "/" + maxVida + sufijoDueno;
		this.setCustomName(Component.literal(texto));
		this.setCustomNameVisible(true);
	}

	@Override
	public void aiStep() {
		super.aiStep();
		if (this.level().isClientSide()) return;

		if (this.tickCount % 10 == 0) {
			this.actualizarMetaCombateSegunArma();
			this.actualizarNombreVisible();
		}

		if (this.cooldownCuracion > 0) this.cooldownCuracion--;
		if (this.cooldownSaltoCritico > 0) this.cooldownSaltoCritico--;
		if (this.cooldownAvisoHambre > 0) this.cooldownAvisoHambre--;

		this.gestionarCombateTactico();
		this.gestionarCuracionYComida();
	}

	private void actualizarMetaCombateSegunArma() {
		ItemStack mano = this.getMainHandItem();
		boolean quiereDistancia = (mano.getItem() instanceof BowItem || mano.getItem() instanceof CrossbowItem) && this.tieneFlechasEnMochila();
		if (quiereDistancia && !this.usandoDistancia) {
			this.goalSelector.removeGoal(this.metaCuerpoACuerpo);
			this.goalSelector.addGoal(2, this.metaDistancia);
			this.usandoDistancia = true;
		} else if (!quiereDistancia && this.usandoDistancia) {
			this.goalSelector.removeGoal(this.metaDistancia);
			this.goalSelector.addGoal(2, this.metaCuerpoACuerpo);
			this.usandoDistancia = false;
		}
	}

	private void gestionarCombateTactico() {
		LivingEntity objetivo = this.getTarget();
		if (objetivo == null || !objetivo.isAlive()) return;

		double distSq = this.distanceToSqr(objetivo);

		if (objetivo instanceof Creeper creeper && creeper.getSwellDir() > 0 && distSq < 36.0D) {
			Vec3 huida = this.position().subtract(creeper.position()).normalize();
			this.getNavigation().moveTo(this.getX() + huida.x * 7.0D, this.getY(), this.getZ() + huida.z * 7.0D, 1.45D);
			return;
		}

		if (this.usandoDistancia && distSq < 25.0D) {
			Vec3 retroceso = this.position().subtract(objetivo.position()).normalize();
			this.getNavigation().moveTo(this.getX() + retroceso.x * 5.0D, this.getY(), this.getZ() + retroceso.z * 5.0D, 1.25D);
		} else if (!this.usandoDistancia && distSq > 4.0D && distSq < 16.0D && this.onGround() && this.cooldownSaltoCritico == 0) {
			this.jumpFromGround();
			this.cooldownSaltoCritico = 35;
		}
	}

	private void gestionarCuracionYComida() {
		if (this.getHealth() < this.getMaxHealth() * 0.65F && this.cooldownCuracion == 0) {
			for (int i = 0; i < this.mochila.getContainerSize(); i++) {
				ItemStack stack = this.mochila.getItem(i);
				if (stack.is(Items.BREAD) || stack.is(Items.COOKED_BEEF) || stack.is(Items.COOKED_PORKCHOP)
					|| stack.is(Items.COOKED_CHICKEN) || stack.is(Items.GOLDEN_APPLE)) {
					boolean esDorada = stack.is(Items.GOLDEN_APPLE);
					stack.shrink(1);
					this.heal(esDorada ? 12.0F : 6.0F);
					this.cooldownCuracion = 50;
					if (this.level() instanceof ServerLevel sl) {
						sl.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EAT.value(), SoundSource.NEUTRAL, 0.8F, 1.0F);
					}
					return;
				}
			}
			if (this.cooldownAvisoHambre == 0 && this.getHealth() < this.getMaxHealth() * 0.5F) {
				Player dueno = this.obtenerDueno();
				if (dueno != null) {
					dueno.displayClientMessage(Component.literal("§e[" + this.getEtiquetaCorta() + "]: Jefe, estoy herido y me quedé sin pan en la mochila."), false);
				}
				this.cooldownAvisoHambre = 600;
			}
		}
	}

	private boolean tieneFlechasEnMochila() {
		if (this.getOffhandItem().is(Items.ARROW)) return true;
		for (int i = 0; i < this.mochila.getContainerSize(); i++) {
			if (this.mochila.getItem(i).is(Items.ARROW)) return true;
		}
		return false;
	}

	private void consumirUnaFlecha() {
		if (this.getOffhandItem().is(Items.ARROW)) {
			this.getOffhandItem().shrink(1);
			return;
		}
		for (int i = 0; i < this.mochila.getContainerSize(); i++) {
			ItemStack s = this.mochila.getItem(i);
			if (s.is(Items.ARROW)) {
				s.shrink(1);
				return;
			}
		}
	}

	@Override
	public void performRangedAttack(LivingEntity target, float pullProgress) {
		if (!(this.level() instanceof ServerLevel sl)) return;
		if (!this.tieneFlechasEnMochila()) return;
		this.consumirUnaFlecha();

		Arrow flecha = new Arrow(sl, this, new ItemStack(Items.ARROW), this.getMainHandItem());
		double dx = target.getX() - this.getX();
		double dy = target.getY(0.333D) - flecha.getY();
		double dz = target.getZ() - this.getZ();
		double distHoriz = Math.sqrt(dx * dx + dz * dz);
		flecha.shoot(dx, dy + distHoriz * 0.18D, dz, 1.8F, 2.5F);
		flecha.setBaseDamage(4.5D + (this.getNivel() * 0.25D));
		sl.addFreshEntity(flecha);
		sl.playSound(null, this.blockPosition(), SoundEvents.ARROW_SHOOT, SoundSource.NEUTRAL, 1.0F, 1.0F);
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		boolean golpeo = super.doHurtTarget(level, target);
		if (golpeo && target instanceof LivingEntity vivo && !vivo.isAlive()) {
			this.monstruosAbatidos++;
			this.ganarExperiencia(15);
			if (vivo instanceof Creeper) {
				Player dueno = this.obtenerDueno();
				if (dueno != null) {
					dueno.displayClientMessage(Component.literal("§a[" + this.getEtiquetaCorta() + "]: ¡Creeper neutralizado antes de que explotara!"), false);
				}
			}
		}
		return golpeo;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		Entity atacante = source.getEntity();
		if (atacante instanceof Player p && this.ownerUUID != null && this.ownerUUID.equals(p.getUUID())) {
			return false;
		}
		if (atacante instanceof AldeanoGuardiaEntity otro && this.ownerUUID != null && this.ownerUUID.equals(otro.getOwnerUUID())) {
			return false;
		}
		if (this.getOffhandItem().is(Items.SHIELD) && this.random.nextFloat() < 0.35F) {
			level.playSound(null, this.blockPosition(), SoundEvents.SHIELD_BLOCK.value(), SoundSource.NEUTRAL, 1.0F, 1.0F);
			return false;
		}
		boolean danado = super.hurtServer(level, source, amount);
		if (danado && atacante instanceof LivingEntity enemigo) {
			this.setTarget(enemigo);
		}
		return danado;
	}

	@Override
	public void die(DamageSource source) {
		if (this.level() instanceof ServerLevel sl) {
			Player dueno = this.obtenerDueno();
			if (dueno != null) {
				dueno.displayClientMessage(Component.literal("§c[Aviso] " + this.getEtiquetaCorta() + " [Nv." + this.getNivel() + "] ha caído en batalla."), false);
			}
			for (int i = 0; i < this.mochila.getContainerSize(); i++) {
				ItemStack stack = this.mochila.getItem(i);
				if (!stack.isEmpty()) {
					this.spawnAtLocation(sl, stack.copy());
					this.mochila.setItem(i, ItemStack.EMPTY);
				}
			}
			GuardiaSistemas.onGuardiaMuere(sl, this);
		}
		super.die(source);
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (this.ownerUUID == null) {
			this.asignarDueno(player);
			if (!this.level().isClientSide()) {
				player.displayClientMessage(Component.literal("§a[" + this.getEtiquetaCorta() + "]: ¡A tus órdenes, " + this.ownerName + "!"), false);
			}
			return InteractionResult.SUCCESS;
		}

		if (!this.ownerUUID.equals(player.getUUID())) {
			return InteractionResult.PASS;
		}

		ItemStack stack = player.getItemInHand(hand);

		if (stack.is(Items.NAME_TAG) && stack.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)) {
			if (!this.level().isClientSide()) {
				String nuevoNombre = stack.getHoverName().getString();
				this.setNombrePropio(nuevoNombre);
				if (!player.getAbilities().instabuild) stack.shrink(1);
				player.displayClientMessage(Component.literal("§eAhora me llamo " + this.getEtiquetaCorta() + "."), false);
			}
			return InteractionResult.SUCCESS;
		}

		if (player.isShiftKeyDown()) {
			if (player instanceof ServerPlayer sp) {
				sp.openMenu(new SimpleMenuProvider(
					(id, inv, p) -> ChestMenu.threeRows(id, inv, this.mochila),
					Component.literal("Mochila de " + this.getEtiquetaCorta())
				));
			}
			return InteractionResult.SUCCESS;
		}

		if (!stack.isEmpty() && hand == InteractionHand.MAIN_HAND) {
			Item item = stack.getItem();
			if (item instanceof SwordItem || item instanceof AxeItem || item instanceof PickaxeItem
				|| item instanceof BowItem || item instanceof CrossbowItem || item == Items.TRIDENT || item == Items.MACE) {
				if (!this.level().isClientSide()) {
					ItemStack anterior = this.getMainHandItem().copy();
					this.setItemSlot(EquipmentSlot.MAINHAND, stack.copyWithCount(1));
					if (!player.getAbilities().instabuild) stack.shrink(1);
					if (!anterior.isEmpty()) this.guardarEnMochilaOInventario(anterior);
				}
				return InteractionResult.SUCCESS;
			}
			if (item == Items.SHIELD) {
				if (!this.level().isClientSide()) {
					ItemStack anterior = this.getOffhandItem().copy();
					this.setItemSlot(EquipmentSlot.OFFHAND, stack.copyWithCount(1));
					if (!player.getAbilities().instabuild) stack.shrink(1);
					if (!anterior.isEmpty()) this.guardarEnMochilaOInventario(anterior);
				}
				return InteractionResult.SUCCESS;
			}
			EquipmentSlot slotArmadura = this.getEquipmentSlotForItem(stack);
			if (slotArmadura.isArmor()) {
				if (!this.level().isClientSide()) {
					ItemStack anterior = this.getItemBySlot(slotArmadura).copy();
					this.setItemSlot(slotArmadura, stack.copyWithCount(1));
					if (!player.getAbilities().instabuild) stack.shrink(1);
					if (!anterior.isEmpty()) this.guardarEnMochilaOInventario(anterior);
				}
				return InteractionResult.SUCCESS;
			}
		}

		if (!this.level().isClientSide()) {
			this.quieto = !this.quieto;
			this.enPatrulla = false;
			if (this.quieto) this.getNavigation().stop();
			player.displayClientMessage(Component.literal("§e[" + this.getEtiquetaCorta() + "]: " + (this.quieto ? "Manteniendo posición." : "Siguiéndote.")), false);
		}
		return InteractionResult.SUCCESS;
	}

	public void guardarEnMochilaOInventario(ItemStack stack) {
		ItemStack sobrante = this.mochila.addItem(stack);
		if (!sobrante.isEmpty() && this.level() instanceof ServerLevel sl) {
			this.spawnAtLocation(sl, sobrante);
		}
	}

	public void acudirALlamadaCuerno(Player player) {
		this.quieto = false;
		this.enPatrulla = false;
		this.modoTrabajo = null;
		this.cazandoAnimales = false;
		this.setTarget(null);
		this.teleportTo(player.getX() + (this.random.nextDouble() - 0.5D) * 3.0D, player.getY(), player.getZ() + (this.random.nextDouble() - 0.5D) * 3.0D);
	}

	public void colocarseEnFormacion(ServerPlayer player, int indiceEnFila, int totalEnEscuadron) {
		this.quieto = true;
		this.enPatrulla = false;
		this.modoTrabajo = null;
		this.cazandoAnimales = false;
		this.setTarget(null);
		this.getNavigation().stop();

		int columnas = Math.max(2, (int) Math.ceil(Math.sqrt(totalEnEscuadron)));
		int fila = indiceEnFila / columnas;
		int col = indiceEnFila % columnas;

		float yawRad = (float) Math.toRadians(player.getYRot());
		double adelanteX = -Math.sin(yawRad);
		double adelanteZ = Math.cos(yawRad);
		double derechaX = Math.cos(yawRad);
		double derechaZ = Math.sin(yawRad);

		double offsetAdelante = 3.0D + (fila * 2.0D);
		double offsetDerecha = (col - (columnas - 1) / 2.0D) * 2.0D;

		double destX = player.getX() + adelanteX * offsetAdelante + derechaX * offsetDerecha;
		double destZ = player.getZ() + adelanteZ * offsetAdelante + derechaZ * offsetDerecha;
		this.teleportTo(destX, player.getY(), destZ);
		this.setYRot(player.getYRot());
		this.setYHeadRot(player.getYRot());
	}

	public void procesarMensajeJugador(ServerPlayer player, String textoOriginal, String textoNorm) {
		if (textoNorm.equals("ven") || textoNorm.contains("ven aqui") || textoNorm.contains("ven aca")) {
			this.acudirALlamadaCuerno(player);
			player.displayClientMessage(Component.literal("§a[" + this.getEtiquetaCorta() + "]: ¡En tu posición, jefe!"), false);
			return;
		}
		if (textoNorm.contains("sigueme") || textoNorm.contains("acompaname") || textoNorm.contains("avance")) {
			this.quieto = false;
			this.enPatrulla = false;
			this.modoTrabajo = null;
			this.cazandoAnimales = false;
			this.objetivoJugadorNombre = null;
			player.displayClientMessage(Component.literal("§a[" + this.getEtiquetaCorta() + "]: Cubriéndote las espaldas."), false);
			return;
		}
		if (textoNorm.equals("para") || textoNorm.equals("alto") || textoNorm.contains("detente") || textoNorm.contains("quieto")) {
			this.quieto = true;
			this.enPatrulla = false;
			this.modoTrabajo = null;
			this.cazandoAnimales = false;
			this.setTarget(null);
			this.getNavigation().stop();
			player.displayClientMessage(Component.literal("§e[" + this.getEtiquetaCorta() + "]: Alto total. Esperando órdenes."), false);
			return;
		}
		if (textoNorm.contains("patrulla") || textoNorm.contains("vigila")) {
			this.quieto = false;
			this.enPatrulla = true;
			this.modoTrabajo = null;
			this.cazandoAnimales = false;
			player.displayClientMessage(Component.literal("§b[" + this.getEtiquetaCorta() + "]: Iniciando ronda de vigilancia en el perímetro."), false);
			return;
		}
		if (textoNorm.startsWith("ataca ") || textoNorm.contains(" ataca ")) {
			int idx = textoNorm.indexOf("ataca ");
			String obj = textoOriginal.substring(idx + 6).trim();
			if (!obj.isEmpty()) {
				this.quieto = false;
				this.enPatrulla = false;
				this.modoTrabajo = null;
				this.objetivoJugadorNombre = obj;
				player.displayClientMessage(Component.literal("§c[" + this.getEtiquetaCorta() + "]: ¡Objetivo fijado: " + obj + "!"), false);
			}
			return;
		}
		if (textoNorm.contains("caza") || textoNorm.contains("comida") || textoNorm.contains("carne")) {
			this.quieto = false;
			this.enPatrulla = false;
			this.modoTrabajo = null;
			this.cazandoAnimales = true;
			player.displayClientMessage(Component.literal("§a[" + this.getEtiquetaCorta() + "]: Saliendo a cazar provisiones."), false);
			return;
		}
		if (textoNorm.contains("mina ") || textoNorm.contains("minar ") || textoNorm.contains("pica ")
			|| textoNorm.contains("tala ") || textoNorm.contains("talar ") || textoNorm.contains("madera")) {
			this.activarOrdenTrabajo(player, textoNorm);
			return;
		}

		this.responderConversacion(player, textoNorm);
	}

	private void activarOrdenTrabajo(ServerPlayer player, String textoNorm) {
		String[] palabras = textoNorm.split("\\s+");
		int cantidad = 0;
		for (String p : palabras) {
			if (esSoloDigitos(p)) {
				try {
					cantidad = Integer.parseInt(p);
					break;
				} catch (NumberFormatException ignored) {}
			}
		}

		String recurso = null;
		if (textoNorm.contains("diamante")) recurso = "diamante";
		else if (textoNorm.contains("hierro")) recurso = "hierro";
		else if (textoNorm.contains("oro")) recurso = "oro";
		else if (textoNorm.contains("carbon")) recurso = "carbon";
		else if (textoNorm.contains("esmeralda")) recurso = "esmeralda";
		else if (textoNorm.contains("redstone")) recurso = "redstone";
		else if (textoNorm.contains("lapislazuli") || textoNorm.contains("lapis")) recurso = "lapislazuli";
		else if (textoNorm.contains("obsidiana")) recurso = "obsidiana";
		else if (textoNorm.contains("piedra") || textoNorm.contains("roca")) recurso = "piedra";
		else if (textoNorm.contains("tierra")) recurso = "tierra";
		else if (textoNorm.contains("tala") || textoNorm.contains("madera") || textoNorm.contains("tronco")) recurso = "madera";

		if (recurso != null) {
			this.quieto = false;
			this.enPatrulla = false;
			this.cazandoAnimales = false;
			this.modoTrabajo = recurso;
			this.metaCantidadTrabajo = Math.max(0, cantidad);
			this.progresoCantidadTrabajo = 0;
			String textoMeta = cantidad > 0 ? " (" + cantidad + " unidades)" : " (continuo)";
			player.displayClientMessage(Component.literal("§b[" + this.getEtiquetaCorta() + "]: ¡Entendido! Voy a recolectar " + recurso + textoMeta + "."), false);
		}
	}

	private void responderConversacion(ServerPlayer player, String textoNorm) {
		String[] segmentos = textoNorm.split("\\b(y|tambien|ademas)\\b|,");
		List<String> respuestas = new ArrayList<>();

		for (String seg : segmentos) {
			String s = seg.trim();
			if (s.isEmpty()) continue;

			if (s.contains("estructura") || s.contains("aldea") || s.contains("fortaleza") || s.contains("portal")
				|| s.contains("mansion") || s.contains("templo") || s.contains("bastion") || s.contains("ciudad antigua")
				|| s.contains("monumento") || s.contains("mina abandonada") || s.contains("barco") || s.contains("tesoro")) {
				respuestas.add(this.buscarEstructuraParaChat(s));
			} else if (s.contains("donde estas") || s.contains("ubicacion") || s.contains("coordenadas") || s.contains("lejos")) {
				int dist = (int) Math.round(this.distanceTo(player));
				respuestas.add("estoy a " + dist + " bloques de ti en X:" + this.getBlockX() + " Y:" + this.getBlockY() + " Z:" + this.getBlockZ());
			} else if (s.contains("que haces") || s.contains("que aces") || s.contains("trabajo") || s.contains("cuanto llevas")) {
				if (this.modoTrabajo != null) {
					String prog = this.metaCantidadTrabajo > 0 ? " (" + this.progresoCantidadTrabajo + "/" + this.metaCantidadTrabajo + ")" : "";
					respuestas.add("estoy recolectando " + this.modoTrabajo + prog);
				} else if (this.enPatrulla) {
					respuestas.add("estoy patrullando el perímetro");
				} else if (this.quieto) {
					respuestas.add("mantengo posición firme");
				} else {
					respuestas.add("te escolto y vigilo el entorno");
				}
			} else if (s.contains("como estas") || s.contains("vida") || s.contains("salud") || s.contains("reporte") || s.contains("estado")) {
				int hp = (int) Math.ceil(this.getHealth());
				int max = (int) Math.ceil(this.getMaxHealth());
				respuestas.add("tengo " + hp + "/" + max + " HP (Nivel " + this.getNivel() + ")");
			} else if (s.contains("historia") || s.contains("hazana") || s.contains("que has hecho") || s.contains("cuantos mataste")) {
				respuestas.add("llevo " + this.monstruosAbatidos + " monstruos abatidos y " + this.bloquesMinadosTotal + " bloques recolectados");
			} else if (s.contains("tienes") || s.contains("inventario") || s.contains("mochila") || s.contains("pan") || s.contains("arma")) {
				String arma = this.getMainHandItem().isEmpty() ? "puños" : this.getMainHandItem().getHoverName().getString();
				int panes = this.contarComidaEnMochila();
				respuestas.add("equipo " + arma + " y llevo " + panes + " raciones de comida en la mochila");
			} else if (s.contains("peligro") || s.contains("enemigo") || s.contains("monstruo")) {
				List<Monster> hostiles = this.level().getEntitiesOfClass(Monster.class, this.getBoundingBox().inflate(24.0D), LivingEntity::isAlive);
				if (hostiles.isEmpty()) {
					respuestas.add("el perímetro está despejado");
				} else {
					respuestas.add("detecto " + hostiles.size() + " hostiles cerca");
				}
			} else if (s.contains("hola") || s.contains("buenos dias") || s.contains("buenas tardes") || s.contains("buenas noches")) {
				respuestas.add("¡Saludos, " + this.ownerName + "! Listo para servir");
			} else if (s.contains("gracias") || s.contains("buen trabajo")) {
				respuestas.add("¡Es un honor protegerte!");
			} else if (s.contains("?")) {
				respuestas.add("mis sensores tácticos no tienen una respuesta exacta para eso, pero sigo alerta");
			}
		}

		if (!respuestas.isEmpty()) {
			String unido = String.join("; además, ", respuestas);
			String finalMsg = unido.substring(0, 1).toUpperCase() + unido.substring(1) + ".";
			player.displayClientMessage(Component.literal("§f[" + this.getEtiquetaCorta() + "]: " + finalMsg), false);
		}
	}

	private String buscarEstructuraParaChat(String consulta) {
		if (!(this.level() instanceof ServerLevel sl)) return "no puedo consultar el mapa ahora";

		String claveTag = null;
		String nombreBonito = "esa estructura";

		if (consulta.contains("aldea")) {
			claveTag = "village";
			nombreBonito = "una Aldea";
		} else if (consulta.contains("fortaleza") && (consulta.contains("end") || consulta.contains("portal"))) {
			claveTag = "eye_of_ender_located";
			nombreBonito = "la Fortaleza del End";
		} else if (consulta.contains("mansion")) {
			claveTag = "on_woodland_explorer_maps";
			nombreBonito = "una Mansión del Bosque";
		} else if (consulta.contains("monumento") || consulta.contains("templo marino")) {
			claveTag = "on_ocean_explorer_maps";
			nombreBonito = "un Monumento Oceánico";
		} else if (consulta.contains("tesoro")) {
			claveTag = "on_treasure_maps";
			nombreBonito = "un Tesoro Enterrado";
		} else if (consulta.contains("mina abandonada")) {
			claveTag = "mineshaft";
			nombreBonito = "una Mina Abandonada";
		} else if (consulta.contains("barco")) {
			claveTag = "shipwreck";
			nombreBonito = "un Barco Naufragado";
		} else if (consulta.contains("ruina")) {
			claveTag = "ruined_portal";
			nombreBonito = "un Portal en Ruinas";
		}

		if (claveTag == null) {
			return "no sé ubicar esa estructura en mis mapas";
		}

		TagKey<Structure> tag = TagKey.create(Registries.STRUCTURE, Identifier.withDefaultNamespace(claveTag));
		BlockPos hallada = sl.findNearestMapStructure(tag, this.blockPosition(), 100, false);
		if (hallada == null) {
			return "no tengo registros ni rastro de " + nombreBonito + " en esta dimensión";
		}

		int dx = hallada.getX() - this.getBlockX();
		int dz = hallada.getZ() - this.getBlockZ();
		int dist = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
		String dir = obtenerDireccionCardinal(dx, dz);
		return "mis mapas marcan " + nombreBonito + " a " + dist + " bloques al " + dir + " (X:" + hallada.getX() + ", Z:" + hallada.getZ() + ")";
	}

	private static String obtenerDireccionCardinal(int dx, int dz) {
		double angulo = Math.toDegrees(Math.atan2(dz, dx));
		if (angulo >= -22.5 && angulo < 22.5) return "Este";
		if (angulo >= 22.5 && angulo < 67.5) return "Sureste";
		if (angulo >= 67.5 && angulo < 112.5) return "Sur";
		if (angulo >= 112.5 && angulo < 157.5) return "Suroeste";
		if (angulo >= -67.5 && angulo < -22.5) return "Noreste";
		if (angulo >= -112.5 && angulo < -67.5) return "Norte";
		if (angulo >= -157.5 && angulo < -112.5) return "Noroeste";
		return "Oeste";
	}

	private int contarComidaEnMochila() {
		int total = 0;
		for (int i = 0; i < this.mochila.getContainerSize(); i++) {
			ItemStack s = this.mochila.getItem(i);
			if (s.is(Items.BREAD) || s.is(Items.COOKED_BEEF) || s.is(Items.COOKED_PORKCHOP)
				|| s.is(Items.COOKED_CHICKEN) || s.is(Items.GOLDEN_APPLE)) {
				total += s.getCount();
			}
		}
		return total;
	}

	private static boolean esSoloDigitos(String s) {
		if (s == null || s.isEmpty()) return false;
		for (int i = 0; i < s.length(); i++) {
			if (!Character.isDigit(s.charAt(i))) return false;
		}
		return true;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("Nivel", this.getNivel());
		output.putInt("Rango", this.getRango());
		output.putInt("NumeroGuardia", this.getNumeroGuardia());
		output.putString("NombrePropio", this.getNombrePropio());
		output.putInt("Experiencia", this.experiencia);
		output.putBoolean("Quieto", this.quieto);
		output.putBoolean("EnPatrulla", this.enPatrulla);
		output.putInt("MonstruosAbatidos", this.monstruosAbatidos);
		output.putInt("BloquesMinadosTotal", this.bloquesMinadosTotal);
		if (this.ownerUUID != null) {
			output.putString("OwnerUUID", this.ownerUUID.toString());
			output.putString("OwnerName", this.ownerName);
		}
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.entityData.set(NIVEL, input.getIntOr("Nivel", 1));
		this.entityData.set(RANGO, input.getIntOr("Rango", 0));
		this.entityData.set(NUMERO_GUARDIA, input.getIntOr("NumeroGuardia", 1));
		this.entityData.set(NOMBRE_PROPIO, input.getStringOr("NombrePropio", "Guardia"));
		this.experiencia = input.getIntOr("Experiencia", 0);
		this.quieto = input.getBooleanOr("Quieto", false);
		this.enPatrulla = input.getBooleanOr("EnPatrulla", false);
		this.monstruosAbatidos = input.getIntOr("MonstruosAbatidos", 0);
		this.bloquesMinadosTotal = input.getIntOr("BloquesMinadosTotal", 0);
		String uuidStr = input.getStringOr("OwnerUUID", "");
		if (!uuidStr.isEmpty()) {
			try {
				this.ownerUUID = UUID.fromString(uuidStr);
			} catch (IllegalArgumentException ignored) {}
		}
		this.ownerName = input.getStringOr("OwnerName", "");
		GuardiaSistemas.aplicarAtributosPorNivel(this);
		this.actualizarNombreVisible();
	}
}
