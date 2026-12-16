package com.yolger.guardia.entity;

import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class GuardiaSistemas {
	private GuardiaSistemas() {
	}

	public static int xpParaSiguienteNivel(int nivelActual) {
		return 25 + (nivelActual - 1) * 15;
	}

	public static int xpPorBloque(BlockState state) {
		if (state.is(Blocks.DIAMOND_ORE) || state.is(Blocks.DEEPSLATE_DIAMOND_ORE)) {
			return 35;
		}
		if (state.is(Blocks.OBSIDIAN) || state.is(Blocks.CRYING_OBSIDIAN)) {
			return 25;
		}
		if (state.is(Blocks.GOLD_ORE) || state.is(Blocks.DEEPSLATE_GOLD_ORE)) {
			return 18;
		}
		if (state.is(Blocks.IRON_ORE) || state.is(Blocks.DEEPSLATE_IRON_ORE)) {
			return 12;
		}
		if (state.is(Blocks.COAL_ORE) || state.is(Blocks.DEEPSLATE_COAL_ORE)) {
			return 7;
		}
		if (state.is(BlockTags.LOGS)) {
			return 4;
		}
		return 1;
	}

	public static void aplicarAtributosPorNivel(AldeanoGuardiaEntity guardia) {
		int nivel = Math.max(1, Math.min(30, guardia.getNivel()));
		boolean esCapitan = guardia.getRangoMilitar().equals("CAPITAN");

		// Nivel 1: 30.0 HP (15 corazones)
		// Nivel 30 Tropas: 40.0 HP (20 corazones)
		// Nivel 30 Capitan: 50.0 HP (25 corazones, incluye el bono de +5 corazones al Nv. 25)
		double vidaBase = 30.0D + ((nivel - 1) * (10.0D / 29.0D));
		if (nivel >= 25 && esCapitan) {
			vidaBase += 10.0D;
		}
		double vidaFinal = Math.round(vidaBase * 2.0D) / 2.0D;
		double maxPermitido = esCapitan ? 50.0D : 40.0D;
		if (vidaFinal > maxPermitido) {
			vidaFinal = maxPermitido;
		}

		var attrVida = guardia.getAttribute(Attributes.MAX_HEALTH);
		if (attrVida != null) {
			attrVida.setBaseValue(vidaFinal);
			if (guardia.getHealth() > (float) vidaFinal) {
				guardia.setHealth((float) vidaFinal);
			}
		}

		double danoBase = 4.0D + (nivel - 1) * 0.25D + (esCapitan ? 1.0D : 0.0D);
		var attrDano = guardia.getAttribute(Attributes.ATTACK_DAMAGE);
		if (attrDano != null) {
			attrDano.setBaseValue(danoBase);
		}
	}

	public static void aplicarHabilidadesPasivas(AldeanoGuardiaEntity guardia) {
		int nivel = guardia.getNivel();
		if (nivel >= 3) {
			guardia.addEffect(new MobEffectInstance(MobEffects.SPEED, 100, 0, true, false));
		}
		if (nivel >= 5) {
			guardia.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 0, true, false));
			guardia.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 100, 0, true, false));
		}
		if (nivel >= 8) {
			guardia.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 100, 0, true, false));
		}
		if (nivel >= 12) {
			guardia.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 100, 0, true, false));
		}
	}

	public static void ejecutarGolpeSismico(AldeanoGuardiaEntity guardia, LivingEntity objetivoPrincipal) {
		if (guardia.getNivel() < 20 || !(guardia.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		var cercanos = serverLevel.getEntitiesOfClass(
			LivingEntity.class,
			objetivoPrincipal.getBoundingBox().inflate(3.0D),
			e -> e.isAlive() && e != guardia && e != objetivoPrincipal && !guardia.esAliado(e)
		);
		for (LivingEntity enemigo : cercanos) {
			enemigo.hurtServer(serverLevel, guardia.damageSources().mobAttack(guardia), 4.0F);
			Vec3 empuje = enemigo.position().subtract(guardia.position()).normalize().scale(0.65D);
			enemigo.setDeltaMovement(empuje.x, 0.35D, empuje.z);
		}
		serverLevel.sendParticles(
			ParticleTypes.EXPLOSION,
			objetivoPrincipal.getX(),
			objetivoPrincipal.getY() + 0.5D,
			objetivoPrincipal.getZ(),
			2,
			0.4D,
			0.2D,
			0.4D,
			0.0D
		);
	}

	public static void revisarRecompensasNivel30(AldeanoGuardiaEntity guardia) {
		if (guardia.getNivel() < 30 || guardia.level() == null || guardia.level().isClientSide()) {
			return;
		}
		if (guardia.getRangoMilitar().equals("CAPITAN")) {
			ItemStack actual = guardia.getArmaGuardada();
			if (!esEspadaLegendaria(actual)) {
				ItemStack espada = crearEspadaLegendariaCapitan(guardia.level());
				if (!actual.isEmpty()) {
					guardia.guardarEnMochilaOEstado(actual);
				}
				guardia.forzarEspadaLegendaria(espada);
				guardia.playSound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0F, 1.0F);
				Player dueno = guardia.getDueno();
				if (dueno != null) {
					dueno.displayClientMessage(
						Component.literal("¡" + guardia.getNombreCorto() + " alcanzó Nv. 30 y forjó su Espada Legendaria!"),
						false
					);
				}
			}
		} else {
			EquipmentSlot[] slots = new EquipmentSlot[] {
				EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
			};
			for (EquipmentSlot slot : slots) {
				ItemStack pieza = guardia.getItemBySlot(slot);
				if (!pieza.isEmpty()) {
					encantarPiezaArmaduraNv30(guardia.level(), pieza);
				}
			}
		}
	}

	public static ItemStack crearEspadaLegendariaCapitan(Level level) {
		ItemStack espada = new ItemStack(Items.NETHERITE_SWORD);
		var registro = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		Holder<Enchantment> filo = registro.getOrThrow(Enchantments.SHARPNESS);
		Holder<Enchantment> empuje = registro.getOrThrow(Enchantments.KNOCKBACK);
		Holder<Enchantment> igneo = registro.getOrThrow(Enchantments.FIRE_ASPECT);
		espada.enchant(filo, 10);
		espada.enchant(empuje, 2);
		espada.enchant(igneo, 2);
		espada.set(DataComponents.CUSTOM_NAME, Component.literal("Espada Legendaria del Capitán"));
		return espada;
	}

	public static boolean esEspadaLegendaria(ItemStack stack) {
		if (stack.isEmpty() || !stack.is(Items.NETHERITE_SWORD)) {
			return false;
		}
		Component nombre = stack.get(DataComponents.CUSTOM_NAME);
		return nombre != null && nombre.getString().contains("Espada Legendaria");
	}

	public static void encantarPiezaArmaduraNv30(Level level, ItemStack pieza) {
		if (pieza.isEmpty()) {
			return;
		}
		var registro = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		Holder<Enchantment> proteccion = registro.getOrThrow(Enchantments.PROTECTION);
		Holder<Enchantment> espinas = registro.getOrThrow(Enchantments.THORNS);
		if (pieza.getEnchantments().getLevel(proteccion) < 3) {
			pieza.enchant(proteccion, 3);
		}
		if (pieza.getEnchantments().getLevel(espinas) < 3) {
			pieza.enchant(espinas, 3);
		}
	}

	public static void gestionarAscensoAlMorir(AldeanoGuardiaEntity caido) {
		if (!(caido.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		Player dueno = caido.getDueno();
		if (dueno != null) {
			dueno.displayClientMessage(
				Component.literal("[Aviso] " + caido.getNombreCorto() + " [Nv. " + caido.getNivel() + "] ha caído en batalla."),
				false
			);
		}

		if (caido.getDuenoUuid() == null) {
			return;
		}

		String rangoCaido = caido.getRangoMilitar();
		if (!rangoCaido.equals("CAPITAN") && !rangoCaido.equals("GENERAL") && !rangoCaido.equals("SUBGENERAL")) {
			return;
		}

		List<AldeanoGuardiaEntity> vivos = serverLevel.getEntitiesOfClass(
			AldeanoGuardiaEntity.class,
			caido.getBoundingBox().inflate(256.0D),
			g -> g.isAlive() && g != caido && caido.getDuenoUuid().equals(g.getDuenoUuid())
		);
		if (vivos.isEmpty()) {
			return;
		}

		if (rangoCaido.equals("CAPITAN")) {
			AldeanoGuardiaEntity nuevoCapitan = buscarCandidato(vivos, "GENERAL");
			if (nuevoCapitan == null) {
				nuevoCapitan = buscarCandidato(vivos, "SUBGENERAL");
			}
			if (nuevoCapitan == null) {
				nuevoCapitan = buscarCandidato(vivos, "SOLDADO");
			}
			if (nuevoCapitan != null) {
				String rangoAnterior = nuevoCapitan.getRangoMilitar();
				promoverGuardia(nuevoCapitan, "CAPITAN", dueno);
				if (rangoAnterior.equals("GENERAL")) {
					promoverCadenaDesdeGeneral(vivos, nuevoCapitan, dueno);
				} else if (rangoAnterior.equals("SUBGENERAL")) {
					promoverCadenaDesdeSubgeneral(vivos, nuevoCapitan, dueno);
				}
			}
		} else if (rangoCaido.equals("GENERAL")) {
			promoverCadenaDesdeGeneral(vivos, null, dueno);
		} else if (rangoCaido.equals("SUBGENERAL")) {
			promoverCadenaDesdeSubgeneral(vivos, null, dueno);
		}
	}

	private static void promoverCadenaDesdeGeneral(List<AldeanoGuardiaEntity> vivos, AldeanoGuardiaEntity excluir, Player dueno) {
		AldeanoGuardiaEntity nuevoGeneral = buscarCandidatoExcluyendo(vivos, "SUBGENERAL", excluir);
		if (nuevoGeneral == null) {
			nuevoGeneral = buscarCandidatoExcluyendo(vivos, "SOLDADO", excluir);
		}
		if (nuevoGeneral != null) {
			String anterior = nuevoGeneral.getRangoMilitar();
			promoverGuardia(nuevoGeneral, "GENERAL", dueno);
			if (anterior.equals("SUBGENERAL")) {
				promoverCadenaDesdeSubgeneral(vivos, nuevoGeneral, dueno);
			}
		}
	}

	private static void promoverCadenaDesdeSubgeneral(List<AldeanoGuardiaEntity> vivos, AldeanoGuardiaEntity excluir, Player dueno) {
		AldeanoGuardiaEntity nuevoSub = buscarCandidatoExcluyendo(vivos, "SOLDADO", excluir);
		if (nuevoSub != null) {
			promoverGuardia(nuevoSub, "SUBGENERAL", dueno);
		}
	}

	private static AldeanoGuardiaEntity buscarCandidato(List<AldeanoGuardiaEntity> lista, String rangoBuscado) {
		return buscarCandidatoExcluyendo(lista, rangoBuscado, null);
	}

	private static AldeanoGuardiaEntity buscarCandidatoExcluyendo(List<AldeanoGuardiaEntity> lista, String rangoBuscado, AldeanoGuardiaEntity excluir) {
		return lista.stream()
			.filter(g -> g != excluir && g.getRangoMilitar().equals(rangoBuscado))
			.min(Comparator.comparingInt(AldeanoGuardiaEntity::getNumeroGuardia))
			.orElse(null);
	}

	private static void promoverGuardia(AldeanoGuardiaEntity guardia, String nuevoRango, Player dueno) {
		guardia.setRangoMilitar(nuevoRango);
		aplicarAtributosPorNivel(guardia);
		revisarRecompensasNivel30(guardia);
		if (dueno != null) {
			dueno.displayClientMessage(
				Component.literal("¡Ascenso automático! " + guardia.getNombreCorto() + " ahora es " + nuevoRango + "."),
				false
			);
		}
	}

	public static void verificarAlertasInteligentes(AldeanoGuardiaEntity guardia) {
		if (guardia.tickCount % 40 != 0) {
			return;
		}
		Player dueno = guardia.getDueno();
		if (dueno == null || !dueno.isAlive()) {
			return;
		}

		if (guardia.getCooldownAlertaCreeper() > 0) {
			guardia.reducirCooldownAlertaCreeper(40);
		} else {
			var creepers = guardia.level().getEntitiesOfClass(
				Creeper.class,
				dueno.getBoundingBox().inflate(5.5D),
				c -> c.isAlive() && c.getSwellDir() > 0
			);
			if (!creepers.isEmpty()) {
				guardia.setCooldownAlertaCreeper(200);
				dueno.displayClientMessage(
					Component.literal("¡" + guardia.getNombreCorto() + ": Cuidado, hay un Creeper cerca de ti!"),
					true
				);
			}
		}

		if (guardia.getCooldownAlertaEquipo() > 0) {
			guardia.reducirCooldownAlertaEquipo(40);
		} else {
			EquipmentSlot[] revisar = new EquipmentSlot[] {
				EquipmentSlot.MAINHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
			};
			for (EquipmentSlot slot : revisar) {
				ItemStack item = guardia.getItemBySlot(slot);
				if (!item.isEmpty() && item.isDamageableItem()) {
					int restante = item.getMaxDamage() - item.getDamageValue();
					if (restante > 0 && restante <= 15) {
						guardia.setCooldownAlertaEquipo(600);
						dueno.displayClientMessage(
							Component.literal(guardia.getNombreCorto() + ": Mi " + item.getHoverName().getString() + " está por romperse."),
							false
						);
						break;
					}
				}
			}
		}
	}

	public static int alturaIdealTrabajo(String tipoTrabajo) {
		return switch (tipoTrabajo) {
			case "DIAMANTE" -> -54;
			case "ORO" -> -16;
			case "HIERRO" -> 16;
			case "CARBON" -> 45;
			case "OBSIDIANA" -> -50;
			default -> 0;
		};
	}

	public static String herramientaParaBloque(BlockState state, String trabajoPorDefecto) {
		if (state.is(BlockTags.MINEABLE_WITH_SHOVEL)) {
			return "PALA";
		}
		if (state.is(BlockTags.MINEABLE_WITH_AXE) || state.is(BlockTags.LOGS)) {
			return "MADERA";
		}
		if (state.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
			return "MINERIA";
		}
		if (trabajoPorDefecto.equals("TIERRA")) {
			return "PALA";
		}
		if (trabajoPorDefecto.equals("MADERA")) {
			return "MADERA";
		}
		return "MINERIA";
	}

	public static boolean esItemParaMochila(ItemStack stack) {
		return !stack.is(Items.BREAD)
			&& !stack.is(ItemTags.SWORDS)
			&& !stack.is(ItemTags.PICKAXES)
			&& !stack.is(ItemTags.AXES)
			&& !stack.is(ItemTags.SHOVELS);
	}
}
