package com.yolger.guardia.entity;

import com.yolger.guardia.TemplateMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class CapitanOscuroEntity extends Monster {

	private final ServerBossEvent barraJefe = new ServerBossEvent(
			Component.literal("Capitán Oscuro — Legión del Vacío (50)"),
			BossEvent.BossBarColor.PURPLE,
			BossEvent.BossBarOverlay.PROGRESS
	);

	private int soldadosInvocadosTotales = 0;
	private static final int MAX_SOLDADOS_LEGION = 50;
	private static final int TAMANO_OLEADA = 10;

	private boolean fase75Activada = false;
	private boolean fase50Activada = false;
	private boolean fase25Activada = false;
	private int cooldownRefuerzos = 60;

	public CapitanOscuroEntity(EntityType<? extends Monster> entityType, net.minecraft.world.level.Level level) {
		super(entityType, level);
		this.xpReward = 150;
		this.setPersistenceRequired();
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 160.0D)
				.add(Attributes.MOVEMENT_SPEED, 0.34D)
				.add(Attributes.ATTACK_DAMAGE, 12.0D)
				.add(Attributes.ARMOR, 10.0D)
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
		this.equiparArsenalOscuro();
		this.setCustomName(Component.literal("Capitán Oscuro"));
		this.setCustomNameVisible(true);
		return data;
	}

	public void equiparArsenalOscuro() {
		ItemStack espada = new ItemStack(Items.NETHERITE_SWORD);
		var registroEnc = this.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		Holder<Enchantment> filo = registroEnc.getOrThrow(Enchantments.SHARPNESS);
		Holder<Enchantment> empuje = registroEnc.getOrThrow(Enchantments.KNOCKBACK);
		espada.enchant(filo, 4);
		espada.enchant(empuje, 2);

		this.setItemSlot(EquipmentSlot.MAINHAND, espada);
		this.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.NETHERITE_HELMET));
		this.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.NETHERITE_CHESTPLATE));
		this.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.NETHERITE_LEGGINGS));
		this.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.NETHERITE_BOOTS));

		for (EquipmentSlot slot : EquipmentSlot.values()) {
			this.setDropChance(slot, 0.0F);
		}
	}

	@Override
	public void startSeenByPlayer(ServerPlayer player) {
		super.startSeenByPlayer(player);
		this.barraJefe.addPlayer(player);
	}

	@Override
	public void stopSeenByPlayer(ServerPlayer player) {
		super.stopSeenByPlayer(player);
		this.barraJefe.removePlayer(player);
	}

	@Override
	protected void customServerAiStep(ServerLevel serverLevel) {
		super.customServerAiStep(serverLevel);

		float porcentaje = this.getHealth() / this.getMaxHealth();
		this.barraJefe.setProgress(Math.max(0.0F, Math.min(1.0F, porcentaje)));

		int restantes = Math.max(0, MAX_SOLDADOS_LEGION - this.soldadosInvocadosTotales);
		this.barraJefe.setName(Component.literal("Capitán Oscuro — Refuerzos: " + restantes + "/" + MAX_SOLDADOS_LEGION));

		if (this.getTarget() != null && this.getTarget().isAlive()) {
			if (this.cooldownRefuerzos > 0) {
				this.cooldownRefuerzos--;
			} else if (this.soldadosInvocadosTotales < MAX_SOLDADOS_LEGION) {
				this.intentarInvocarOleada(serverLevel);
				this.cooldownRefuerzos = 120;
			}
		}

		if (!this.fase75Activada && porcentaje <= 0.75F) {
			this.fase75Activada = true;
			this.activarFase75TormentaRayos(serverLevel);
		}
		if (!this.fase50Activada && porcentaje <= 0.50F) {
			this.fase50Activada = true;
			this.activarFase50OndaExpansiva(serverLevel);
		}
		if (!this.fase25Activada && porcentaje <= 0.25F) {
			this.fase25Activada = true;
			this.activarFase25UltimaResistencia(serverLevel);
		}
	}

	private void intentarInvocarOleada(ServerLevel serverLevel) {
		AABB area = this.getBoundingBox().inflate(48.0D);
		List<SoldadoOscuroEntity> activos = serverLevel.getEntitiesOfClass(SoldadoOscuroEntity.class, area, LivingEntity::isAlive);
		if (activos.size() > 4) {
			return;
		}

		int porInvocar = Math.min(TAMANO_OLEADA, MAX_SOLDADOS_LEGION - this.soldadosInvocadosTotales);
		if (porInvocar <= 0) {
			return;
		}

		serverLevel.playSound(null, this.blockPosition(), SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 2.5F, 0.75F);
		this.avisarJugadoresCercanos(serverLevel, "§5[Capitán Oscuro] §c¡A la carga, mi legión! (" + porInvocar + " soldados)");

		for (int i = 0; i < porInvocar; i++) {
			SoldadoOscuroEntity soldado = TemplateMod.SOLDADO_OSCURO.create(serverLevel, EntitySpawnReason.EVENT);
			if (soldado != null) {
				double angulo = (2.0D * Math.PI * i) / porInvocar;
				double rx = this.getX() + Math.cos(angulo) * 4.5D;
				double rz = this.getZ() + Math.sin(angulo) * 4.5D;
				int ry = serverLevel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(rx), (int) Math.floor(rz));
				if (ry <= serverLevel.getMinY()) {
					ry = (int) this.getY();
				}
				soldado.snapTo(rx, ry, rz, this.getYRot(), 0.0F);
				soldado.finalizeSpawn(serverLevel, serverLevel.getCurrentDifficultyAt(BlockPos.containing(rx, ry, rz)), EntitySpawnReason.EVENT, null);
				if (this.getTarget() != null) {
					soldado.setTarget(this.getTarget());
				}
				serverLevel.addFreshEntity(soldado);
				this.soldadosInvocadosTotales++;
			}
		}
	}

	private void activarFase75TormentaRayos(ServerLevel serverLevel) {
		this.avisarJugadoresCercanos(serverLevel, "§5[Capitán Oscuro] §e¡Fase 2 (75%): Que caiga la tormenta del vacío sobre ustedes!");
		AABB area = this.getBoundingBox().inflate(24.0D);
		List<LivingEntity> enemigos = serverLevel.getEntitiesOfClass(LivingEntity.class, area,
				e -> e.isAlive() && !(e instanceof CapitanOscuroEntity) && !(e instanceof SoldadoOscuroEntity));

		int rayos = 0;
		for (LivingEntity objetivo : enemigos) {
			if (rayos >= 6) break;
			LightningBolt rayo = EntityType.LIGHTNING_BOLT.create(serverLevel, EntitySpawnReason.EVENT);
			if (rayo != null) {
				rayo.snapTo(objetivo.getX(), objetivo.getY(), objetivo.getZ());
				serverLevel.addFreshEntity(rayo);
				rayos++;
			}
		}
		this.intentarInvocarOleada(serverLevel);
	}

	private void activarFase50OndaExpansiva(ServerLevel serverLevel) {
		this.avisarJugadoresCercanos(serverLevel, "§5[Capitán Oscuro] §d¡Fase 3 (50%): Onda del Vacío y Furia Oscura!");
		this.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 20 * 45, 1));
		this.addEffect(new MobEffectInstance(MobEffects.SPEED, 20 * 45, 1));

		serverLevel.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 2.0F, 0.7F);
		serverLevel.sendParticles(ParticleTypes.WITCH, this.getX(), this.getY() + 1.0D, this.getZ(), 70, 3.0D, 0.6D, 3.0D, 0.1D);
		serverLevel.sendParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY() + 1.0D, this.getZ(), 10, 2.0D, 0.5D, 2.0D, 0.05D);

		AABB area = this.getBoundingBox().inflate(10.0D);
		List<LivingEntity> cercanos = serverLevel.getEntitiesOfClass(LivingEntity.class, area,
				e -> e.isAlive() && !(e instanceof CapitanOscuroEntity) && !(e instanceof SoldadoOscuroEntity));

		for (LivingEntity victima : cercanos) {
			victima.hurtServer(serverLevel, this.damageSources().mobAttack(this), 10.0F);
			Vec3 empuje = victima.position().subtract(this.position()).normalize().scale(1.8D);
			victima.setDeltaMovement(empuje.x, 0.75D, empuje.z);
			victima.hurtMarked = true;
		}
	}

	private void activarFase25UltimaResistencia(ServerLevel serverLevel) {
		this.avisarJugadoresCercanos(serverLevel, "§5[Capitán Oscuro] §4¡Fase Final (25%): No caeré tan fácil!");
		this.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 20 * 60, 1));
		this.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 20 * 60, 0));

		LivingEntity objetivo = this.getTarget();
		if (objetivo != null && objetivo.isAlive()) {
			Vec3 mirada = objetivo.getLookAngle().normalize();
			double tx = objetivo.getX() - mirada.x * 2.0D;
			double tz = objetivo.getZ() - mirada.z * 2.0D;
			this.teleportTo(tx, objetivo.getY(), tz);
			serverLevel.playSound(null, this.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.5F, 0.8F);
			serverLevel.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.0D, this.getZ(), 50, 0.6D, 1.0D, 0.6D, 0.2D);
		}
		this.intentarInvocarOleada(serverLevel);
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
		super.die(source);
		this.barraJefe.removeAllPlayers();
		if (this.level() instanceof ServerLevel serverLevel) {
			this.avisarJugadoresCercanos(serverLevel, "§a¡El Capitán Oscuro ha sido derrotado y su legión dispersada!");
			this.spawnAtLocation(serverLevel, new ItemStack(Items.DIAMOND, 8));
			this.spawnAtLocation(serverLevel, new ItemStack(Items.EMERALD, 16));
			this.spawnAtLocation(serverLevel, new ItemStack(Items.NETHERITE_SCRAP, 2));
		}
	}

	private void avisarJugadoresCercanos(ServerLevel serverLevel, String mensaje) {
		for (ServerPlayer player : serverLevel.players()) {
			if (player.distanceToSqr(this) <= 64.0D * 64.0D) {
				player.sendSystemMessage(Component.literal(mensaje));
			}
		}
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
