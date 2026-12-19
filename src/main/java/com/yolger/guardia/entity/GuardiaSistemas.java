package com.yolger.guardia.entity;

import com.yolger.guardia.TemplateMod;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.Comparator;
import java.util.List;

public class GuardiaSistemas {

	public static void aplicarEstadisticasPorNivel(AldeanoGuardiaEntity guardia) {
		int nivel = Math.max(1, Math.min(30, guardia.getNivel()));
		boolean esCapitan = "CAPITAN".equals(guardia.getRangoMilitar());
		double maxVida = esCapitan
			? (24.0D + ((nivel - 1) * 26.0D / 29.0D))
			: (20.0D + ((nivel - 1) * 20.0D / 29.0D));
		double dano = (esCapitan ? 5.0D : 3.5D) + ((nivel - 1) * 0.25D);

		if (guardia.getAttribute(Attributes.MAX_HEALTH) != null) {
			guardia.getAttribute(Attributes.MAX_HEALTH).setBaseValue(Math.round(maxVida * 10.0D) / 10.0D);
			if (guardia.getHealth() > guardia.getMaxHealth()) {
				guardia.setHealth(guardia.getMaxHealth());
			}
		}
		if (guardia.getAttribute(Attributes.ATTACK_DAMAGE) != null) {
			guardia.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(Math.round(dano * 10.0D) / 10.0D);
		}
	}

	public static int calcularXpPorBloque(BlockState st) {
		if (st.is(Blocks.DIAMOND_ORE) || st.is(Blocks.DEEPSLATE_DIAMOND_ORE)
			|| st.is(Blocks.EMERALD_ORE) || st.is(Blocks.DEEPSLATE_EMERALD_ORE)) {
			return 25;
		}
		if (st.is(Blocks.GOLD_ORE) || st.is(Blocks.DEEPSLATE_GOLD_ORE)
			|| st.is(Blocks.IRON_ORE) || st.is(Blocks.DEEPSLATE_IRON_ORE)) {
			return 12;
		}
		if (st.is(BlockTags.LOGS)) {
			return 5;
		}
		return 3;
	}

	public static void ejecutarGolpeAreaNivel20(AldeanoGuardiaEntity guardia, LivingEntity objetivoPrincipal) {
		if (guardia.getNivel() < 20 || !(guardia.level() instanceof ServerLevel serverLevel)) return;
		AABB area = objetivoPrincipal.getBoundingBox().inflate(2.5D);
		List<LivingEntity> cercanos = serverLevel.getEntitiesOfClass(
			LivingEntity.class,
			area,
			e -> e.isAlive() && e != guardia && e != objetivoPrincipal && !guardia.esAliado(e)
		);
		float danoExtra = 3.0F + (guardia.getNivel() - 20) * 0.3F;
		for (LivingEntity enemigo : cercanos) {
			enemigo.hurtServer(serverLevel, guardia.damageSources().mobAttack(guardia), danoExtra);
		}
	}

	public static void aplicarRecompensaNivel30(AldeanoGuardiaEntity guardia) {
		if (guardia.getNivel() < 30 || guardia.level() == null || guardia.level().isClientSide()) return;
		if (guardia.yaRecibioPremioNivel30()) return;

		guardia.marcarPremioNivel30();
		if ("CAPITAN".equals(guardia.getRangoMilitar())) {
			ItemStack actual = guardia.getMainHandItem();
			if (!actual.isEmpty() && !esEspadaLegendaria(actual)) {
				guardia.guardarEnMochila(actual.copy());
			}
			ItemStack espada = crearEspadaLegendaria(guardia);
			guardia.setItemSlot(EquipmentSlot.MAINHAND, espada);
			Player dueno = guardia.obtenerDueno();
			if (dueno != null) {
				dueno.displayClientMessage(
					Component.literal("§6§l[¡] " + guardia.getNombreCorto() + " alcanzó Nv. 30 y forjó su Espada Legendaria!"),
					false
				);
			}
		}
	}

	public static ItemStack crearEspadaLegendaria(AldeanoGuardiaEntity guardia) {
		ItemStack espada = new ItemStack(Items.NETHERITE_SWORD);
		espada.set(DataComponents.CUSTOM_NAME, Component.literal("§6§lEspada Legendaria del Capitán"));
		var lookup = guardia.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		espada.enchant(lookup.getOrThrow(Enchantments.SHARPNESS), 5);
		espada.enchant(lookup.getOrThrow(Enchantments.FIRE_ASPECT), 2);
		espada.enchant(lookup.getOrThrow(Enchantments.UNBREAKING), 3);
		return espada;
	}

	public static boolean esEspadaLegendaria(ItemStack stack) {
		if (stack.isEmpty() || !stack.is(Items.NETHERITE_SWORD)) return false;
		Component nombre = stack.get(DataComponents.CUSTOM_NAME);
		return nombre != null && nombre.getString().contains("Espada Legendaria del Capitán");
	}

	public static void onGuardiaMuere(ServerLevel level, AldeanoGuardiaEntity caido) {
		Player dueno = caido.obtenerDueno();
		if (dueno != null) {
			dueno.displayClientMessage(
				Component.literal("§c[Aviso] " + caido.getNombreCorto() + " [Nv. " + caido.getNivel() + "] ha caído en batalla."),
				false
			);
		}
		if (!(dueno instanceof ServerPlayer sp)) return;

		String rangoCaido = caido.getRangoMilitar();
		List<AldeanoGuardiaEntity> vivos = TemplateMod.obtenerGuardiasDeDueno(sp);
		vivos.removeIf(g -> g == caido || !g.isAlive());
		if (vivos.isEmpty()) return;

		if ("CAPITAN".equals(rangoCaido)) {
			AldeanoGuardiaEntity nuevoCapitan = buscarMejorCandidato(vivos, "GENERAL");
			if (nuevoCapitan == null) nuevoCapitan = buscarMejorCandidato(vivos, "SUBGENERAL");
			if (nuevoCapitan == null) nuevoCapitan = buscarMejorCandidato(vivos, "SOLDADO");
			if (nuevoCapitan != null) {
				String anterior = nuevoCapitan.getRangoMilitar();
				ascenderGuardia(nuevoCapitan, "CAPITAN", sp);
				if ("GENERAL".equals(anterior)) {
					AldeanoGuardiaEntity nuevoGen = buscarMejorCandidato(vivos, "SUBGENERAL");
					if (nuevoGen == null) nuevoGen = buscarMejorCandidato(vivos, "SOLDADO");
					if (nuevoGen != null) ascenderGuardia(nuevoGen, "GENERAL", sp);
				}
			}
		} else if ("GENERAL".equals(rangoCaido)) {
			AldeanoGuardiaEntity nuevoGen = buscarMejorCandidato(vivos, "SUBGENERAL");
			if (nuevoGen == null) nuevoGen = buscarMejorCandidato(vivos, "SOLDADO");
			if (nuevoGen != null) {
				String anterior = nuevoGen.getRangoMilitar();
				ascenderGuardia(nuevoGen, "GENERAL", sp);
				if ("SUBGENERAL".equals(anterior)) {
					AldeanoGuardiaEntity nuevoSub = buscarMejorCandidato(vivos, "SOLDADO");
					if (nuevoSub != null) ascenderGuardia(nuevoSub, "SUBGENERAL", sp);
				}
			}
		} else if ("SUBGENERAL".equals(rangoCaido)) {
			AldeanoGuardiaEntity nuevoSub = buscarMejorCandidato(vivos, "SOLDADO");
			if (nuevoSub != null) {
				ascenderGuardia(nuevoSub, "SUBGENERAL", sp);
			}
		}
	}

	private static AldeanoGuardiaEntity buscarMejorCandidato(List<AldeanoGuardiaEntity> lista, String rangoBuscado) {
		return lista.stream()
			.filter(g -> rangoBuscado.equals(g.getRangoMilitar()))
			.min(Comparator.comparingInt(AldeanoGuardiaEntity::getNumeroGuardia))
			.orElse(null);
	}

	private static void ascenderGuardia(AldeanoGuardiaEntity guardia, String nuevoRango, ServerPlayer dueno) {
		guardia.setRangoMilitar(nuevoRango);
		aplicarEstadisticasPorNivel(guardia);
		guardia.heal(guardia.getMaxHealth());
		dueno.displayClientMessage(
			Component.literal("§e[Ascenso] " + guardia.getNombreCorto() + " ha ascendido a " + nuevoRango + "."),
			false
		);
	}

	public static void revisarAlertasTacticas(AldeanoGuardiaEntity guardia) {
		Player dueno = guardia.obtenerDueno();
		if (dueno == null || dueno.level() != guardia.level()) return;

		if (guardia.getCooldownAlertaCreeper() > 0) {
			guardia.reducirCooldownAlertaCreeper(40);
		} else {
			List<Creeper> creepers = guardia.level().getEntitiesOfClass(Creeper.class, dueno.getBoundingBox().inflate(9.0D), Creeper::isAlive);
			if (!creepers.isEmpty()) {
				guardia.setCooldownAlertaCreeper(240);
				dueno.displayClientMessage(
					Component.literal("§e[" + guardia.getNombreCorto() + "]: ¡Cuidado jefe, hay un Creeper cerca de ti!"),
					false
				);
			}
		}

		if (guardia.getCooldownAlertaEquipo() > 0) {
			guardia.reducirCooldownAlertaEquipo(40);
		} else {
			ItemStack mano = guardia.getMainHandItem();
			if (!mano.isEmpty() && mano.isDamageableItem()) {
				int restante = mano.getMaxDamage() - mano.getDamageValue();
				if (restante <= 15) {
					guardia.setCooldownAlertaEquipo(600);
					dueno.displayClientMessage(
						Component.literal("§7[" + guardia.getNombreCorto() + "]: Mi " + mano.getHoverName().getString() + " está por romperse."),
						false
					);
				}
			}
		}
	}
}
