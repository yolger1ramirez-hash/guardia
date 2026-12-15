package com.yolger.guardia.entity;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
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
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

public class AldeanoGuardiaEntity extends PathfinderMob implements RangedAttackMob {
	private RangedAttackGoal metaArco;
	private MeleeAttackGoal metaCuerpoACuerpo;
	private UUID duenoUuid;
	private String nombreDueno = "";
	private boolean quieto = false;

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

	private void actualizarNickDueno() {
		if (this.nombreDueno != null && !this.nombreDueno.isEmpty()) {
			this.setCustomName(Component.literal("Guardia de " + this.nombreDueno));
			this.setCustomNameVisible(true);
		}
	}

	public UUID getDuenoUuid() {
		return this.duenoUuid;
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

	public boolean esAliado(LivingEntity entidad) {
		if (entidad == null) {
			return false;
		}
		if (entidad == this) {
			return true;
		}
		if (this.duenoUuid != null) {
			if (entidad instanceof Player p && this.duenoUuid.equals(p.getUUID())) {
				return true;
			}
			if (entidad instanceof AldeanoGuardiaEntity otroGuardia && this.duenoUuid.equals(otroGuardia.getDuenoUuid())) {
				return true;
			}
		}
		if (this.isPassenger() && this.getVehicle() == entidad) {
			return true;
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
		if (atacante instanceof LivingEntity living && this.esAliado(living)) {
			return false;
		}
		return super.hurtServer(serverLevel, source, amount);
	}

	public boolean estaQuieto() {
		return this.quieto;
	}

	public String getTipoTrabajo() {
		return this.tipoTrabajo;
	}

	public void abrirMochila(Player player) {
		if (this.level().isClientSide()) {
			return;
		}
		Component titulo = Component.literal(
			this.nombreDueno != null && !this.nombreDueno.isEmpty()
				? "Mochila de Guardia de " + this.nombreDueno
				: "Mochila del Guardia"
		);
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
			player.displayClientMessage(Component.literal("Guardia: Aquí tienes todo lo recolectado"), true);
		} else {
			player.displayClientMessage(Component.literal("Guardia: Mi mochila está vacía"), true);
		}
	}

	public void intentarMontarCaballo(Player sender) {
		if (this.isPassenger()) {
			sender.displayClientMessage(Component.literal("Guardia: Ya estoy montado"), true);
			return;
		}
		var caballos = this.level().getEntitiesOfClass(
			AbstractHorse.class,
			this.getBoundingBox().inflate(10.0D),
			c -> c.isAlive() && !c.isVehicle() && !c.isBaby()
		);
		AbstractHorse masCercano = null;
		double mejorDist = Double.MAX_VALUE;
		for (AbstractHorse caballo : caballos) {
			double d = this.distanceToSqr(caballo);
			if (d < mejorDist) {
				mejorDist = d;
				masCercano = caballo;
			}
		}
		if (masCercano != null) {
			this.tipoTrabajo = "NINGUNA";
			this.quieto = false;
			if (!masCercano.isTamed() && sender != null) {
				masCercano.tameWithName(sender);
			}
			this.startRiding(masCercano, true, true);
			this.playSound(SoundEvents.ITEM_PICKUP, 0.9F, 1.0F);
			sender.displayClientMessage(Component.literal("Guardia: Montado en el caballo"), true);
		} else {
			sender.displayClientMessage(Component.literal("Guardia: No hay caballos libres cerca"), true);
		}
	}

	public void desmontarCaballo(Player sender) {
		if (this.isPassenger()) {
			this.stopRiding();
			sender.displayClientMessage(Component.literal("Guardia: Me he bajado del caballo"), true);
		} else {
			sender.displayClientMessage(Component.literal("Guardia: No estoy montado"), true);
		}
	}

	public void recibirOrdenChat(String texto, Player sender) {
		if (texto.equals("mochila")) {
			this.abrirMochila(sender);
			return;
		}

		if (texto.equals("dame")) {
			this.soltarMochilaA(sender);
			return;
		}

		if (texto.equals("monta")) {
			this.intentarMontarCaballo(sender);
			return;
		}

		if (texto.equals("baja")) {
			this.desmontarCaballo(sender);
			return;
		}

		if (texto.equals("para")) {
			this.tipoTrabajo = "NINGUNA";
			this.quieto = true;
			this.getNavigation().stop();
			this.equiparHerramienta("COMBATE");
			sender.displayClientMessage(Component.literal("Guardia: Detenido y vigilando"), true);
			return;
		}

		if (texto.equals("sigueme")) {
			this.tipoTrabajo = "NINGUNA";
			this.quieto = false;
			this.equiparHerramienta("COMBATE");
			sender.displayClientMessage(Component.literal("Guardia: Siguiéndote"), true);
			return;
		}

		if (texto.startsWith("tala") || texto.contains("madera") || texto.contains("tronco")) {
			if (this.isPassenger()) {
				this.stopRiding();
			}
			this.tipoTrabajo = "MADERA";
			this.quieto = false;
			this.avisoMochilaLlena = false;
			this.equiparHerramienta("MADERA");
			sender.displayClientMessage(Component.literal("Guardia: Buscando madera para talar"), true);
			return;
		}

		if (texto.startsWith("mina ")) {
			if (this.isPassenger()) {
				this.stopRiding();
			}
			this.quieto = false;
			this.avisoMochilaLlena = false;
			if (texto.contains("tierra")) {
				this.tipoTrabajo = "TIERRA";
				this.equiparHerramienta("PALA");
				sender.displayClientMessage(Component.literal("Guardia: Excavando tierra"), true);
				return;
			} else if (texto.contains("obsidiana") || texto.contains("odsidiana")) {
				this.tipoTrabajo = "OBSIDIANA";
				sender.displayClientMessage(Component.literal("Guardia: Buscando obsidiana"), true);
			} else if (texto.contains("diamante")) {
				this.tipoTrabajo = "DIAMANTE";
				sender.displayClientMessage(Component.literal("Guardia: Buscando diamantes"), true);
			} else if (texto.contains("hierro")) {
				this.tipoTrabajo = "HIERRO";
				sender.displayClientMessage(Component.literal("Guardia: Buscando hierro"), true);
			} else if (texto.contains("carbon") || texto.contains("carbón")) {
				this.tipoTrabajo = "CARBON";
				sender.displayClientMessage(Component.literal("Guardia: Buscando carbón"), true);
			} else if (texto.contains("oro")) {
				this.tipoTrabajo = "ORO";
				sender.displayClientMessage(Component.literal("Guardia: Buscando oro"), true);
			} else {
				this.tipoTrabajo = "PIEDRA";
				sender.displayClientMessage(Component.literal("Guardia: Minando piedra"), true);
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

	public void equiparMejorHerramientaPara(BlockState state) {
		if (this.level() == null || this.level().isClientSide()) {
			return;
		}
		if ((state.is(BlockTags.MINEABLE_WITH_SHOVEL) || state.is(BlockTags.DIRT)) && !this.palaGuardada.isEmpty()) {
			if (!this.getMainHandItem().is(ItemTags.SHOVELS)) {
				this.equiparHerramienta("PALA");
			}
		} else if ((state.is(BlockTags.MINEABLE_WITH_AXE) || state.is(BlockTags.LOGS)) && !this.hachaGuardada.isEmpty()) {
			if (!this.getMainHandItem().is(ItemTags.AXES)) {
				this.equiparHerramienta("MADERA");
			}
		} else if (!this.picoGuardado.isEmpty()) {
			if (!this.getMainHandItem().is(ItemTags.PICKAXES)) {
				this.equiparHerramienta("MINERIA");
			}
		}
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(3, new TrabajarGoal(this));
		this.goalSelector.addGoal(4, new SeguirDuenoGoal(this, 1.15D, 4.0F, 2.0F));
		this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8D));
		this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0F));
		this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new DefenderDuenoGoal(this));
		this.targetSelector.addGoal(2, new AyudarDuenoGoal(this));
		this.targetSelector.addGoal(3, new HurtByTargetGoal(this) {
			@Override
			public boolean canUse() {
				LivingEntity atacante = AldeanoGuardiaEntity.this.getLastHurtByMob();
				if (AldeanoGuardiaEntity.this.esAliado(atacante)) {
					return false;
				}
				return super.canUse();
			}
		});
		this.targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(
			this,
			Monster.class,
			10,
			true,
			false,
			(target, serverLevel) -> !this.esAliado(target)
		));

		this.actualizarModoCombate();
	}

	@Override
	public void aiStep() {
		super.aiStep();

		if (this.level().isClientSide()) {
			return;
		}

		LivingEntity objetivo = this.getTarget();
		if (this.esAliado(objetivo)) {
			this.setTarget(null);
			objetivo = null;
		}

		// Control del caballo si va montado
		if (this.isPassenger() && this.getVehicle() instanceof AbstractHorse caballo) {
			LivingEntity destino = objetivo != null && objetivo.isAlive() ? objetivo : (!this.quieto ? this.getDueno() : null);
			if (destino != null && destino.isAlive()) {
				double distMin = objetivo != null ? 9.0D : 16.0D;
				if (caballo.distanceToSqr(destino) > distMin) {
					caballo.getNavigation().moveTo(destino, 1.35D);
				} else {
					caballo.getNavigation().stop();
				}
			} else {
				caballo.getNavigation().stop();
			}
		}

		// 1. Cambiar a espada/arco/ballesta automáticamente si hay peligro en combate
		if (objetivo != null && objetivo.isAlive()) {
			ItemStack mano = this.getMainHandItem();
			if ((mano.is(ItemTags.PICKAXES) || mano.is(ItemTags.AXES) || mano.is(ItemTags.SHOVELS)) && !this.armaGuardada.isEmpty()) {
				this.equiparHerramienta("COMBATE");
			}
		}

		// 2. Recoger ítems del suelo automáticamente para guardarlos en su mochila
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
						dueno.displayClientMessage(Component.literal("Guardia: ¡Mochila llena! Agáchate + clic derecho o escribe 'dame'"), true);
					}
				}
			}
		}

		// 3. Cubrirse con el escudo contra creepers, flechas/arqueros y cualquier mob si le baja la vida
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
					if (!f.onGround() && f.getOwner() != this && !(f.getOwner() instanceof LivingEntity le && this.esAliado(le)) && f.getDeltaMovement().lengthSqr() > 0.05D) {
						amenaza = f.getOwner() instanceof LivingEntity le ? le : null;
						if (amenaza == null) {
							this.getLookControl().setLookAt(f, 30.0F, 30.0F);
						}
						break;
					}
				}
			}

			if (amenaza == null && objetivo != null && objetivo.isAlive()) {
				boolean esArquero = objetivo instanceof RangedAttackMob
					|| objetivo.getMainHandItem().getItem() instanceof BowItem
					|| objetivo.getMainHandItem().getItem() instanceof CrossbowItem;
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
				f -> !f.onGround() && f.getOwner() != this && !(f.getOwner() instanceof LivingEntity le && this.esAliado(le)) && f.getDeltaMovement().lengthSqr() > 0.05D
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

		// 4. Comer pan automáticamente si le baja la vida
		if (this.cooldownComida > 0) {
			this.cooldownComida--;
		} else if (this.panesGuardados > 0 && this.getHealth() <= this.getMaxHealth() - 4.0F) {
			this.panesGuardados--;
			this.heal(5.0F);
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
					player.displayClientMessage(Component.literal("Ahora este guardia te sigue"), true);
				} else if (this.duenoUuid.equals(player.getUUID())) {
					this.tipoTrabajo = "NINGUNA";
					this.quieto = !this.quieto;
					this.getNavigation().stop();
					this.equiparHerramienta("COMBATE");
					player.displayClientMessage(
						Component.literal(this.quieto ? "Guardia: Vigilando este punto" : "Guardia: Siguiéndote"),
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

			if (esArmadura || esEspada || esArco || esBallesta || esArmaExtra) {
				EquipmentSlot destino = esArmadura ? slot : EquipmentSlot.MAINHAND;
				ItemStack anterior = esArmadura ? this.getItemBySlot(destino) : this.armaGuardada;
				if (esArmadura) {
					this.setItemSlot(destino, stack.copyWithCount(1));
				} else {
					this.armaGuardada = stack.copyWithCount(1);
					this.setItemSlot(EquipmentSlot.MAINHAND, this.armaGuardada.copy());
				}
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

		ItemStack arma = this.getMainHandItem();
		if (arma.getItem() instanceof BowItem || arma.getItem() instanceof CrossbowItem) {
			this.goalSelector.addGoal(2, this.metaArco);
		} else {
			this.goalSelector.addGoal(2, this.metaCuerpoACuerpo);
		}
	}

	@Override
	public void performRangedAttack(LivingEntity objetivo, float fuerza) {
		ItemStack arco = this.getMainHandItem();
		boolean esBallesta = arco.getItem() instanceof CrossbowItem;
		ItemStack flechaItem = this.getProjectile(arco);
		var flecha = ProjectileUtil.getMobArrow(this, flechaItem, esBallesta ? 1.0F : fuerza, arco);

		double dx = objetivo.getX() - this.getX();
		double dy = objetivo.getY(0.3333333333333333D) - flecha.getY();
		double dz = objetivo.getZ() - this.getZ();
		double distancia = Math.sqrt(dx * dx + dz * dz);

		flecha.shoot(dx, dy + distancia * (esBallesta ? 0.1D : 0.2D), dz, esBallesta ? 2.2F : 1.6F, esBallesta ? 4.0F : 8.0F);
		this.playSound(SoundEvents.SKELETON_SHOOT, 1.0F, esBallesta ? 1.2F : 1.0F);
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
		output.putBoolean("Quieto", this.quieto);
		output.putInt("PanesGuardados", this.panesGuardados);
		output.putString("TipoTrabajo", this.tipoTrabajo);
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
		this.actualizarNickDueno();
		this.quieto = input.getBooleanOr("Quieto", false);
		this.panesGuardados = input.getIntOr("PanesGuardados", 0);
		this.tipoTrabajo = input.getStringOr("TipoTrabajo", "NINGUNA");
		ContainerHelper.loadAllItems(input, this.mochila.getItems());
		this.armaGuardada = input.read("ArmaGuardada", ItemStack.CODEC).orElse(ItemStack.EMPTY);
		this.picoGuardado = input.read("PicoGuardado", ItemStack.CODEC).orElse(ItemStack.EMPTY);
		this.hachaGuardada = input.read("HachaGuardada", ItemStack.CODEC).orElse(ItemStack.EMPTY);
		this.palaGuardada = input.read("PalaGuardada", ItemStack.CODEC).orElse(ItemStack.EMPTY);
		this.actualizarModoCombate();
	}

	private static class DefenderDuenoGoal extends TargetGoal {
		private final AldeanoGuardiaEntity guardia;
		private LivingEntity atacanteDueno;
		private int timestamp;

		public DefenderDuenoGoal(AldeanoGuardiaEntity guardia) {
			super(guardia, false);
			this.guardia = guardia;
			this.setFlags(EnumSet.of(Goal.Flag.TARGET));
		}

		@Override
		public boolean canUse() {
			Player dueno = this.guardia.getDueno();
			if (dueno == null) {
				return false;
			}
			this.atacanteDueno = dueno.getLastHurtByMob();
			int i = dueno.getLastHurtByMobTimestamp();
			if (i == this.timestamp || this.atacanteDueno == null || this.guardia.esAliado(this.atacanteDueno)) {
				return false;
			}
			return this.canAttack(this.atacanteDueno, TargetingConditions.DEFAULT);
		}

		@Override
		public void start() {
			this.mob.setTarget(this.atacanteDueno);
			Player dueno = this.guardia.getDueno();
			if (dueno != null) {
				this.timestamp = dueno.getLastHurtByMobTimestamp();
			}
			super.start();
		}
	}

	private static class AyudarDuenoGoal extends TargetGoal {
		private final AldeanoGuardiaEntity guardia;
		private LivingEntity objetivoDueno;
		private int timestamp;

		public AyudarDuenoGoal(AldeanoGuardiaEntity guardia) {
			super(guardia, false);
			this.guardia = guardia;
			this.setFlags(EnumSet.of(Goal.Flag.TARGET));
		}

		@Override
		public boolean canUse() {
			Player dueno = this.guardia.getDueno();
			if (dueno == null) {
				return false;
			}
			this.objetivoDueno = dueno.getLastHurtMob();
			int i = dueno.getLastHurtMobTimestamp();
			if (i == this.timestamp || this.objetivoDueno == null || this.guardia.esAliado(this.objetivoDueno)) {
				return false;
			}
			return this.canAttack(this.objetivoDueno, TargetingConditions.DEFAULT);
		}

		@Override
		public void start() {
			this.mob.setTarget(this.objetivoDueno);
			Player dueno = this.guardia.getDueno();
			if (dueno != null) {
				this.timestamp = dueno.getLastHurtMobTimestamp();
			}
			super.start();
		}
	}

	private static class TrabajarGoal extends Goal {
		private final AldeanoGuardiaEntity guardia;
		private final List<BlockPos> bloquesPilar = new ArrayList<>();
		private BlockPos objetivoPos;
		private int ticksSinAvance = 0;
		private int cooldownAccion = 0;
		private int reescanearCooldown = 0;

		public TrabajarGoal(AldeanoGuardiaEntity guardia) {
			this.guardia = guardia;
			this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			if (this.guardia.estaQuieto() || this.guardia.getTarget() != null || this.guardia.isPassenger()) {
				return false;
			}
			if (!this.bloquesPilar.isEmpty()) {
				return true;
			}
			if (this.guardia.getTipoTrabajo().equals("NINGUNA")) {
				return false;
			}
			this.objetivoPos = this.buscarBloqueObjetivo();
			return this.objetivoPos != null;
		}

		@Override
		public boolean canContinueToUse() {
			if (this.guardia.estaQuieto() || this.guardia.getTarget() != null || this.guardia.isPassenger()) {
				return false;
			}
			if (!this.bloquesPilar.isEmpty()) {
				return true;
			}
			if (this.guardia.getTipoTrabajo().equals("NINGUNA") || this.objetivoPos == null) {
				return false;
			}
			if (this.esMenaProfunda(this.guardia.getTipoTrabajo())) {
				return this.ticksSinAvance < 400;
			}
			return this.esBloqueObjetivo(this.guardia.level().getBlockState(this.objetivoPos)) && this.ticksSinAvance < 240;
		}

		@Override
		public void start() {
			this.ticksSinAvance = 0;
			this.reescanearCooldown = 0;
			String trabajo = this.guardia.getTipoTrabajo();
			if (trabajo.equals("MADERA")) {
				this.guardia.equiparHerramienta("MADERA");
			} else if (trabajo.equals("TIERRA")) {
				this.guardia.equiparHerramienta("PALA");
			} else {
				this.guardia.equiparHerramienta("MINERIA");
			}
		}

		private boolean esMenaProfunda(String trabajo) {
			return trabajo.equals("DIAMANTE")
				|| trabajo.equals("HIERRO")
				|| trabajo.equals("CARBON")
				|| trabajo.equals("ORO")
				|| trabajo.equals("OBSIDIANA");
		}

		private boolean esPeligroso(Level level, BlockPos pos) {
			BlockState state = level.getBlockState(pos);
			return state.getFluidState().is(Fluids.LAVA)
				|| state.is(Blocks.LAVA)
				|| state.is(Blocks.BEDROCK)
				|| state.getDestroySpeed(level, pos) < 0.0F;
		}

		private boolean hayLavaAlrededor(Level level, BlockPos pos) {
			if (this.esPeligroso(level, pos) || this.esPeligroso(level, pos.below())) {
				return true;
			}
			for (Direction dir : Direction.Plane.HORIZONTAL) {
				if (level.getBlockState(pos.relative(dir)).getFluidState().is(Fluids.LAVA)) {
					return true;
				}
			}
			return false;
		}

		private void picarBloqueSeguro(Level level, BlockPos pos) {
			BlockState state = level.getBlockState(pos);
			if (state.isAir() || state.getDestroySpeed(level, pos) < 0.0F) {
				return;
			}
			this.guardia.equiparMejorHerramientaPara(state);
			this.guardia.swing(InteractionHand.MAIN_HAND);
			level.destroyBlock(pos, true, this.guardia);
		}

		@Override
		public void tick() {
			Level level = this.guardia.level();
			String trabajo = this.guardia.getTipoTrabajo();

			if (this.cooldownAccion > 0) {
				this.cooldownAccion--;
				return;
			}

			// Si no hay trabajo activo pero quedan piedras de un pilar, desmontar el pilar para bajar
			if (trabajo.equals("NINGUNA") && !this.bloquesPilar.isEmpty()) {
				this.desmontarUltimoBloquePilar(level);
				return;
			}

			if (this.objetivoPos == null || (!this.esMenaProfunda(trabajo) && !this.esBloqueObjetivo(level.getBlockState(this.objetivoPos)))) {
				this.objetivoPos = this.buscarBloqueObjetivo();
			}

			// Si ya terminó de talar o picar lo de arriba y tiene un pilar construido, baja quitando sus bloques
			if (this.objetivoPos == null) {
				if (!this.bloquesPilar.isEmpty()) {
					this.desmontarUltimoBloquePilar(level);
				}
				return;
			}

			if (this.reescanearCooldown > 0) {
				this.reescanearCooldown--;
			} else if (this.esMenaProfunda(trabajo)) {
				this.reescanearCooldown = 25;
				BlockPos mejor = this.buscarBloqueObjetivo();
				if (mejor != null) {
					this.objetivoPos = mejor;
				}
			}

			this.guardia.getLookControl().setLookAt(
				this.objetivoPos.getX() + 0.5D,
				this.objetivoPos.getY() + 0.5D,
				this.objetivoPos.getZ() + 0.5D
			);

			BlockState estadoObjetivo = level.getBlockState(this.objetivoPos);
			double distSq = this.guardia.distanceToSqr(
				this.objetivoPos.getX() + 0.5D,
				this.objetivoPos.getY() + 0.5D,
				this.objetivoPos.getZ() + 0.5D
			);

			// Si alcanzó el bloque objetivo real, lo pica
			if (this.esBloqueObjetivo(estadoObjetivo) && distSq <= 16.0D) {
				this.picarBloqueSeguro(level, this.objetivoPos);
				this.cooldownAccion = 10;
				this.ticksSinAvance = 0;
				this.objetivoPos = this.buscarBloqueObjetivo();
				return;
			}

			this.ticksSinAvance++;
			BlockPos pies = this.guardia.blockPosition();
			int dx = this.objetivoPos.getX() - pies.getX();
			int dy = this.objetivoPos.getY() - pies.getY();
			int dz = this.objetivoPos.getZ() - pies.getZ();

			// Si está sobre un pilar y el siguiente objetivo ya no está arriba, desmonta el pilar antes de caminar
			if (!this.bloquesPilar.isEmpty() && dy <= 1) {
				this.desmontarUltimoBloquePilar(level);
				return;
			}

			// 1. Subir con pilares guardando cada bloque puesto
			if (dy > 2 && Math.abs(dx) <= 2 && Math.abs(dz) <= 2) {
				BlockPos arriba = pies.above(2);
				if (!level.getBlockState(arriba).isAir()) {
					this.picarBloqueSeguro(level, arriba);
					this.cooldownAccion = 8;
					return;
				}
				if (this.guardia.onGround() && level.getBlockState(pies).isAir()) {
					BlockPos posPilar = pies.immutable();
					this.guardia.setDeltaMovement(new Vec3(0.0D, 0.42D, 0.0D));
					this.guardia.setPos(posPilar.getX() + 0.5D, posPilar.getY() + 1.05D, posPilar.getZ() + 0.5D);
					level.setBlockAndUpdate(posPilar, Blocks.COBBLESTONE.defaultBlockState());
					this.bloquesPilar.add(posPilar);
					this.cooldownAccion = 10;
					this.ticksSinAvance = 0;
				}
				return;
			}

			// 2. Excavar en escalera / túnel hacia abajo si el objetivo está más abajo
			if (dy < -1) {
				Direction dirHorizontal = this.obtenerDireccionHacia(dx, dz);
				BlockPos frentePies = pies.relative(dirHorizontal);
				BlockPos frenteCabeza = frentePies.above();
				BlockPos escalonAbajo = frentePies.below();
				BlockPos debajo = pies.below();

				if (this.hayLavaAlrededor(level, debajo) || this.hayLavaAlrededor(level, escalonAbajo) || this.hayLavaAlrededor(level, frentePies)) {
					this.guardia.tipoTrabajo = "NINGUNA";
					Player dueno = this.guardia.getDueno();
					if (dueno != null) {
						dueno.displayClientMessage(Component.literal("Guardia: ¡Lava o peligro detectado! Deteniendo minería"), true);
					}
					return;
				}

				if (Math.abs(dx) > 1 || Math.abs(dz) > 1) {
					if (!level.getBlockState(frenteCabeza).isAir()) {
						this.picarBloqueSeguro(level, frenteCabeza);
						this.cooldownAccion = 8;
						this.ticksSinAvance = 0;
						return;
					}
					if (!level.getBlockState(frentePies).isAir()) {
						this.picarBloqueSeguro(level, frentePies);
						this.cooldownAccion = 8;
						this.ticksSinAvance = 0;
						return;
					}
					if (!level.getBlockState(escalonAbajo).isAir()) {
						this.picarBloqueSeguro(level, escalonAbajo);
						this.cooldownAccion = 8;
						this.ticksSinAvance = 0;
						return;
					}
					this.guardia.getNavigation().moveTo(
						escalonAbajo.getX() + 0.5D,
						escalonAbajo.getY(),
						escalonAbajo.getZ() + 0.5D,
						1.1D
					);
					return;
				}

				if (!level.getBlockState(debajo).isAir()) {
					this.picarBloqueSeguro(level, debajo);
					this.cooldownAccion = 8;
					this.ticksSinAvance = 0;
					return;
				}
			}

			// 3. Abrir túnel horizontal si hay bloques frente al guardia impidiendo llegar al mineral
			Direction dirAvance = this.obtenerDireccionHacia(dx, dz);
			BlockPos bloqueoCabeza = pies.relative(dirAvance).above();
			BlockPos bloqueoPies = pies.relative(dirAvance);

			if (!level.getBlockState(bloqueoCabeza).isAir() && !this.esPeligroso(level, bloqueoCabeza)) {
				if (level.getBlockState(bloqueoCabeza).is(BlockTags.LEAVES) || this.ticksSinAvance > 15) {
					this.picarBloqueSeguro(level, bloqueoCabeza);
					this.cooldownAccion = 8;
					this.ticksSinAvance = 0;
					return;
				}
			}

			if (!level.getBlockState(bloqueoPies).isAir() && !this.esPeligroso(level, bloqueoPies)) {
				if (this.ticksSinAvance > 15 && dy <= 0) {
					this.picarBloqueSeguro(level, bloqueoPies);
					this.cooldownAccion = 8;
					this.ticksSinAvance = 0;
					return;
				}
			}

			this.guardia.getNavigation().moveTo(
				this.objetivoPos.getX() + 0.5D,
				this.objetivoPos.getY(),
				this.objetivoPos.getZ() + 0.5D,
				1.1D
			);
		}

		private void desmontarUltimoBloquePilar(Level level) {
			if (this.bloquesPilar.isEmpty()) {
				return;
			}
			BlockPos ultimo = this.bloquesPilar.remove(this.bloquesPilar.size() - 1);
			if (level.getBlockState(ultimo).is(Blocks.COBBLESTONE)) {
				this.guardia.equiparHerramienta("MINERIA");
				this.guardia.swing(InteractionHand.MAIN_HAND);
				level.destroyBlock(ultimo, true, this.guardia);
				this.cooldownAccion = 6;
			}
		}

		private Direction obtenerDireccionHacia(int dx, int dz) {
			if (Math.abs(dx) >= Math.abs(dz)) {
				return dx >= 0 ? Direction.EAST : Direction.WEST;
			}
			return dz >= 0 ? Direction.SOUTH : Direction.NORTH;
		}

		private BlockPos buscarBloqueObjetivo() {
			BlockPos centro = this.guardia.blockPosition();
			Level level = this.guardia.level();
			String trabajo = this.guardia.getTipoTrabajo();
			BlockPos masCercano = null;
			double mejorScore = Double.MAX_VALUE;

			boolean esProfundo = this.esMenaProfunda(trabajo);
			int radioHorizontal = esProfundo ? 18 : 14;
			int minDy = esProfundo ? Math.max(-130, level.getMinY() - centro.getY() + 2) : -12;
			int maxDy = esProfundo ? 20 : 16;

			for (int dx = -radioHorizontal; dx <= radioHorizontal; dx++) {
				for (int dy = minDy; dy <= maxDy; dy++) {
					for (int dz = -radioHorizontal; dz <= radioHorizontal; dz++) {
						BlockPos pos = centro.offset(dx, dy, dz);
						if (this.esBloqueObjetivo(level.getBlockState(pos))) {
							double distHorizontal = dx * dx + dz * dz;
							double distVertical = Math.abs(dy) * 1.5D;
							double score = distHorizontal + distVertical;
							if (score < mejorScore) {
								mejorScore = score;
								masCercano = pos.immutable();
							}
						}
					}
				}
			}

			if (masCercano == null && esProfundo) {
				int yObjetivo = switch (trabajo) {
					case "DIAMANTE" -> -54;
					case "ORO" -> -16;
					case "HIERRO" -> 16;
					case "CARBON" -> 45;
					case "OBSIDIANA" -> -50;
					default -> -32;
				};
				if (centro.getY() > yObjetivo) {
					Direction dir = this.guardia.getDirection();
					return centro.relative(dir, 6).below(6).immutable();
				} else {
					Direction dir = this.guardia.getDirection();
					return centro.relative(dir, 10).immutable();
				}
			}

			return masCercano;
		}

		private boolean esBloqueObjetivo(BlockState state) {
			return switch (this.guardia.getTipoTrabajo()) {
				case "DIAMANTE" -> state.is(Blocks.DIAMOND_ORE) || state.is(Blocks.DEEPSLATE_DIAMOND_ORE);
				case "HIERRO" -> state.is(Blocks.IRON_ORE) || state.is(Blocks.DEEPSLATE_IRON_ORE);
				case "CARBON" -> state.is(Blocks.COAL_ORE) || state.is(Blocks.DEEPSLATE_COAL_ORE);
				case "ORO" -> state.is(Blocks.GOLD_ORE) || state.is(Blocks.DEEPSLATE_GOLD_ORE);
				case "PIEDRA" -> state.is(Blocks.STONE) || state.is(Blocks.DEEPSLATE) || state.is(Blocks.COBBLESTONE);
				case "OBSIDIANA" -> state.is(Blocks.OBSIDIAN) || state.is(Blocks.CRYING_OBSIDIAN);
				case "TIERRA" -> state.is(BlockTags.DIRT);
				case "MADERA" -> state.is(BlockTags.LOGS);
				default -> false;
			};
		}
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
			if (this.guardia.estaQuieto() || this.guardia.getTarget() != null || !this.guardia.getTipoTrabajo().equals("NINGUNA") || this.guardia.isPassenger()) {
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
			if (this.guardia.estaQuieto() || this.guardia.getTarget() != null || !this.guardia.getTipoTrabajo().equals("NINGUNA") || this.guardia.isPassenger() || this.dueno == null || !this.dueno.isAlive()) {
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
		public void tick() {
			if (this.dueno == null) {
				return;
			}
			this.guardia.getLookControl().setLookAt(this.dueno, 10.0F, this.guardia.getMaxHeadXRot());
			if (--this.contadorRuta <= 0) {
				this.contadorRuta = 10;
				double distSq = this.guardia.distanceToSqr(this.dueno);
				if (distSq >= 256.0D) {
					this.teletransportarAlDueno();
				} else {
					this.guardia.getNavigation().moveTo(this.dueno, this.velocidad);
				}
			}
		}

		private void teletransportarAlDueno() {
			BlockPos centro = this.dueno.blockPosition();
			Level level = this.guardia.level();
			for (int i = 0; i < 10; i++) {
				int dx = this.guardia.getRandom().nextInt(5) - 2;
				int dy = this.guardia.getRandom().nextInt(3) - 1;
				int dz = this.guardia.getRandom().nextInt(5) - 2;
				if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1) {
					continue;
				}
				BlockPos pos = centro.offset(dx, dy, dz);
				BlockPos suelo = pos.below();
				if (level.getBlockState(suelo).isSolid()
					&& level.getBlockState(pos).isAir()
					&& level.getBlockState(pos.above()).isAir()) {
					this.guardia.teleportTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D);
					this.guardia.getNavigation().stop();
					return;
				}
			}
		}
	}
}
