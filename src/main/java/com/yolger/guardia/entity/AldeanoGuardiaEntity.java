package com.yolger.guardia.entity;

import java.util.EnumSet;
import java.util.UUID;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.BowItem;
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

	public void recibirOrdenChat(String texto, Player sender) {
		if (texto.equals("mochila")) {
			this.abrirMochila(sender);
			return;
		}

		if (texto.equals("dame")) {
			this.soltarMochilaA(sender);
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
			this.tipoTrabajo = "MADERA";
			this.quieto = false;
			this.avisoMochilaLlena = false;
			this.equiparHerramienta("MADERA");
			sender.displayClientMessage(Component.literal("Guardia: Buscando madera para talar"), true);
			return;
		}

		if (texto.startsWith("mina ")) {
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

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(3, new TrabajarGoal(this));
		this.goalSelector.addGoal(4, new SeguirDuenoGoal(this, 1.15D, 4.0F, 2.0F));
		this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8D));
		this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0F));
		this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Monster.class, true));

		this.actualizarModoCombate();
	}

	@Override
	public void aiStep() {
		super.aiStep();

		if (this.level().isClientSide()) {
			return;
		}

		LivingEntity objetivo = this.getTarget();

		// 1. Cambiar a espada automáticamente si hay peligro en combate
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

		// Agachado (Shift + clic derecho): abrir la mochila del guardia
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
			boolean esArmaExtra = stack.getItem() instanceof MaceItem
				|| stack.getItem() instanceof TridentItem
				|| stack.is(ItemTags.SPEARS);

			if (esArmadura || esEspada || esArco || esArmaExtra) {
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

	private static class TrabajarGoal extends Goal {
		private final AldeanoGuardiaEntity guardia;
		private BlockPos objetivoPos;
		private int ticksSinAvance = 0;
		private int cooldownAccion = 0;

		public TrabajarGoal(AldeanoGuardiaEntity guardia) {
			this.guardia = guardia;
			this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			if (this.guardia.estaQuieto() || this.guardia.getTarget() != null) {
				return false;
			}
			if (this.guardia.getTipoTrabajo().equals("NINGUNA")) {
				return false;
			}
			this.objetivoPos = this.buscarBloqueObjetivo();
			return this.objetivoPos != null;
		}

		@Override
		public boolean canContinueToUse() {
			if (this.guardia.estaQuieto() || this.guardia.getTarget() != null) {
				return false;
			}
			if (this.guardia.getTipoTrabajo().equals("NINGUNA") || this.objetivoPos == null) {
				return false;
			}
			return this.esBloqueObjetivo(this.guardia.level().getBlockState(this.objetivoPos)) && this.ticksSinAvance < 160;
		}

		@Override
		public void start() {
			this.ticksSinAvance = 0;
			String trabajo = this.guardia.getTipoTrabajo();
			if (trabajo.equals("MADERA")) {
				this.guardia.equiparHerramienta("MADERA");
			} else if (trabajo.equals("TIERRA")) {
				this.guardia.equiparHerramienta("PALA");
			} else {
				this.guardia.equiparHerramienta("MINERIA");
			}
		}

		@Override
		public void tick() {
			if (this.objetivoPos == null) {
				return;
			}

			Level level = this.guardia.level();
			this.guardia.getLookControl().setLookAt(
				this.objetivoPos.getX() + 0.5D,
				this.objetivoPos.getY() + 0.5D,
				this.objetivoPos.getZ() + 0.5D
			);

			if (this.cooldownAccion > 0) {
				this.cooldownAccion--;
				return;
			}

			double distSq = this.guardia.distanceToSqr(
				this.objetivoPos.getX() + 0.5D,
				this.objetivoPos.getY() + 0.5D,
				this.objetivoPos.getZ() + 0.5D
			);

			if (distSq <= 16.0D) {
				this.guardia.swing(InteractionHand.MAIN_HAND);
				level.destroyBlock(this.objetivoPos, true, this.guardia);
				this.cooldownAccion = 12;
				this.ticksSinAvance = 0;
				this.objetivoPos = this.buscarBloqueObjetivo();
				return;
			}

			this.ticksSinAvance++;
			BlockPos pies = this.guardia.blockPosition();
			int difY = this.objetivoPos.getY() - pies.getY();

			this.guardia.getNavigation().moveTo(
				this.objetivoPos.getX() + 0.5D,
				this.objetivoPos.getY(),
				this.objetivoPos.getZ() + 0.5D,
				1.1D
			);

			BlockPos frenteCabeza = pies.relative(this.guardia.getDirection()).above();
			BlockState estadoFrente = level.getBlockState(frenteCabeza);
			if (estadoFrente.is(BlockTags.LEAVES)) {
				this.guardia.swing(InteractionHand.MAIN_HAND);
				level.destroyBlock(frenteCabeza, true, this.guardia);
				this.cooldownAccion = 6;
				return;
			}

			if (difY > 2 && Math.abs(this.objetivoPos.getX() - pies.getX()) <= 2 && Math.abs(this.objetivoPos.getZ() - pies.getZ()) <= 2) {
				BlockPos arriba = pies.above(2);
				if (!level.getBlockState(arriba).isAir()) {
					level.destroyBlock(arriba, true, this.guardia);
				}
				if (this.guardia.onGround() && level.getBlockState(pies).isAir()) {
					this.guardia.setDeltaMovement(new Vec3(0.0D, 0.42D, 0.0D));
					this.guardia.setPos(pies.getX() + 0.5D, pies.getY() + 1.05D, pies.getZ() + 0.5D);
					level.setBlockAndUpdate(pies, Blocks.COBBLESTONE.defaultBlockState());
					this.cooldownAccion = 10;
					this.ticksSinAvance = 0;
				}
				return;
			}

			if (difY < -1 && Math.abs(this.objetivoPos.getX() - pies.getX()) <= 2 && Math.abs(this.objetivoPos.getZ() - pies.getZ()) <= 2) {
				BlockPos debajo = pies.below();
				BlockPos dosDebajo = pies.below(2);
				BlockState estadoDebajo = level.getBlockState(debajo);
				BlockState estadoDosDebajo = level.getBlockState(dosDebajo);

				if (estadoDebajo.getFluidState().is(Fluids.LAVA) || estadoDosDebajo.getFluidState().is(Fluids.LAVA)) {
					this.guardia.tipoTrabajo = "NINGUNA";
					Player dueno = this.guardia.getDueno();
					if (dueno != null) {
						dueno.displayClientMessage(Component.literal("Guardia: ¡Lava debajo! Deteniendo excavación"), true);
					}
					return;
				}

				if (!estadoDebajo.isAir() && estadoDebajo.getDestroySpeed(level, debajo) >= 0.0F) {
					this.guardia.swing(InteractionHand.MAIN_HAND);
					level.destroyBlock(debajo, true, this.guardia);
					this.cooldownAccion = 10;
					this.ticksSinAvance = 0;
				}
			}
		}

		private BlockPos buscarBloqueObjetivo() {
			BlockPos centro = this.guardia.blockPosition();
			Level level = this.guardia.level();
			BlockPos masCercano = null;
			double mejorDist = Double.MAX_VALUE;

			for (int dx = -14; dx <= 14; dx++) {
				for (int dy = -12; dy <= 16; dy++) {
					for (int dz = -14; dz <= 14; dz++) {
						BlockPos pos = centro.offset(dx, dy, dz);
						if (this.esBloqueObjetivo(level.getBlockState(pos))) {
							double d = centro.distSqr(pos);
							if (d < mejorDist) {
								mejorDist = d;
								masCercano = pos.immutable();
							}
						}
					}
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
			if (this.guardia.estaQuieto() || this.guardia.getTarget() != null || !this.guardia.getTipoTrabajo().equals("NINGUNA")) {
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
			if (this.guardia.estaQuieto() || this.guardia.getTarget() != null || !this.guardia.getTipoTrabajo().equals("NINGUNA") || this.dueno == null || !this.dueno.isAlive()) {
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
				this.guardia.getNavigation().moveTo(this.dueno, this.velocidad);
			}
		}
	}
}
