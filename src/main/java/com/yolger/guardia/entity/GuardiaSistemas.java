package com.yolger.guardia.entity;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public class GuardiaSistemas {

	public static int xpParaSiguienteNivel(int nivel) {
		return 40 + (nivel * 25);
	}

	public static int calcularXpPorBloque(BlockState state) {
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
		int nivel = guardia.getNivel();
		double vidaBase = 30.0D + ((nivel - 1) * 2.0D);
		if (nivel >= 25) {
			vidaBase += 10.0D; // +5 corazones extra al Nivel 25
		}
		double danoBase = 4.0D + ((nivel - 1) * 0.5D);

		AttributeInstance maxHealthAttr = guardia.getAttribute(Attributes.MAX_HEALTH);
		if (maxHealthAttr != null) {
			maxHealthAttr.setBaseValue(vidaBase);
		}
		AttributeInstance attackAttr = guardia.getAttribute(Attributes.ATTACK_DAMAGE);
		if (attackAttr != null) {
			attackAttr.setBaseValue(danoBase);
		}
	}

	public static void aplicarHabilidadesPasivas(AldeanoGuardiaEntity guardia) {
		int nivel = guardia.getNivel();
		if (nivel >= 3) {
			guardia.addEffect(new MobEffectInstance(MobEffects.SPEED, 60, 0, true, false));
		}
		if (nivel >= 5) {
			guardia.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 0, true, false));
			guardia.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 60, 0, true, false));
		}
		if (nivel >= 8) {
			guardia.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 60, 0, true, false));
		}
		if (nivel >= 12) {
			guardia.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 60, 0, true, false));
		}
	}

	public static void ejecutarGolpeSismico(AldeanoGuardiaEntity guardia, LivingEntity objetivoPrincipal) {
		if (guardia.getNivel() < 20 || !(guardia.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		serverLevel.sendParticles(
			ParticleTypes.EXPLOSION,
			objetivoPrincipal.getX(),
			objetivoPrincipal.getY() + 0.5D,
			objetivoPrincipal.getZ(),
			2,
			0.3D,
			0.2D,
			0.3D,
			0.0D
		);
		var cercanos = serverLevel.getEntitiesOfClass(
			Monster.class,
			objetivoPrincipal.getBoundingBox().inflate(3.0D),
			m -> m.isAlive() && m != objetivoPrincipal && !guardia.esAliado(m)
		);
		float danoArea = (float) (2.0D + (guardia.getNivel() * 0.25D));
		for (Monster m : cercanos) {
			m.hurtServer(serverLevel, guardia.damageSources().mobAttack(guardia), danoArea);
			double dx = m.getX() - guardia.getX();
			double dz = m.getZ() - guardia.getZ();
			m.push(dx * 0.45D, 0.35D, dz * 0.45D);
		}
	}

	private static Holder<Enchantment> obtenerEncantamiento(Level level, ResourceKey<Enchantment> key) {
		return level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
	}

	public static ItemStack crearEspadaLegendariaCapitan(Level level) {
		ItemStack espada = new ItemStack(Items.NETHERITE_SWORD);
		espada.enchant(obtenerEncantamiento(level, Enchantments.SHARPNESS), 10);
		espada.enchant(obtenerEncantamiento(level, Enchantments.KNOCKBACK), 2);
		espada.enchant(obtenerEncantamiento(level, Enchantments.FIRE_ASPECT), 2);
		espada.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal("Espada Legendaria del Capitán"));
		return espada;
	}

	public static boolean esEspadaLegendaria(ItemStack stack) {
		if (!stack.is(Items.NETHERITE_SWORD)) {
			return false;
		}
		Component nombre = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
		return nombre != null && nombre.getString().contains("Espada Legendaria del Capitán");
	}

	public static void encantarPiezaArmaduraNv30(Level level, ItemStack armadura) {
		if (armadura.isEmpty() || level == null) {
			return;
		}
		Holder<Enchantment> prot = obtenerEncantamiento(level, Enchantments.PROTECTION);
		Holder<Enchantment> espinas = obtenerEncantamiento(level, Enchantments.THORNS);
		if (armadura.getEnchantments().getLevel(prot) < 3) {
			armadura.enchant(prot, 3);
		}
		if (armadura.getEnchantments().getLevel(espinas) < 3) {
			armadura.enchant(espinas, 3);
		}
	}

	public static void revisarRecompensasNivel30(AldeanoGuardiaEntity guardia) {
		if (guardia.getNivel() < 30 || guardia.level() == null || guardia.level().isClientSide()) {
			return;
		}
		Level level = guardia.level();
		if (guardia.getRangoMilitar().equals("CAPITAN")) {
			if (!esEspadaLegendaria(guardia.getArmaGuardada())) {
				ItemStack anterior = guardia.getArmaGuardada();
				if (!anterior.isEmpty() && !esEspadaLegendaria(anterior)) {
					guardia.guardarEnMochilaOSoltar(anterior);
				}
				ItemStack legendaria = crearEspadaLegendariaCapitan(level);
				guardia.setArmaGuardadaDirecto(legendaria);
				if (guardia.getTipoTrabajo().equals("NINGUNA") || guardia.getTipoTrabajo().equals("CAZA")) {
					guardia.setItemSlot(EquipmentSlot.MAINHAND, legendaria.copy());
					guardia.actualizarModoCombate();
				}
				Player dueno = guardia.getDueno();
				if (dueno != null) {
					dueno.displayClientMessage(Component.literal("¡Tu Capitán alcanzó el Nivel 30 y forjó su Espada Legendaria!"), false);
				}
			}
		} else {
			EquipmentSlot[] slotsArmadura = new EquipmentSlot[] {
				EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
			};
			for (EquipmentSlot slot : slotsArmadura) {
				ItemStack pieza = guardia.getItemBySlot(slot);
				if (!pieza.isEmpty()) {
					encantarPiezaArmaduraNv30(level, pieza);
				}
			}
		}
	}

	public static void verificarAlertasInteligentes(AldeanoGuardiaEntity guardia) {
		if (!(guardia.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		Player dueno = guardia.getDueno();
		if (dueno == null || !dueno.isAlive()) {
			return;
		}

		// 1. Alerta de Creeper cerca del dueño
		if (guardia.cooldownAlertaCreeper > 0) {
			guardia.cooldownAlertaCreeper--;
		} else {
			var creepers = serverLevel.getEntitiesOfClass(
				Creeper.class,
				dueno.getBoundingBox().inflate(7.0D),
				Creeper::isAlive
			);
			if (!creepers.isEmpty()) {
				guardia.cooldownAlertaCreeper = 160;
				dueno.displayClientMessage(Component.literal("¡" + guardia.getTituloRango() + ": Cuidado, hay un Creeper cerca de ti!"), true);
				guardia.playSound(SoundEvents.VILLAGER_NO, 1.0F, 1.2F);
			}
		}

		// 2. Alerta de equipo a punto de romperse (< 15% durabilidad)
		if (guardia.cooldownAlertaEquipo > 0) {
			guardia.cooldownAlertaEquipo--;
		} else {
			List<ItemStack> equipo = new ArrayList<>();
			equipo.add(guardia.getMainHandItem());
			equipo.add(guardia.getOffhandItem());
			equipo.add(guardia.getItemBySlot(EquipmentSlot.HEAD));
			equipo.add(guardia.getItemBySlot(EquipmentSlot.CHEST));
			equipo.add(guardia.getItemBySlot(EquipmentSlot.LEGS));
			equipo.add(guardia.getItemBySlot(EquipmentSlot.FEET));

			for (ItemStack item : equipo) {
				if (!item.isEmpty() && item.isDamageableItem()) {
					int restante = item.getMaxDamage() - item.getDamageValue();
					if (restante > 0 && restante <= Math.max(8, item.getMaxDamage() / 7)) {
						guardia.cooldownAlertaEquipo = 400;
						dueno.displayClientMessage(Component.literal(guardia.getTituloRango() + ": Mi equipo está por romperse (" + item.getHoverName().getString() + ")"), true);
						break;
					}
				}
			}
		}
	}

	public static boolean esBloqueObjetivo(String tipoTrabajo, BlockState state) {
		return switch (tipoTrabajo) {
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

	public static int alturaObjetivoMineria(String tipoTrabajo) {
		return switch (tipoTrabajo) {
			case "DIAMANTE" -> -54;
			case "ORO" -> -16;
			case "HIERRO" -> 16;
			case "CARBON" -> 45;
			case "OBSIDIANA" -> -50;
			default -> 50;
		};
	}

	public static void prepararHerramientaParaBloque(AldeanoGuardiaEntity guardia, BlockState state) {
		if (state.is(BlockTags.MINEABLE_WITH_SHOVEL) && !guardia.getPalaGuardada().isEmpty()) {
			if (!guardia.getMainHandItem().is(ItemTags.SHOVELS)) {
				guardia.equiparHerramienta("PALA");
			}
		} else if (state.is(BlockTags.MINEABLE_WITH_AXE) && !guardia.getHachaGuardada().isEmpty()) {
			if (!guardia.getMainHandItem().is(ItemTags.AXES)) {
				guardia.equiparHerramienta("MADERA");
			}
		} else if (!guardia.getPicoGuardado().isEmpty()) {
			if (!guardia.getMainHandItem().is(ItemTags.PICKAXES)) {
				guardia.equiparHerramienta("MINERIA");
			}
		}
	}
}
