package com.yolger.guardia.entity;

import com.yolger.guardia.TemplateMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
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
import net.minecraft.world.entity.LightningBolt;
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
	private final ServerBossEvent bossBar = new ServerBossEvent(
		Component.literal("§5§lCapitán Oscuro — Legión del Vacío"),
		BossEvent.BossBarColor.PURPLE,
		BossEvent.BossBarOverlay.PROGRESS
	);

	private int soldadosInvocadosTotales = 0;
	private static final int MAX_SOLDADOS_EJERCITO = 50;
	private static final int TAMANO_OLEADA = 10;

	private boolean fase75Activada = false;
	private boolean fase50Activada = false;
	private boolean fase25Activada = false;
	private int cooldownRefuerzos = 0;

	public CapitanOscuroEntity(EntityType<? extends Monster> type, Level level) {
		super(type, level);
		this.xpReward = 250;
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
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.75D)
			.add(Attributes.FOLLOW_RANGE, 48.0D);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.25D, true));
		this.goalSelector.addGoal(2, new WaterAvoidingRandomStrollGoal(this, 0.9D));
		this.goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 16.0F));
		this.goalSelector.addGoal(4, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this, CapitanOscuroEntity.class, SoldadoOscuroEntity.class).setAlertOthers());
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
		this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, AldeanoGuardiaEntity.class, true));
	}

	@Nullable
	@Override
	public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, @Nullable SpawnGroupData spawnData) {
		SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnData);

		ItemStack espada = new ItemStack(Items.NETHERITE_SWORD);
		var enchReg = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		espada.enchant(enchReg.getOrThrow(Enchantments.SHARPNESS), 4);
		espada.enchant(enchReg.getOrThrow(Enchantments.KNOCKBACK), 2);
		this.setItemSlot(EquipmentSlot.MAINHAND, espada);
		this.setDropChance(EquipmentSlot.MAINHAND, 0.25F);

		if (level instanceof ServerLevel serverLevel) {
			invocarCorcelNegro(serverLevel);
			invocarOleadaSoldados(serverLevel);
		}
		return data;
	}

	private void invocarCorcelNegro(ServerLevel serverLevel) {
		Horse caballo = EntityType.HORSE.create(serverLevel, EntitySpawnReason.EVENT);
		if (caballo != null) {
			caballo.setPos(this.getX(), this.getY(), this.getZ());
			caballo.setComponent(DataComponents.HORSE_VARIANT, Variant.BLACK);
			caballo.setTamed(true);
			caballo.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
			caballo.setItemSlot(EquipmentSlot.BODY, new ItemStack(Items.DIAMOND_HORSE_ARMOR));
			if (caballo.getAttribute(Attributes.MAX_HEALTH) != null) {
				caballo.getAttribute(Attributes.MAX_HEALTH).setBaseValue(50.0D);
				caballo.setHealth(50.0F);
			}
			if (caballo.getAttribute(Attributes.MOVEMENT_SPEED) != null) {
				caballo.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.32D);
			}
			serverLevel.addFreshEntity(caballo);
			this.startRiding(caballo, true, true);
		}
	}

	@Override
	protected void customServerAiStep(ServerLevel serverLevel) {
		super.customServerAiStep(serverLevel);

		float pctVida = this.getHealth() / this.getMaxHealth();
		this.bossBar.setProgress(Math.max(0.0F, Math.min(1.0F, pctVida)));
		int restantes = Math.max(0, MAX_SOLDADOS_EJERCITO - this.soldadosInvocadosTotales);
		this.bossBar.setName(Component.literal("§5§lCapitán Oscuro §7| §dTropa reserva: " + restantes + "/" + MAX_SOLDADOS_EJERCITO));

		if (this.cooldownRefuerzos > 0) {
			this.cooldownRefuerzos--;
		} else if (this.getTarget() != null && this.soldadosInvocadosTotales < MAX_SOLDADOS_EJERCITO) {
			invocarOleadaSoldados(serverLevel);
			this.cooldownRefuerzos = 200;
		}

		if (!this.fase75Activada && pctVida <= 0.75F) {
			this.fase75Activada = true;
			ejecutarAtaqueFase75(serverLevel);
		}
		if (!this.fase50Activada && pctVida <= 0.50F) {
			this.fase50Activada = true;
			ejecutarAtaqueFase50(serverLevel);
		}
		if (!this.fase25Activada && pctVida <= 0.25F) {
			this.fase25Activada = true;
			ejecutarAtaqueFase25(serverLevel);
		}
	}

	private void invocarOleadaSoldados(ServerLevel serverLevel) {
		if (this.soldadosInvocadosTotales >= MAX_SOLDADOS_EJERCITO) return;

		AABB area = this.getBoundingBox().inflate(48.0D);
		List<SoldadoOscuroEntity> activos = serverLevel.getEntitiesOfClass(SoldadoOscuroEntity.class, area, LivingEntity::isAlive);
		int huecosDisponibles = Math.max(0, TAMANO_OLEADA - activos.size());
		int porInvocar = Math.min(huecosDisponibles, MAX_SOLDADOS_EJERCITO - this.soldadosInvocadosTotales);

		if (porInvocar <= 0) return;

		this.playSound(SoundEvents.RAID_HORN.value(), 2.5F, 0.7F);
		for (int i = 0; i < porInvocar; i++) {
			double angulo = (2.0D * Math.PI * i) / porInvocar;
			double rx = this.getX() + Math.cos(angulo) * 4.5D;
			double rz = this.getZ() + Math.sin(angulo) * 4.5D;
			BlockPos posSpawn = BlockPos.containing(rx, this.getY(), rz);

			SoldadoOscuroEntity soldado = TemplateMod.SOLDADO_OSCURO.create(serverLevel, EntitySpawnReason.EVENT);
			if (soldado != null) {
				soldado.setPos(posSpawn.getX() + 0.5D, posSpawn.getY(), posSpawn.getZ() + 0.5D);
				soldado.finalizeSpawn(serverLevel, serverLevel.getCurrentDifficultyAt(posSpawn), EntitySpawnReason.EVENT, null);
				if (this.getTarget() != null) {
					soldado.setTarget(this.getTarget());
				}
				serverLevel.addFreshEntity(soldado);
				serverLevel.sendParticles(ParticleTypes.PORTAL, soldado.getX(), soldado.getY() + 1.0D, soldado.getZ(), 18, 0.4D, 0.6D, 0.4D, 0.05D);
				this.soldadosInvocadosTotales++;
			}
		}
	}

	private void ejecutarAtaqueFase75(ServerLevel serverLevel) {
		avisarCercanos(serverLevel, "§5[Capitán Oscuro] §c¡Que caiga la tormenta del vacío sobre ustedes!");
		this.playSound(SoundEvents.LIGHTNING_BOLT_THUNDER, 2.0F, 0.8F);

		AABB area = this.getBoundingBox().inflate(24.0D);
		List<LivingEntity> objetivos = serverLevel.getEntitiesOfClass(LivingEntity.class, area,
			e -> e.isAlive() && !(e instanceof CapitanOscuroEntity) && !(e instanceof SoldadoOscuroEntity) && !(e instanceof Horse));

		int rayos = 0;
		for (LivingEntity obj : objetivos) {
			if (rayos >= 5) break;
			LightningBolt rayo = EntityType.LIGHTNING_BOLT.create(serverLevel, EntitySpawnReason.EVENT);
			if (rayo != null) {
				rayo.setPos(obj.getX(), obj.getY(), obj.getZ());
				serverLevel.addFreshEntity(rayo);
				rayos++;
			}
		}
		invocarOleadaSoldados(serverLevel);
	}

	private void ejecutarAtaqueFase50(ServerLevel serverLevel) {
		avisarCercanos(serverLevel, "§5[Capitán Oscuro] §d¡Nadie detendrá a la legión oscura!");
		this.playSound(SoundEvents.WARDEN_SONIC_BOOM, 2.5F, 0.85F);
		serverLevel.sendParticles(ParticleTypes.WITCH, this.getX(), this.getY() + 1.0D, this.getZ(), 70, 3.0D, 0.5D, 3.0D, 0.1D);
		serverLevel.sendParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY() + 1.0D, this.getZ(), 12, 2.5D, 0.5D, 2.5D, 0.05D);

		this.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 600, 1));
		this.addEffect(new MobEffectInstance(MobEffects.SPEED, 600, 1));

		AABB area = this.getBoundingBox().inflate(10.0D);
		List<LivingEntity> cercanos = serverLevel.getEntitiesOfClass(LivingEntity.class, area,
			e -> e.isAlive() && !(e instanceof CapitanOscuroEntity) && !(e instanceof SoldadoOscuroEntity) && !(e instanceof Horse));

		for (LivingEntity enemigo : cercanos) {
			Vec3 empuje = enemigo.position().subtract(this.position()).normalize().scale(2.2D);
			enemigo.setDeltaMovement(empuje.x, 0.85D, empuje.z);
			enemigo.hurtMarked = true;
			enemigo.hurtServer(serverLevel, this.damageSources().mobAttack(this), 10.0F);
		}
		invocarOleadaSoldados(serverLevel);
	}

	private void ejecutarAtaqueFase25(ServerLevel serverLevel) {
		avisarCercanos(serverLevel, "§5[Capitán Oscuro] §4¡Si caigo, los llevaré conmigo al abismo!");
		this.playSound(SoundEvents.ENDERMAN_TELEPORT, 2.0F, 0.6F);

		this.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 800, 1));
		this.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 800, 0));

		LivingEntity objetivo = this.getTarget();
		if (objetivo != null) {
			if (this.isPassenger()) {
				this.stopRiding();
			}
			Vec3 atras = objetivo.position().subtract(objetivo.getLookAngle().scale(2.0D));
			this.teleportTo(atras.x, objetivo.getY(), atras.z);
			serverLevel.sendParticles(ParticleTypes.REVERSE_PORTAL, this.getX(), this.getY() + 1.0D, this.getZ(), 50, 0.6D, 1.0D, 0.6D, 0.1D);
		}
		invocarOleadaSoldados(serverLevel);
	}

	private void avisarCercanos(ServerLevel serverLevel, String mensaje) {
		for (ServerPlayer p : serverLevel.getPlayers(player -> player.distanceToSqr(this) <= 4096.0D)) {
			p.sendSystemMessage(Component.literal(mensaje));
		}
	}

	@Override
	public boolean hurtServer(ServerLevel serverLevel, DamageSource source, float amount) {
		if (source.getEntity() instanceof SoldadoOscuroEntity || source.getEntity() instanceof CapitanOscuroEntity) {
			return false;
		}
		return super.hurtServer(serverLevel, source, amount);
	}

	@Override
	public void startSeenByPlayer(ServerPlayer player) {
		super.startSeenByPlayer(player);
		this.bossBar.addPlayer(player);
	}

	@Override
	public void stopSeenByPlayer(ServerPlayer player) {
		super.stopSeenByPlayer(player);
		this.bossBar.removePlayer(player);
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		this.bossBar.removeAllPlayers();
		if (this.level() instanceof ServerLevel serverLevel) {
			avisarCercanos(serverLevel, "§a§l¡VICTORIA! El Capitán Oscuro y su legión han sido derrotados.");
			this.spawnAtLocation(serverLevel, new ItemStack(Items.NETHER_STAR, 1));
			this.spawnAtLocation(serverLevel, new ItemStack(Items.DIAMOND_BLOCK, 2));
			this.spawnAtLocation(serverLevel, new ItemStack(Items.EMERALD_BLOCK, 4));
		}
	}

	@Override
	public boolean removeWhenFarAway(double distanceToClosestPlayer) {
		return false;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("SoldadosInvocados", this.soldadosInvocadosTotales);
		output.putBoolean("Fase75", this.fase75Activada);
		output.putBoolean("Fase50", this.fase50Activada);
		output.putBoolean("Fase25", this.fase25Activada);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.soldadosInvocadosTotales = input.getIntOr("SoldadosInvocados", 0);
		this.fase75Activada = input.getBooleanOr("Fase75", false);
		this.fase50Activada = input.getBooleanOr("Fase50", false);
		this.fase25Activada = input.getBooleanOr("Fase25", false);
	}
}
