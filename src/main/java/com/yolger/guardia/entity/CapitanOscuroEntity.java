package com.yolger.guardia.entity;

import com.yolger.guardia.TemplateMod;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class CapitanOscuroEntity extends Monster {
	private final ServerBossEvent bossBar = new ServerBossEvent(
		Component.literal("Capitán Oscuro de la Legión"),
		BossEvent.BossBarColor.PURPLE,
		BossEvent.BossBarOverlay.PROGRESS
	);

	private int soldadosInvocadosTotal = 0;
	private static final int MAX_SOLDADOS_TOTAL = 50;
	private static final int MAX_SOLDADOS_ACTIVOS = 10;

	private boolean fase75Activada = false;
	private boolean fase50Activada = false;
	private boolean fase25Activada = false;
	private int cooldownInvocacion = 40;

	public CapitanOscuroEntity(EntityType<? extends Monster> type, Level level) {
		super(type, level);
		this.xpReward = 250;
		this.setPersistenceRequired();
		this.equiparEquipoInicial();
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 160.0D)
			.add(Attributes.MOVEMENT_SPEED, 0.31D)
			.add(Attributes.ATTACK_DAMAGE, 11.0D)
			.add(Attributes.ARMOR, 10.0D)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.75D)
			.add(Attributes.FOLLOW_RANGE, 64.0D);
	}

	private void equiparEquipoInicial() {
		if (!this.level().isClientSide()) {
			ItemStack espada = new ItemStack(Items.NETHERITE_SWORD);
			var registroEnc = this.level().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
			espada.enchant(registroEnc.getOrThrow(Enchantments.SHARPNESS), 4);
			espada.enchant(registroEnc.getOrThrow(Enchantments.KNOCKBACK), 2);
			this.setItemSlot(EquipmentSlot.MAINHAND, espada);
			this.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.NETHERITE_HELMET));
			this.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.NETHERITE_CHESTPLATE));
			this.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.NETHERITE_LEGGINGS));
			this.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.NETHERITE_BOOTS));

			for (EquipmentSlot slot : EquipmentSlot.values()) {
				this.setDropChance(slot, 0.0F);
			}
		}
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.25D, true));
		this.goalSelector.addGoal(2, new WaterAvoidingRandomStrollGoal(this, 0.85D));
		this.goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 16.0F));
		this.goalSelector.addGoal(4, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this, CapitanOscuroEntity.class, SoldadoOscuroEntity.class).setAlertOthers());
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
		this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, AldeanoGuardiaEntity.class, true));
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
	public void aiStep() {
		super.aiStep();
		if (this.level() instanceof ServerLevel serverLevel) {
			float porcentaje = this.getHealth() / this.getMaxHealth();
			this.bossBar.setProgress(Math.max(0.0F, Math.min(1.0F, porcentaje)));

			int corazones = (int) Math.ceil(this.getHealth() / 2.0F);
			int maxCorazones = (int) Math.ceil(this.getMaxHealth() / 2.0F);
			this.setCustomName(Component.literal("§5§lCapitán Oscuro §c❤ " + corazones + "/" + maxCorazones + " §7[" + (MAX_SOLDADOS_TOTAL - soldadosInvocadosTotal) + " tropa]"));
			this.setCustomNameVisible(true);

			if (this.getTarget() != null && this.getTarget().isAlive()) {
				if (this.cooldownInvocacion > 0) {
					this.cooldownInvocacion--;
				} else {
					this.gestionarOleadaSoldados(serverLevel, 10);
					this.cooldownInvocacion = 100;
				}
			}

			if (!this.fase75Activada && porcentaje <= 0.75F) {
				this.fase75Activada = true;
				this.activarFase75TormentaRayos(serverLevel);
			}
			if (!this.fase50Activada && porcentaje <= 0.50F) {
				this.fase50Activada = true;
				this.activarFase50OndaVacio(serverLevel);
			}
			if (!this.fase25Activada && porcentaje <= 0.25F) {
				this.fase25Activada = true;
				this.activarFase25UltimaResistencia(serverLevel);
			}
		}
	}

	private void gestionarOleadaSoldados(ServerLevel serverLevel, int limiteActivos) {
		if (this.soldadosInvocadosTotal >= MAX_SOLDADOS_TOTAL) {
			return;
		}
		AABB area = this.getBoundingBox().inflate(48.0D);
		List<SoldadoOscuroEntity> activos = serverLevel.getEntitiesOfClass(SoldadoOscuroEntity.class, area, LivingEntity::isAlive);
		int faltan = Math.min(limiteActivos - activos.size(), MAX_SOLDADOS_TOTAL - this.soldadosInvocadosTotal);
		if (faltan <= 0) {
			return;
		}

		for (int i = 0; i < faltan; i++) {
			double angulo = (2.0D * Math.PI * i) / faltan;
			int dx = (int) Math.round(Math.cos(angulo) * 4.5D);
			int dz = (int) Math.round(Math.sin(angulo) * 4.5D);
			BlockPos posBase = this.blockPosition().offset(dx, 0, dz);
			BlockPos posSpawn = serverLevel.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, posBase);
			if (posSpawn.getY() < 10) {
				posSpawn = this.blockPosition();
			}

			SoldadoOscuroEntity soldado = TemplateMod.SOLDADO_OSCURO.create(serverLevel, EntitySpawnReason.EVENT);
			if (soldado != null) {
				soldado.setPos(posSpawn.getX() + 0.5D, posSpawn.getY(), posSpawn.getZ() + 0.5D);
				soldado.setCapitanId(this.getUUID());
				if (this.getTarget() != null) {
					soldado.setTarget(this.getTarget());
				}
				serverLevel.addFreshEntity(soldado);
				serverLevel.sendParticles(ParticleTypes.SMOKE, soldado.getX(), soldado.getY() + 1.0D, soldado.getZ(), 12, 0.3D, 0.5D, 0.3D, 0.02D);
				this.soldadosInvocadosTotal++;
			}
		}
		serverLevel.playSound(null, this.blockPosition(), SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 2.0F, 0.85F);
	}

	private void activarFase75TormentaRayos(ServerLevel serverLevel) {
		this.avisarJugadores(serverLevel, "§5[Capitán Oscuro] §c¡75% de vida! ¡Invoco la tormenta de rayos del Vacío!");
		AABB area = this.getBoundingBox().inflate(24.0D);
		List<LivingEntity> enemigos = serverLevel.getEntitiesOfClass(LivingEntity.class, area,
			e -> e.isAlive() && !(e instanceof CapitanOscuroEntity) && !(e instanceof SoldadoOscuroEntity));

		int rayos = 0;
		for (LivingEntity enemigo : enemigos) {
			if (rayos >= 6) break;
			LightningBolt rayo = EntityType.LIGHTNING_BOLT.create(serverLevel, EntitySpawnReason.EVENT);
			if (rayo != null) {
				rayo.setPos(enemigo.getX(), enemigo.getY(), enemigo.getZ());
				serverLevel.addFreshEntity(rayo);
				rayos++;
			}
		}
		this.gestionarOleadaSoldados(serverLevel, MAX_SOLDADOS_ACTIVOS);
	}

	private void activarFase50OndaVacio(ServerLevel serverLevel) {
		this.avisarJugadores(serverLevel, "§5[Capitán Oscuro] §c¡50% de vida! ¡Furia del Vacío y onda expansiva!");
		this.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 20 * 60, 1));
		this.addEffect(new MobEffectInstance(MobEffects.SPEED, 20 * 60, 1));

		serverLevel.sendParticles(ParticleTypes.DRAGON_BREATH, this.getX(), this.getY() + 1.0D, this.getZ(), 80, 3.0D, 0.5D, 3.0D, 0.1D);
		serverLevel.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 2.0F, 0.8F);

		AABB area = this.getBoundingBox().inflate(10.0D);
		List<LivingEntity> cercanos = serverLevel.getEntitiesOfClass(LivingEntity.class, area,
			e -> e.isAlive() && !(e instanceof CapitanOscuroEntity) && !(e instanceof SoldadoOscuroEntity));

		for (LivingEntity objetivo : cercanos) {
			Vec3 empuje = objetivo.position().subtract(this.position()).normalize().scale(2.2D);
			objetivo.push(empuje.x, 0.85D, empuje.z);
			objetivo.hurtServer(serverLevel, this.damageSources().mobAttack(this), 10.0F);
		}
		this.gestionarOleadaSoldados(serverLevel, MAX_SOLDADOS_ACTIVOS);
	}

	private void activarFase25UltimaResistencia(ServerLevel serverLevel) {
		this.avisarJugadores(serverLevel, "§5[Capitán Oscuro] §c¡25% de vida! ¡Nadie saldrá vivo del End!");
		this.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 20 * 90, 1));
		this.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 20 * 90, 0));

		LivingEntity objetivo = this.getTarget();
		if (objetivo != null && objetivo.isAlive()) {
			Vec3 detras = objetivo.position().subtract(objetivo.getLookAngle().scale(2.0D));
			this.teleportTo(detras.x, objetivo.getY(), detras.z);
			serverLevel.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.0D, this.getZ(), 50, 0.5D, 1.0D, 0.5D, 0.2D);
			serverLevel.playSound(null, this.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.5F, 0.7F);
		}
		this.gestionarOleadaSoldados(serverLevel, MAX_SOLDADOS_ACTIVOS);
	}

	private void avisarJugadores(ServerLevel serverLevel, String mensaje) {
		for (ServerPlayer player : serverLevel.players()) {
			if (player.distanceToSqr(this) <= 6400.0D) {
				player.displayClientMessage(Component.literal(mensaje), false);
			}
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
	public void die(DamageSource source) {
		if (this.level() instanceof ServerLevel serverLevel) {
			this.avisarJugadores(serverLevel, "§a§l¡El Capitán Oscuro ha sido derrotado! ¡La Legión del Vacío cae!");
			serverLevel.addFreshEntity(new ItemEntity(serverLevel, this.getX(), this.getY() + 0.5D, this.getZ(), new ItemStack(Items.DIAMOND, 8)));
			serverLevel.addFreshEntity(new ItemEntity(serverLevel, this.getX(), this.getY() + 0.5D, this.getZ(), new ItemStack(Items.EMERALD_BLOCK, 2)));
			serverLevel.addFreshEntity(new ItemEntity(serverLevel, this.getX(), this.getY() + 0.5D, this.getZ(), new ItemStack(Items.NETHERITE_INGOT, 1)));
		}
		super.die(source);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("SoldadosInvocadosTotal", this.soldadosInvocadosTotal);
		output.putBoolean("Fase75", this.fase75Activada);
		output.putBoolean("Fase50", this.fase50Activada);
		output.putBoolean("Fase25", this.fase25Activada);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.soldadosInvocadosTotal = input.getIntOr("SoldadosInvocadosTotal", 0);
		this.fase75Activada = input.getBooleanOr("Fase75", false);
		this.fase50Activada = input.getBooleanOr("Fase50", false);
		this.fase25Activada = input.getBooleanOr("Fase25", false);
	}
}
