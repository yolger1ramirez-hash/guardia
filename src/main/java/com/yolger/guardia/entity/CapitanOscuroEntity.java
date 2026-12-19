package com.yolger.guardia.entity;

import com.yolger.guardia.TemplateMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.equine.Variant;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class CapitanOscuroEntity extends Monster {
	private final ServerBossEvent bossEvent = new ServerBossEvent(
		Component.literal("§5§lCapitán Oscuro — Señor de la Legión"),
		BossEvent.BossBarColor.PURPLE,
		BossEvent.BossBarOverlay.PROGRESS
	);

	private int soldadosInvocadosTotales = 0;
	private static final int MAX_SOLDADOS_TOTALES = 50;
	private static final int MAX_SOLDADOS_SIMULTANEOS = 10;
	private int cooldownOleada = 40;

	private boolean fase75Activada = false;
	private boolean fase50Activada = false;
	private boolean fase25Activada = false;
	private boolean monturaInvocada = false;

	public CapitanOscuroEntity(EntityType<? extends Monster> type, Level level) {
		super(type, level);
		this.xpReward = 150;
		this.setCustomName(Component.literal("§5§lCapitán Oscuro"));
		this.setCustomNameVisible(true);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 160.0D)
			.add(Attributes.MOVEMENT_SPEED, 0.34D)
			.add(Attributes.ATTACK_DAMAGE, 11.0D)
			.add(Attributes.ARMOR, 18.0D)
			.add(Attributes.ARMOR_TOUGHNESS, 8.0D)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.7D)
			.add(Attributes.FOLLOW_RANGE, 48.0D);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.2D, true));
		this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.9D));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 16.0F));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this, CapitanOscuroEntity.class, SoldadoOscuroEntity.class).setAlertOthers());
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
		this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, AldeanoGuardiaEntity.class, true));
	}

	@Override
	public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, @Nullable SpawnGroupData spawnData) {
		SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnData);
		this.equiparArmaOscura();
		this.invocarCorcelNegro();
		return data;
	}

	private void equiparArmaOscura() {
		this.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
		this.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
		this.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
		this.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);

		ItemStack espada = new ItemStack(Items.NETHERITE_SWORD);
		var registros = this.level().registryAccess();
		var encantamientos = registros.lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
		espada.enchant(encantamientos.getOrThrow(Enchantments.SHARPNESS), 4);
		espada.enchant(encantamientos.getOrThrow(Enchantments.KNOCKBACK), 2);
		this.setItemSlot(EquipmentSlot.MAINHAND, espada);

		this.setDropChance(EquipmentSlot.MAINHAND, 0.25F);
	}

	private void invocarCorcelNegro() {
		if (this.monturaInvocada || !(this.level() instanceof ServerLevel serverLevel)) return;
		Horse caballo = EntityType.HORSE.create(serverLevel, EntitySpawnReason.EVENT);
		if (caballo != null) {
			caballo.setPos(this.getX(), this.getY(), this.getZ());
			caballo.setVariant(Variant.BLACK);
			caballo.setTamed(true);
			caballo.equipSaddle(new ItemStack(Items.SADDLE), null);
			caballo.setBodyArmorItem(new ItemStack(Items.DIAMOND_HORSE_ARMOR));
			if (caballo.getAttribute(Attributes.MAX_HEALTH) != null) {
				caballo.getAttribute(Attributes.MAX_HEALTH).setBaseValue(50.0D);
				caballo.setHealth(50.0F);
			}
			if (caballo.getAttribute(Attributes.MOVEMENT_SPEED) != null) {
				caballo.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.32D);
			}
			serverLevel.addFreshEntity(caballo);
			this.startRiding(caballo, true);
			this.monturaInvocada = true;
		}
	}

	@Override
	public void aiStep() {
		super.aiStep();
		if (this.level() instanceof ServerLevel serverLevel) {
			if (!this.monturaInvocada && !this.isPassenger()) {
				this.invocarCorcelNegro();
			}

			int restantes = Math.max(0, MAX_SOLDADOS_TOTALES - this.soldadosInvocadosTotales);
			this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
			this.bossEvent.setName(Component.literal(
				"§5§lCapitán Oscuro §7| §c❤ " + (int) Math.ceil(this.getHealth()) + "/" + (int) this.getMaxHealth() + " §7| §8Legión: " + restantes
			));

			this.verificarFasesDeVida(serverLevel);

			if (this.cooldownOleada > 0) {
				this.cooldownOleada--;
			} else if (this.soldadosInvocadosTotales < MAX_SOLDADOS_TOTALES && this.getTarget() != null) {
				this.invocarOleadaSoldados(serverLevel, 5);
				this.cooldownOleada = 160;
			}
		}
	}

	private void verificarFasesDeVida(ServerLevel serverLevel) {
		float porcentaje = this.getHealth() / this.getMaxHealth();

		if (!this.fase75Activada && porcentaje <= 0.75F) {
			this.fase75Activada = true;
			this.anunciarEnArea(serverLevel, "§5§l[Capitán Oscuro] §c¡Que caiga la tormenta del vacío sobre ustedes!");
			this.ejecutarTormentaRayos(serverLevel);
			this.invocarOleadaSoldados(serverLevel, 6);
		}

		if (!this.fase50Activada && porcentaje <= 0.50F) {
			this.fase50Activada = true;
			this.anunciarEnArea(serverLevel, "§5§l[Capitán Oscuro] §4¡Sientan la furia de la legión oscura!");
			this.ejecutarOndaExpansiva(serverLevel);
			this.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 999999, 1));
			this.addEffect(new MobEffectInstance(MobEffects.SPEED, 999999, 1));
			this.invocarOleadaSoldados(serverLevel, 6);
		}

		if (!this.fase25Activada && porcentaje <= 0.25F) {
			this.fase25Activada = true;
			this.anunciarEnArea(serverLevel, "§5§l[Capitán Oscuro] §d¡No caeré sin llevarme a su ejército!");
			this.ejecutarAtaqueSorpresa(serverLevel);
			this.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 999999, 1));
			this.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 999999, 0));
			this.invocarOleadaSoldados(serverLevel, 8);
		}
	}

	private void invocarOleadaSoldados(ServerLevel serverLevel, int cantidadDeseada) {
		AABB area = this.getBoundingBox().inflate(48.0D);
		List<SoldadoOscuroEntity> activos = serverLevel.getEntitiesOfClass(SoldadoOscuroEntity.class, area, LivingEntity::isAlive);
		int cupo = MAX_SOLDADOS_SIMULTANEOS - activos.size();
		int disponibles = MAX_SOLDADOS_TOTALES - this.soldadosInvocadosTotales;
		int aCrear = Math.min(cantidadDeseada, Math.min(cupo, disponibles));
		if (aCrear <= 0) return;

		this.playSound(SoundEvents.RAID_HORN.value(), 2.0F, 0.75F);
		for (int i = 0; i < aCrear; i++) {
			double angulo = (Math.PI * 2.0D * i) / aCrear;
			double sx = this.getX() + Math.cos(angulo) * 3.5D;
			double sz = this.getZ() + Math.sin(angulo) * 3.5D;
			BlockPos posSpawn = new BlockPos((int) sx, (int) this.getY(), (int) sz);

			SoldadoOscuroEntity soldado = TemplateMod.SOLDADO_OSCURO.create(serverLevel, EntitySpawnReason.EVENT);
			if (soldado != null) {
				soldado.setPos(sx, posSpawn.getY(), sz);
				soldado.finalizeSpawn(serverLevel, serverLevel.getCurrentDifficultyAt(posSpawn), EntitySpawnReason.EVENT, null);
				if (this.getTarget() != null) {
					soldado.setTarget(this.getTarget());
				}
				serverLevel.addFreshEntity(soldado);
				serverLevel.sendParticles(ParticleTypes.LARGE_SMOKE, sx, posSpawn.getY() + 1.0D, sz, 12, 0.3D, 0.5D, 0.3D, 0.02D);
				this.soldadosInvocadosTotales++;
			}
		}
	}

	private void ejecutarTormentaRayos(ServerLevel serverLevel) {
		AABB area = this.getBoundingBox().inflate(24.0D);
		List<LivingEntity> objetivos = serverLevel.getEntitiesOfClass(LivingEntity.class, area,
			e -> e.isAlive() && !(e instanceof CapitanOscuroEntity) && !(e instanceof SoldadoOscuroEntity) && !(e instanceof Horse));
		int rayos = 0;
		for (LivingEntity obj : objetivos) {
			if (rayos >= 5) break;
			var rayo = EntityType.LIGHTNING_BOLT.create(serverLevel, EntitySpawnReason.EVENT);
			if (rayo != null) {
				rayo.setPos(obj.getX(), obj.getY(), obj.getZ());
				serverLevel.addFreshEntity(rayo);
				rayos++;
			}
		}
	}

	private void ejecutarOndaExpansiva(ServerLevel serverLevel) {
		serverLevel.sendParticles(ParticleTypes.WITCH, this.getX(), this.getY() + 1.0D, this.getZ(), 70, 3.0D, 0.5D, 3.0D, 0.1D);
		serverLevel.sendParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY() + 1.0D, this.getZ(), 8, 2.0D, 0.5D, 2.0D, 0.05D);
		this.playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.5F, 0.8F);
		AABB area = this.getBoundingBox().inflate(10.0D);
		List<LivingEntity> cercanos = serverLevel.getEntitiesOfClass(LivingEntity.class, area,
			e -> e.isAlive() && !(e instanceof CapitanOscuroEntity) && !(e instanceof SoldadoOscuroEntity) && !(e instanceof Horse));
		for (LivingEntity obj : cercanos) {
			Vec3 empuje = obj.position().subtract(this.position()).normalize().scale(1.8D);
			obj.setDeltaMovement(empuje.x, 0.85D, empuje.z);
			obj.hurt(this.damageSources().mobAttack(this), 8.0F);
		}
	}

	private void ejecutarAtaqueSorpresa(ServerLevel serverLevel) {
		LivingEntity objetivo = this.getTarget();
		if (objetivo != null) {
			if (this.isPassenger()) {
				this.stopRiding();
			}
			Vec3 detras = objetivo.position().subtract(objetivo.getLookAngle().scale(2.0D));
			this.teleportTo(detras.x, objetivo.getY(), detras.z);
			serverLevel.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.0D, this.getZ(), 50, 0.5D, 1.0D, 0.5D, 0.2D);
			this.playSound(SoundEvents.ENDERMAN_TELEPORT, 1.5F, 0.7F);
		}
	}

	private void anunciarEnArea(ServerLevel serverLevel, String mensaje) {
		for (ServerPlayer jugador : serverLevel.players()) {
			if (jugador.distanceToSqr(this) <= 4096.0D) {
				jugador.sendSystemMessage(Component.literal(mensaje));
			}
		}
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (source.getEntity() instanceof SoldadoOscuroEntity || source.getEntity() instanceof CapitanOscuroEntity) {
			return false;
		}
		return super.hurtServer(level, source, amount);
	}

	@Override
	public void startSeenByPlayer(ServerPlayer player) {
		super.startSeenByPlayer(player);
		this.bossEvent.addPlayer(player);
	}

	@Override
	public void stopSeenByPlayer(ServerPlayer player) {
		super.stopSeenByPlayer(player);
		this.bossEvent.removePlayer(player);
	}

	@Override
	public void die(DamageSource cause) {
		super.die(cause);
		this.bossEvent.removeAllPlayers();
		if (this.level() instanceof ServerLevel serverLevel) {
			this.anunciarEnArea(serverLevel, "§6§l[Victoria] §e¡El Capitán Oscuro ha sido derrotado y su legión se disuelve!");
			this.spawnAtLocation(serverLevel, new ItemStack(Items.NETHERITE_INGOT, 2));
			this.spawnAtLocation(serverLevel, new ItemStack(Items.DIAMOND, 8));
			this.spawnAtLocation(serverLevel, new ItemStack(Items.EMERALD, 16));
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("SoldadosInvocados", this.soldadosInvocadosTotales);
		output.putBoolean("Fase75", this.fase75Activada);
		output.putBoolean("Fase50", this.fase50Activada);
		output.putBoolean("Fase25", this.fase25Activada);
		output.putBoolean("MonturaInvocada", this.monturaInvocada);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.soldadosInvocadosTotales = input.getIntOr("SoldadosInvocados", 0);
		this.fase75Activada = input.getBooleanOr("Fase75", false);
		this.fase50Activada = input.getBooleanOr("Fase50", false);
		this.fase25Activada = input.getBooleanOr("Fase25", false);
		this.monturaInvocada = input.getBooleanOr("MonturaInvocada", false);
	}
}
