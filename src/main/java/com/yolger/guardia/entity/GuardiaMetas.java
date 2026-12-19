package com.yolger.guardia.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

public class GuardiaMetas {

	public static class TrabajarGoal extends Goal {
		private final AldeanoGuardiaEntity guardia;
		private BlockPos objetivoActual;
		private int ticksPicando = 0;
		private int ticksSinProgreso = 0;
		private int ticksEscaneo = 0;
		private final List<BlockPos> bloquesPilar = new ArrayList<>();
		private boolean desmontandoPilar = false;
		private final Direction direccionTunel;

		public TrabajarGoal(AldeanoGuardiaEntity guardia) {
			this.guardia = guardia;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
			Direction[] horizontales = new Direction[]{
				Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST
			};
			int indice = Math.abs(guardia.getId()) % horizontales.length;
			this.direccionTunel = horizontales[indice];
		}

		@Override
		public boolean canUse() {
			if (this.guardia.isQuieto() || this.guardia.isEnPatrulla()) {
				return false;
			}
			String tarea = this.guardia.getTareaActual();
			if (tarea == null || tarea.equals("NINGUNA")) {
				return false;
			}
			return this.guardia.getTarget() == null || !this.guardia.getTarget().isAlive();
		}

		@Override
		public boolean canContinueToUse() {
			return this.canUse();
		}

		@Override
		public void stop() {
			this.objetivoActual = null;
			this.ticksPicando = 0;
			this.ticksSinProgreso = 0;
			this.guardia.getNavigation().stop();
		}

		@Override
		public void tick() {
			if (!(this.guardia.level() instanceof ServerLevel serverLevel)) {
				return;
			}

			// 1. Prioridad absoluta: desmontar pilar propio si terminó la meta o bajó
			if (this.desmontandoPilar || !this.bloquesPilar.isEmpty()) {
				boolean metaCumplida = this.guardia.getMetaCantidad() > 0
					&& this.guardia.getProgresoCantidad() >= this.guardia.getMetaCantidad();
				if (this.desmontandoPilar || metaCumplida) {
					this.desmontandoPilar = true;
					this.ejecutarDesmontajePilar(serverLevel);
					return;
				}
			}

			// 2. Aspiradora de drops cercanos (recoger diamantes, minerales y madera del suelo)
			if (this.recogerItemsCercanos(serverLevel)) {
				return;
			}

			// 3. Antorchas automáticas en oscuridad al minar
			if (this.guardia.getTareaActual().startsWith("MINAR")) {
				this.colocarAntorchaSiOscuro(serverLevel);
			}

			// 4. Buscar bloque objetivo si no tenemos o ya no es válido
			this.ticksEscaneo++;
			if (this.objetivoActual == null || !this.esBloqueObjetivo(serverLevel.getBlockState(this.objetivoActual)) || this.ticksEscaneo >= 40) {
				this.ticksEscaneo = 0;
				this.objetivoActual = this.buscarBloqueObjetivo64(serverLevel);
			}

			// 5. Si hay un bloque objetivo encontrado en el radio de 64 bloques
			if (this.objetivoActual != null) {
				this.procesarHaciaObjetivo(serverLevel, this.objetivoActual);
				return;
			}

			// 6. Si no hay menas visibles cerca, explorar cueva o excavar túnel sin quedarse quieto
			String tarea = this.guardia.getTareaActual();
			if (tarea.startsWith("MINAR")) {
				this.explorarOExcavarMina(serverLevel, tarea);
			} else if (tarea.startsWith("TALAR")) {
				this.patrullarBuscandoArboles(serverLevel);
			}
		}

		private void procesarHaciaObjetivo(ServerLevel level, BlockPos metaPos) {
			double distSq = this.guardia.distanceToSqr(Vec3.atCenterOf(metaPos));
			this.guardia.getLookControl().setLookAt(metaPos.getX() + 0.5D, metaPos.getY() + 0.5D, metaPos.getZ() + 0.5D);

			// Si está cerca, comprobar línea de visión real (prohibido picar a través de paredes o Bedrock)
			if (distSq <= 16.0D) {
				BlockPos bloqueoEnMedio = this.obtenerPrimerBloqueEnLineaVision(level, metaPos);
				if (bloqueoEnMedio != null && !bloqueoEnMedio.equals(metaPos)) {
					BlockState estadoObstaculo = level.getBlockState(bloqueoEnMedio);
					if (estadoObstaculo.is(Blocks.BEDROCK) || estadoObstaculo.getDestroySpeed(level, bloqueoEnMedio) < 0) {
						// Detrás de Bedrock: descartar objetivo
						this.objetivoActual = null;
						return;
					}
					// Picar primero el bloque de pared que está en medio
					this.picarBloqueReal(level, bloqueoEnMedio, false);
					return;
				}

				// Línea de visión despejada: picar el bloque objetivo real
				this.guardia.getNavigation().stop();
				this.picarBloqueReal(level, metaPos, true);
				return;
			}

			// Si el árbol o mena está alto (más de 3 bloques arriba) y estamos justo debajo, hacer pilar
			int difY = metaPos.getY() - this.guardia.blockPosition().getY();
			double distHorizSq = Math.pow(metaPos.getX() - this.guardia.getX(), 2) + Math.pow(metaPos.getZ() - this.guardia.getZ(), 2);
			if (difY >= 3 && difY <= 12 && distHorizSq <= 4.5D) {
				this.subirConPilar(level);
				return;
			}

			// Moverse hacia el objetivo evitando lava y precipicios
			if (!this.esPasoSeguro(level, metaPos)) {
				this.objetivoActual = null;
				return;
			}

			this.guardia.getNavigation().moveTo(metaPos.getX() + 0.5D, metaPos.getY(), metaPos.getZ() + 0.5D, 1.15D);
			this.ticksSinProgreso++;
			if (this.ticksSinProgreso > 60) {
				this.ticksSinProgreso = 0;
				// Abrir paso si está atascado contra piedra o tierra
				BlockPos frente = this.guardia.blockPosition().relative(this.guardia.getDirection());
				this.despejarPaso1x2(level, frente);
			}
		}

		private BlockPos obtenerPrimerBloqueEnLineaVision(ServerLevel level, BlockPos destino) {
			Vec3 inicio = this.guardia.getEyePosition();
			Vec3 fin = Vec3.atCenterOf(destino);
			BlockHitResult hit = level.clip(new ClipContext(
				inicio,
				fin,
				ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE,
				this.guardia
			));
			if (hit.getType() == HitResult.Type.BLOCK) {
				return hit.getBlockPos();
			}
			return null;
		}

		private void picarBloqueReal(ServerLevel level, BlockPos pos, boolean esObjetivoFinal) {
			BlockState state = level.getBlockState(pos);
			if (state.isAir() || state.is(Blocks.BEDROCK) || state.getDestroySpeed(level, pos) < 0) {
				if (esObjetivoFinal) {
					this.objetivoActual = null;
				}
				return;
			}

			this.guardia.swing(InteractionHand.MAIN_HAND);
			this.ticksPicando++;
			int tiempoNecesario = this.calcularTicksPicado(state);

			if (this.ticksPicando >= tiempoNecesario) {
				this.ticksPicando = 0;
				this.ticksSinProgreso = 0;
				boolean eraMena = this.esMenaValiosa(state);

				level.destroyBlock(pos, true, this.guardia);
				this.guardia.ganarExperiencia(GuardiaSistemas.xpPorBloque(state));

				if (esObjetivoFinal) {
					this.objetivoActual = null;
					this.guardia.registrarBloqueRecolectado(eraMena);
					if (this.guardia.getMetaCantidad() > 0
						&& this.guardia.getProgresoCantidad() >= this.guardia.getMetaCantidad()) {
						this.finalizarMetaCantidad(level);
					}
				}
			}
		}

		private void finalizarMetaCantidad(ServerLevel level) {
			int total = this.guardia.getMetaCantidad();
			this.guardia.setTareaActual("NINGUNA");
			this.guardia.setMetaCantidad(0);
			this.guardia.setProgresoCantidad(0);
			if (!this.bloquesPilar.isEmpty()) {
				this.desmontandoPilar = true;
			}
			Player dueno = this.guardia.obtenerDueno();
			if (dueno instanceof ServerPlayer sp) {
				sp.sendSystemMessage(Component.literal("§a[" + this.guardia.getNombreMostrado() + "]: ¡Meta completada (" + total + "/" + total + ")!"));
			}
		}

		private boolean recogerItemsCercanos(ServerLevel level) {
			AABB area = this.guardia.getBoundingBox().inflate(8.0D, 4.0D, 8.0D);
			List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class, area, item -> item.isAlive() && !item.getItem().isEmpty());
			if (items.isEmpty()) {
				return false;
			}

			ItemEntity masCercano = items.stream()
				.min(Comparator.comparingDouble(this.guardia::distanceToSqr))
				.orElse(null);

			if (masCercano == null) {
				return false;
			}

			double distSq = this.guardia.distanceToSqr(masCercano);
			if (distSq <= 3.2D) {
				ItemStack stack = masCercano.getItem();
				ItemStack sobrante = this.guardia.guardarEnMochila(stack.copy());
				if (sobrante.isEmpty()) {
					masCercano.discard();
				} else {
					masCercano.setItem(sobrante);
				}
				level.playSound(null, this.guardia.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.NEUTRAL, 0.4F, 1.2F);
				return true;
			}

			if (this.esPasoSeguro(level, masCercano.blockPosition())) {
				this.guardia.getNavigation().moveTo(masCercano, 1.25D);
				return true;
			}
			return false;
		}

		private void subirConPilar(ServerLevel level) {
			BlockPos pies = this.guardia.blockPosition();
			BlockPos cabeza = pies.above(2);
			if (!level.getBlockState(cabeza).isAir() && !level.getBlockState(cabeza).is(Blocks.BEDROCK)) {
				level.destroyBlock(cabeza, true, this.guardia);
			}
			this.guardia.setDeltaMovement(this.guardia.getDeltaMovement().x, 0.42D, this.guardia.getDeltaMovement().z);
			if (level.getBlockState(pies).canBeReplaced()) {
				level.setBlockAndUpdate(pies, Blocks.COBBLESTONE.defaultBlockState());
				this.bloquesPilar.add(pies.immutable());
			}
		}

		private void ejecutarDesmontajePilar(ServerLevel level) {
			if (this.bloquesPilar.isEmpty()) {
				this.desmontandoPilar = false;
				return;
			}
			BlockPos tope = this.bloquesPilar.get(this.bloquesPilar.size() - 1);
			if (level.getBlockState(tope).is(Blocks.COBBLESTONE)) {
				level.destroyBlock(tope, false, this.guardia);
			}
			this.bloquesPilar.remove(this.bloquesPilar.size() - 1);
			if (this.bloquesPilar.isEmpty()) {
				this.desmontandoPilar = false;
			}
		}

		private void colocarAntorchaSiOscuro(ServerLevel level) {
			BlockPos pies = this.guardia.blockPosition();
			if (level.getMaxLocalRawBrightness(pies) > 2) {
				return;
			}
			if (!level.getBlockState(pies).isAir() || !level.getBlockState(pies.below()).isSolidRender()) {
				return;
			}
			if (this.guardia.consumirItemDeMochila(Items.TORCH, 1)) {
				level.setBlockAndUpdate(pies, Blocks.TORCH.defaultBlockState());
			}
		}

		private void explorarOExcavarMina(ServerLevel level, String tarea) {
			int yObjetivo = this.obtenerCapaIdeal(tarea);
			BlockPos pies = this.guardia.blockPosition();

			// 1. Si hay una cueva natural abierta alrededor, explorarla primero
			BlockPos pasoCueva = this.buscarGaleriaCueva(level, pies);
			if (pasoCueva != null) {
				this.guardia.getNavigation().moveTo(pasoCueva.getX() + 0.5D, pasoCueva.getY(), pasoCueva.getZ() + 0.5D, 1.15D);
				return;
			}

			// 2. Si aún está muy arriba de la capa ideal, bajar en escalera segura
			if (pies.getY() > yObjetivo + 3) {
				BlockPos adelante = pies.relative(this.direccionTunel);
				BlockPos abajoAdelante = adelante.below();
				if (this.esSeguroPicar(level, adelante) && this.esSeguroPicar(level, adelante.above()) && this.esSeguroPicar(level, abajoAdelante)) {
					this.despejarPaso1x2(level, adelante);
					if (!level.getBlockState(abajoAdelante).isAir()) {
						this.picarBloqueReal(level, abajoAdelante, false);
					} else {
						this.guardia.getNavigation().moveTo(abajoAdelante.getX() + 0.5D, abajoAdelante.getY(), abajoAdelante.getZ() + 0.5D, 1.1D);
					}
					return;
				}
			}

			// 3. Abrir túnel horizontal 1x2 en su dirección asignada
			BlockPos frente = pies.relative(this.direccionTunel);
			if (!this.esPasoSeguro(level, frente)) {
				// Girar 90 grados si hay lava o vacío delante
				BlockPos lado = pies.relative(this.direccionTunel.getClockWise());
				this.despejarPaso1x2(level, lado);
				this.guardia.getNavigation().moveTo(lado.getX() + 0.5D, lado.getY(), lado.getZ() + 0.5D, 1.1D);
				return;
			}

			this.despejarPaso1x2(level, frente);
			this.guardia.getNavigation().moveTo(frente.getX() + 0.5D, frente.getY(), frente.getZ() + 0.5D, 1.15D);
		}

		private BlockPos buscarGaleriaCueva(ServerLevel level, BlockPos centro) {
			for (Direction dir : Direction.Plane.HORIZONTAL) {
				BlockPos check = centro.relative(dir, 3);
				if (level.getBlockState(check).isAir()
					&& level.getBlockState(check.above()).isAir()
					&& level.getBlockState(check.below()).isSolidRender()
					&& this.esPasoSeguro(level, check)) {
					return check;
				}
			}
			return null;
		}

		private void patrullarBuscandoArboles(ServerLevel level) {
			BlockPos destino = this.guardia.blockPosition().relative(this.direccionTunel, 6);
			if (this.esPasoSeguro(level, destino)) {
				this.guardia.getNavigation().moveTo(destino.getX() + 0.5D, destino.getY(), destino.getZ() + 0.5D, 1.15D);
			}
		}

		private void despejarPaso1x2(ServerLevel level, BlockPos posPies) {
			BlockPos posCabeza = posPies.above();
			if (!level.getBlockState(posCabeza).isAir() && this.esSeguroPicar(level, posCabeza)) {
				this.picarBloqueReal(level, posCabeza, false);
				return;
			}
			if (!level.getBlockState(posPies).isAir() && this.esSeguroPicar(level, posPies)) {
				this.picarBloqueReal(level, posPies, false);
			}
		}

		private boolean esSeguroPicar(ServerLevel level, BlockPos pos) {
			BlockState state = level.getBlockState(pos);
			if (state.is(Blocks.BEDROCK) || state.getDestroySpeed(level, pos) < 0) {
				return false;
			}
			for (Direction dir : Direction.values()) {
				if (level.getFluidState(pos.relative(dir)).is(FluidTags.LAVA)) {
					return false;
				}
			}
			return true;
		}

		private boolean esPasoSeguro(ServerLevel level, BlockPos pos) {
			if (level.getFluidState(pos).is(FluidTags.LAVA) || level.getFluidState(pos.below()).is(FluidTags.LAVA)) {
				return false;
			}
			// Evitar caídas de más de 4 bloques
			int caida = 0;
			BlockPos cursor = pos.below();
			while (caida <= 5 && cursor.getY() > level.getMinY() && level.getBlockState(cursor).isAir()) {
				caida++;
				cursor = cursor.below();
			}
			return caida <= 4;
		}

		private BlockPos buscarBloqueObjetivo64(ServerLevel level) {
			BlockPos origen = this.guardia.blockPosition();
			BlockPos mejor = null;
			double mejorDistSq = Double.MAX_VALUE;

			// Fase 1: Escaneo detallado cercano (radio 16)
			for (int dx = -16; dx <= 16; dx++) {
				for (int dy = -12; dy <= 16; dy++) {
					for (int dz = -16; dz <= 16; dz++) {
						BlockPos pos = origen.offset(dx, dy, dz);
						if (this.esBloqueObjetivo(level.getBlockState(pos))) {
							double d = pos.distSqr(origen);
							if (d < mejorDistSq) {
								mejorDistSq = d;
								mejor = pos.immutable();
							}
						}
					}
				}
			}
			if (mejor != null) {
				return mejor;
			}

			// Fase 2: Escaneo lejano hasta 64 bloques en todas las direcciones (paso 2 para cero lag)
			for (int dx = -64; dx <= 64; dx += 2) {
				for (int dy = -64; dy <= 64; dy += 2) {
					for (int dz = -64; dz <= 64; dz += 2) {
						BlockPos pos = origen.offset(dx, dy, dz);
						if (this.esBloqueObjetivo(level.getBlockState(pos))) {
							double d = pos.distSqr(origen);
							if (d < mejorDistSq) {
								mejorDistSq = d;
								mejor = pos.immutable();
							}
						}
					}
				}
			}
			return mejor;
		}

		private boolean esBloqueObjetivo(BlockState state) {
			String tarea = this.guardia.getTareaActual();
			if (tarea == null) {
				return false;
			}
			return switch (tarea) {
				case "MINAR_DIAMANTE" -> state.is(Blocks.DIAMOND_ORE) || state.is(Blocks.DEEPSLATE_DIAMOND_ORE);
				case "MINAR_HIERRO" -> state.is(Blocks.IRON_ORE) || state.is(Blocks.DEEPSLATE_IRON_ORE);
				case "MINAR_ORO" -> state.is(Blocks.GOLD_ORE) || state.is(Blocks.DEEPSLATE_GOLD_ORE) || state.is(Blocks.NETHER_GOLD_ORE);
				case "MINAR_CARBON" -> state.is(Blocks.COAL_ORE) || state.is(Blocks.DEEPSLATE_COAL_ORE);
				case "MINAR_ESMERALDA" -> state.is(Blocks.EMERALD_ORE) || state.is(Blocks.DEEPSLATE_EMERALD_ORE);
				case "MINAR_REDSTONE" -> state.is(Blocks.REDSTONE_ORE) || state.is(Blocks.DEEPSLATE_REDSTONE_ORE);
				case "MINAR_LAPIS" -> state.is(Blocks.LAPIS_ORE) || state.is(Blocks.DEEPSLATE_LAPIS_ORE);
				case "MINAR_COBRE" -> state.is(Blocks.COPPER_ORE) || state.is(Blocks.DEEPSLATE_COPPER_ORE);
				case "MINAR_CUARZO" -> state.is(Blocks.NETHER_QUARTZ_ORE);
				case "MINAR_ANCIENT" -> state.is(Blocks.ANCIENT_DEBRIS);
				case "MINAR_OBSIDIANA" -> state.is(Blocks.OBSIDIAN) || state.is(Blocks.CRYING_OBSIDIAN);
				case "MINAR_PIEDRA" -> state.is(Blocks.STONE) || state.is(Blocks.COBBLESTONE) || state.is(Blocks.DEEPSLATE);
				case "MINAR_TIERRA" -> state.is(Blocks.DIRT) || state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.SAND) || state.is(Blocks.GRAVEL);
				case "MINAR_TODO" -> this.esMenaValiosa(state);
				case "TALAR_MADERA" -> state.is(BlockTags.LOGS);
				default -> false;
			};
		}

		private boolean esMenaValiosa(BlockState state) {
			return state.is(Blocks.DIAMOND_ORE) || state.is(Blocks.DEEPSLATE_DIAMOND_ORE)
				|| state.is(Blocks.IRON_ORE) || state.is(Blocks.DEEPSLATE_IRON_ORE)
				|| state.is(Blocks.GOLD_ORE) || state.is(Blocks.DEEPSLATE_GOLD_ORE)
				|| state.is(Blocks.COAL_ORE) || state.is(Blocks.DEEPSLATE_COAL_ORE)
				|| state.is(Blocks.EMERALD_ORE) || state.is(Blocks.DEEPSLATE_EMERALD_ORE)
				|| state.is(Blocks.REDSTONE_ORE) || state.is(Blocks.DEEPSLATE_REDSTONE_ORE)
				|| state.is(Blocks.LAPIS_ORE) || state.is(Blocks.DEEPSLATE_LAPIS_ORE)
				|| state.is(Blocks.COPPER_ORE) || state.is(Blocks.DEEPSLATE_COPPER_ORE)
				|| state.is(Blocks.NETHER_QUARTZ_ORE) || state.is(Blocks.ANCIENT_DEBRIS);
		}

		private int obtenerCapaIdeal(String tarea) {
			return switch (tarea) {
				case "MINAR_DIAMANTE", "MINAR_REDSTONE" -> -54;
				case "MINAR_HIERRO", "MINAR_LAPIS" -> 16;
				case "MINAR_ORO" -> -16;
				case "MINAR_CARBON", "MINAR_COBRE" -> 48;
				case "MINAR_ANCIENT" -> 15;
				default -> -20;
			};
		}

		private int calcularTicksPicado(BlockState state) {
			ItemStack mano = this.guardia.getMainHandItem();
			boolean tieneHerramienta = !mano.isEmpty();
			if (state.is(Blocks.OBSIDIAN) || state.is(Blocks.CRYING_OBSIDIAN) || state.is(Blocks.ANCIENT_DEBRIS)) {
				return tieneHerramienta ? 35 : 90;
			}
			if (state.is(BlockTags.LOGS) || state.is(Blocks.DIRT) || state.is(Blocks.SAND)) {
				return tieneHerramienta ? 8 : 16;
			}
			return tieneHerramienta ? 12 : 28;
		}
	}

	public static class PatrullarZonaGoal extends Goal {
		private final AldeanoGuardiaEntity guardia;
		private double angulo = 0.0D;
		private int ticksSiguientePunto = 0;

		public PatrullarZonaGoal(AldeanoGuardiaEntity guardia) {
			this.guardia = guardia;
			this.setFlags(EnumSet.of(Flag.MOVE));
			this.angulo = (guardia.getId() % 8) * (Math.PI / 4.0D);
		}

		@Override
		public boolean canUse() {
			return this.guardia.isEnPatrulla()
				&& !this.guardia.isQuieto()
				&& (this.guardia.getTarget() == null || !this.guardia.getTarget().isAlive());
		}

		@Override
		public void tick() {
			this.ticksSiguientePunto--;
			if (this.ticksSiguientePunto > 0 && !this.guardia.getNavigation().isDone()) {
				return;
			}
			this.ticksSiguientePunto = 45;
			this.angulo += Math.PI / 4.0D;

			BlockPos centro = this.guardia.getCentroPatrulla();
			if (centro == null) {
				Player dueno = this.guardia.obtenerDueno();
				centro = dueno != null ? dueno.blockPosition() : this.guardia.blockPosition();
			}

			double radio = 6.5D;
			double destX = centro.getX() + Math.cos(this.angulo) * radio;
			double destZ = centro.getZ() + Math.sin(this.angulo) * radio;
			this.guardia.getNavigation().moveTo(destX, centro.getY(), destZ, 1.05D);
		}
	}

	public static class SeguirDuenoGoal extends Goal {
		private final AldeanoGuardiaEntity guardia;
		private final double velocidad;
		private final float distanciaInicio;
		private final float distanciaParada;
		private LivingEntity dueno;
		private int ticksRecalculo = 0;

		public SeguirDuenoGoal(AldeanoGuardiaEntity guardia, double velocidad, float distanciaInicio, float distanciaParada) {
			this.guardia = guardia;
			this.velocidad = velocidad;
			this.distanciaInicio = distanciaInicio;
			this.distanciaParada = distanciaParada;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			if (this.guardia.isQuieto() || this.guardia.isEnPatrulla()) {
				return false;
			}
			if (!this.guardia.getTareaActual().equals("NINGUNA")) {
				return false;
			}
			if (this.guardia.getTarget() != null && this.guardia.getTarget().isAlive()) {
				return false;
			}
			LivingEntity propietario = this.guardia.obtenerDueno();
			if (propietario == null || propietario.isSpectator()) {
				return false;
			}
			if (this.guardia.distanceToSqr(propietario) < (double) (this.distanciaInicio * this.distanciaInicio)) {
				return false;
			}
			this.dueno = propietario;
			return true;
		}

		@Override
		public boolean canContinueToUse() {
			if (this.guardia.isQuieto() || this.guardia.isEnPatrulla() || !this.guardia.getTareaActual().equals("NINGUNA")) {
				return false;
			}
			if (this.guardia.getTarget() != null && this.guardia.getTarget().isAlive()) {
				return false;
			}
			return this.dueno != null && this.dueno.isAlive()
				&& this.guardia.distanceToSqr(this.dueno) > (double) (this.distanciaParada * this.distanciaParada);
		}

		@Override
		public void tick() {
			if (this.dueno == null) {
				return;
			}
			this.guardia.getLookControl().setLookAt(this.dueno, 15.0F, (float) this.guardia.getMaxHeadXRot());
			this.ticksRecalculo--;
			if (this.ticksRecalculo <= 0) {
				this.ticksRecalculo = 8;
				double distSq = this.guardia.distanceToSqr(this.dueno);
				if (distSq > 400.0D && this.guardia.level() instanceof ServerLevel serverLevel) {
					this.teletransportarCercaDeDueno(serverLevel);
				} else {
					this.guardia.getNavigation().moveTo(this.dueno, this.velocidad);
				}
			}
		}

		private void teletransportarCercaDeDueno(ServerLevel level) {
			BlockPos base = this.dueno.blockPosition();
			for (int intento = 0; intento < 10; intento++) {
				int dx = level.random.nextInt(5) - 2;
				int dz = level.random.nextInt(5) - 2;
				if (dx == 0 && dz == 0) {
					continue;
				}
				BlockPos candidato = base.offset(dx, 0, dz);
				if (level.getBlockState(candidato).isAir()
					&& level.getBlockState(candidato.above()).isAir()
					&& level.getBlockState(candidato.below()).isSolidRender()) {
					this.guardia.teleportTo(candidato.getX() + 0.5D, candidato.getY(), candidato.getZ() + 0.5D);
					this.guardia.getNavigation().stop();
					return;
				}
			}
		}
	}

	public static class DefenderDuenoGoal extends Goal {
		private final AldeanoGuardiaEntity guardia;
		private LivingEntity atacante;
		private int timestampUltimoGolpe;

		public DefenderDuenoGoal(AldeanoGuardiaEntity guardia) {
			this.guardia = guardia;
			this.setFlags(EnumSet.of(Flag.TARGET));
		}

		@Override
		public boolean canUse() {
			LivingEntity dueno = this.guardia.obtenerDueno();
			if (dueno == null) {
				return false;
			}
			this.atacante = dueno.getLastHurtByMob();
			int timestamp = dueno.getLastHurtByMobTimestamp();
			return timestamp != this.timestampUltimoGolpe
				&& this.atacante != null
				&& this.atacante.isAlive()
				&& !this.guardia.esAliado(this.atacante);
		}

		@Override
		public void start() {
			this.guardia.setTarget(this.atacante);
			LivingEntity dueno = this.guardia.obtenerDueno();
			if (dueno != null) {
				this.timestampUltimoGolpe = dueno.getLastHurtByMobTimestamp();
			}
			super.start();
		}
	}

	public static class AyudarDuenoGoal extends Goal {
		private final AldeanoGuardiaEntity guardia;
		private LivingEntity objetivoDueno;
		private int timestampUltimoAtaque;

		public AyudarDuenoGoal(AldeanoGuardiaEntity guardia) {
			this.guardia = guardia;
			this.setFlags(EnumSet.of(Flag.TARGET));
		}

		@Override
		public boolean canUse() {
			LivingEntity dueno = this.guardia.obtenerDueno();
			if (dueno == null) {
				return false;
			}
			this.objetivoDueno = dueno.getLastHurtMob();
			int timestamp = dueno.getLastHurtMobTimestamp();
			return timestamp != this.timestampUltimoAtaque
				&& this.objetivoDueno != null
				&& this.objetivoDueno.isAlive()
				&& !this.guardia.esAliado(this.objetivoDueno);
		}

		@Override
		public void start() {
			this.guardia.setTarget(this.objetivoDueno);
			LivingEntity dueno = this.guardia.obtenerDueno();
			if (dueno != null) {
				this.timestampUltimoAtaque = dueno.getLastHurtMobTimestamp();
			}
			super.start();
		}
	}

	public static class RelevoCompaneroGoal extends Goal {
		private final AldeanoGuardiaEntity guardia;
		private LivingEntity enemigoDeAliado;
		private int ticksCooldown = 0;

		public RelevoCompaneroGoal(AldeanoGuardiaEntity guardia) {
			this.guardia = guardia;
			this.setFlags(EnumSet.of(Flag.TARGET));
		}

		@Override
		public boolean canUse() {
			if (this.ticksCooldown > 0) {
				this.ticksCooldown--;
				return false;
			}
			this.ticksCooldown = 15;
			if (!(this.guardia.level() instanceof ServerLevel serverLevel)) {
				return false;
			}
			AABB area = this.guardia.getBoundingBox().inflate(20.0D);
			List<AldeanoGuardiaEntity> aliados = serverLevel.getEntitiesOfClass(
				AldeanoGuardiaEntity.class,
				area,
				a -> a != this.guardia && a.isAlive() && this.guardia.esAliado(a)
			);
			for (AldeanoGuardiaEntity aliado : aliados) {
				LivingEntity agresor = aliado.getLastHurtByMob();
				if (agresor != null && agresor.isAlive() && !this.guardia.esAliado(agresor)) {
					this.enemigoDeAliado = agresor;
					return true;
				}
			}
			return false;
		}

		@Override
		public void start() {
			this.guardia.setTarget(this.enemigoDeAliado);
			super.start();
		}
	}

	public static class CazarAnimalesGoal extends Goal {
		private final AldeanoGuardiaEntity guardia;
		private Animal presa;
		private int ticksBusqueda = 0;

		public CazarAnimalesGoal(AldeanoGuardiaEntity guardia) {
			this.guardia = guardia;
			this.setFlags(EnumSet.of(Flag.TARGET));
		}

		@Override
		public boolean canUse() {
			if (!this.guardia.isModoCaza() || this.guardia.isQuieto()) {
				return false;
			}
			if (this.ticksBusqueda > 0) {
				this.ticksBusqueda--;
				return false;
			}
			this.ticksBusqueda = 20;
			if (!(this.guardia.level() instanceof ServerLevel serverLevel)) {
				return false;
			}
			AABB area = this.guardia.getBoundingBox().inflate(64.0D, 16.0D, 64.0D);
			List<Animal> animales = serverLevel.getEntitiesOfClass(
				Animal.class,
				area,
				a -> a.isAlive() && !a.isBaby() && !a.isVehicle()
			);
			if (animales.isEmpty()) {
				return false;
			}
			this.presa = animales.stream()
				.min(Comparator.comparingDouble(this.guardia::distanceToSqr))
				.orElse(null);
			return this.presa != null;
		}

		@Override
		public void start() {
			this.guardia.setTarget(this.presa);
			super.start();
		}
	}
}
