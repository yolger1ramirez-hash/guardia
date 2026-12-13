package com.yolger.guardia.entity;

import java.util.EnumSet;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public class AldeanoGuardiaEntity extends PathfinderMob implements RangedAttackMob {
	private RangedAttackGoal metaArco;
	private MeleeAttackGoal metaCuerpoACuerpo;
	private UUID duenoUuid;
	private boolean quieto = false;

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
	}

	public Player getDueno() {
		if (this.duenoUuid == null || this.level() == null) {
			return null;
		}
		return this.level().getPlayerByUUID(this.duenoUuid);
	}

	public boolean estaQuieto() {
		return this.quieto;
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(4, new SeguirDuenoGoal(this, 1.15D, 4.0F, 2.0F));
		this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8D));
		this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0F));
		this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Monster.class, true));

		this.actualizarModoCombate();
	}

	@Override
	public InteractionResult mobInteract(Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);

		if (stack.isEmpty()) {
			if (!this.level().isClientSide() && hand == InteractionHand.MAIN_HAND) {
				if (this.duenoUuid == null) {
					this.setDueno(player);
					player.displayClientMessage(Component.literal("Ahora este guardia te sigue"), true);
				} else if (this.duenoUuid.equals(player.getUUID())) {
					this.quieto = !this.quieto;
					this.getNavigation().stop();
					player.displayClientMessage(
						Component.literal(this.quieto ? "Guardia: Vigilando este punto" : "Guardia: Siguiéndote"),
						true
					);
				}
			}
			return InteractionResult.SUCCESS;
		}

		if (!this.level().isClientSide()) {
			EquipmentSlot slot = this.getEquipmentSlotForItem(stack);
			boolean esArmadura = slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR;
			boolean esEspada = stack.is(ItemTags.SWORDS);
			boolean esArco = stack.getItem() instanceof BowItem;
			boolean esArmaExtra = stack.getItem() instanceof MaceItem
				|| stack.getItem() instanceof TridentItem
				|| stack.is(ItemTags.SPEARS);

			if (esArmadura || esEspada || esArco || esArmaExtra) {
				if (this.duenoUuid == null) {
					this.setDueno(player);
				}
				EquipmentSlot destino = esArmadura ? slot : EquipmentSlot.MAINHAND;
				ItemStack anterior = this.getItemBySlot(destino);
				this.setItemSlot(destino, stack.copyWithCount(1));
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

		if (this.getMainHandItem().getItem() instanceof BowItem) {
			this.goalSelector.addGoal(2, this.metaArco);
		} else {
			this.goalSelector.addGoal(2, this.metaCuerpoACuerpo);
		}
	}

	@Override
	public void performRangedAttack(LivingEntity objetivo, float fuerza) {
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
		output.putBoolean("Quieto", this.quieto);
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
		this.quieto = input.getBooleanOr("Quieto", false);
		this.actualizarModoCombate();
	}

	private static class SeguirDuenoGoal extends Goal {
		private final AldeanoGuardiaEntity guardia;
		private final double velocidad;
		private final float distanciaInicio;
		private final float distanciaParada;
		private Player dueno;
		private int contadorRuta;

		public SeguirDuenoGoal(AldeanoGuardiaEntity guardia, double velocidad, float distanciaInicio, float distanciaParada) {
			this.guardia = guardia;
			this.velocidad = velocidad;
			this.distanciaInicio = distanciaInicio;
			this.distanciaParada = distanciaParada;
			this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			if (this.guardia.estaQuieto() || this.guardia.getTarget() != null) {
				return false;
			}
			Player p = this.guardia.getDueno();
			if (p == null || p.isSpectator() || !p.isAlive()) {
				return false;
			}
			if (this.guardia.distanceToSqr(p) < (double) (this.distanciaInicio * this.distanciaInicio)) {
				return false;
			}
			this.dueno = p;
			return true;
		}

		@Override
		public boolean canContinueToUse() {
			if (this.guardia.estaQuieto() || this.guardia.getTarget() != null || this.dueno == null || !this.dueno.isAlive()) {
				return false;
			}
			return !this.guardia.getNavigation().isDone()
				&& this.guardia.distanceToSqr(this.dueno) > (double) (this.distanciaParada * this.distanciaParada);
		}

		@Override
		public void start() {
			this.contadorRuta = 0;
		}

		@Override
		public void stop() {
			this.dueno = null;
			this.guardia.getNavigation().stop();
		}

		@Override
		public void tick() {
			this.guardia.getLookControl().setLookAt(this.dueno, 10.0F, (float) this.guardia.getMaxHeadXRot());
			if (--this.contadorRuta <= 0) {
				this.contadorRuta = 10;
				if (this.guardia.distanceToSqr(this.dueno) >= 196.0D) {
					this.guardia.snapTo(this.dueno.getX() + 1.5D, this.dueno.getY(), this.dueno.getZ() + 1.5D, this.guardia.getYRot(), this.guardia.getXRot());
					this.guardia.getNavigation().stop();
				} else {
					this.guardia.getNavigation().moveTo(this.dueno, this.velocidad);
				}
			}
		}
	}
}
