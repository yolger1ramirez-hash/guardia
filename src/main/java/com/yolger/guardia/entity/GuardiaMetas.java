package com.yolger.guardia.entity;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

public class GuardiaMetas {

	public static class TrabajarGoal extends Goal {
		private final AldeanoGuardiaEntity guardia;
		private BlockPos objetivoPos;
		private int ticksSinAvance = 0;
		private int cooldownAccion = 0;
		private final List<BlockPos> bloquesPilar = new ArrayList<>();
		private boolean desmontandoPilar = false;

		public TrabajarGoal(AldeanoGuardiaEntity guardia) {
			this.guardia = guardia;
			this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			if (this.guardia.estaQuieto() || this.guardia.getTarget() != null) {
				return false;
			}
			String trabajo = this.guardia.getTipoTrabajo();
			if (trabajo.equals("NINGUNA") || trabajo.equals("CAZA")) {
				return !this.bloquesPilar.isEmpty();
			}
			this.objetivoPos = this.buscarBloqueObjetivo();
			return this.objetivoPos != null || this.esMineriaProfunda(trabajo) || !this.bloquesPilar.isEmpty();
		}

		@Override
		public boolean canContinueToUse() {
			if (this.guardia.getTarget() != null) {
				return false;
			}
			if (this.desmontandoPilar && !this.bloquesPilar.isEmpty()) {
				return true;
			}
			if (this.guardia.estaQuieto()) {
				return false;
			}
			String trabajo = this.guardia.getTipoTrabajo();
			if (trabajo.equals("NINGUNA") || trabajo.equals("CAZA")) {
				return false;
			}
			if (this.objetivoPos != null && GuardiaSistemas.esBloqueObjetivo(trabajo, this.guardia.level().getBlockState(this.objetivoPos))) {
				return this.ticksSinAvance < 300;
			}
			return this.esMineriaProfunda(trabajo) && this.ticksSinAvance < 300;
		}

		private boolean esMineriaProfunda(String trabajo) {
			return trabajo.equals("DIAMANTE") || trabajo.equals("HIERRO") || trabajo.equals("ORO")
				|| trabajo.equals("CARBON") || trabajo.equals("OBSIDIANA");
		}

		@Override
		public void start() {
			this.ticksSinAvance = 0;
			this.desmontandoPilar = false;
			String trabajo = this.guardia.getTipoTrabajo();
			if (trabajo.equals("MADERA")) {
				this.guardia.equiparHerramienta("MADERA");
			} else if (trabajo.equals("TIERRA")) {
				this.guardia.equiparHerramienta("PALA");
			} else if (!trabajo.equals("NINGUNA")) {
				this.guardia.equiparHerramienta("MINERIA");
			}
		}

		@Override
		public void stop() {
			this.objetivoPos = null;
			this.ticksSinAvance = 0;
		}

		@Override
		public void tick() {
			Level level = this.guardia.level();

			if (this.cooldownAccion > 0) {
				this.cooldownAccion--;
				return;
			}

			// 1. Desmontar pilar propio de arriba hacia abajo al terminar
			if (this.desmontandoPilar && !this.bloquesPilar.isEmpty()) {
				BlockPos tope = this.bloquesPilar.remove(this.bloquesPilar.size() - 1);
				if (level.getBlockState(tope).is(Blocks.COBBLESTONE)) {
					this.guardia.equiparHerramienta("MINERIA");
					this.guardia.swing(InteractionHand.MAIN_HAND);
					level.destroyBlock(tope, true, this.guardia);
				}
				this.cooldownAccion = 8;
				if (this.bloquesPilar.isEmpty()) {
					this.desmontandoPilar = false;
				}
				return;
			}

			String trabajo = this.guardia.getTipoTrabajo();
			if (trabajo.equals("NINGUNA") || trabajo.equals("CAZA")) {
				if (!this.bloquesPilar.isEmpty()) {
					this.desmontandoPilar = true;
				}
				return;
			}

			if (this.objetivoPos == null || !GuardiaSistemas.esBloqueObjetivo(trabajo, level.getBlockState(this.objetivoPos))) {
				this.objetivoPos = this.buscarBloqueObjetivo();
			}

			BlockPos pies = this.guardia.blockPosition();

			// 2. Si no hay mena visible aún en minería profunda, excavar escalera hacia la capa ideal
			if (this.objetivoPos == null) {
				if (this.esMineriaProfunda(trabajo)) {
					int yMeta = GuardiaSistemas.alturaObjetivoMineria(trabajo);
					if (pies.getY() > yMeta) {
						this.excavarEscaleraAbajo(level, pies);
					} else {
						this.excavarTunelAdelante(level, pies);
					}
					return;
				}
				if (!this.bloquesPilar.isEmpty()) {
					this.desmontandoPilar = true;
				} else {
					this.guardia.detenerTrabajoPorFaltaBloques();
				}
				return;
			}

			this.guardia.getLookControl().setLookAt(
				this.objetivoPos.getX() + 0.5D,
				this.objetivoPos.getY() + 0.5D,
				this.objetivoPos.getZ() + 0.5D
			);

			double distSq = this.guardia.distanceToSqr(
				this.objetivoPos.getX() + 0.5D,
				this.objetivoPos.getY() + 0.5D,
				this.objetivoPos.getZ() + 0.5D
			);

			// 3. Picar el bloque objetivo si está al alcance
			if (distSq <= 16.0D) {
				BlockState estadoObj = level.getBlockState(this.objetivoPos);
				int xpGanada = GuardiaSistemas.calcularXpPorBloque(estadoObj);
				GuardiaSistemas.prepararHerramientaParaBloque(this.guardia, estadoObj);
				this.guardia.swing(InteractionHand.MAIN_HAND);
				level.destroyBlock(this.objetivoPos, true, this.guardia);
				this.guardia.ganarXp(xpGanada);
				this.cooldownAccion = 10;
				this.ticksSinAvance = 0;
				this.objetivoPos = this.buscarBloqueObjetivo();
				if (this.objetivoPos == null && !this.bloquesPilar.isEmpty()) {
					this.desmontandoPilar = true;
				}
				return;
			}

			this.ticksSinAvance++;
			int difY = this.objetivoPos.getY() - pies.getY();

			this.guardia.getNavigation().moveTo(
				this.objetivoPos.getX() + 0.5D,
				this.objetivoPos.getY(),
				this.objetivoPos.getZ() + 0.5D,
				1.1D
			);

			// 4. Pilar hacia arriba si el objetivo está alto (ej. copas de árboles)
			if (difY > 2 && Math.abs(this.objetivoPos.getX() - pies.getX()) <= 2 && Math.abs(this.objetivoPos.getZ() - pies.getZ()) <= 2) {
				BlockPos arriba = pies.above(2);
				BlockState estadoArriba = level.getBlockState(arriba);
				if (!estadoArriba.isAir() && estadoArriba.getDestroySpeed(level, arriba) >= 0.0F) {
					GuardiaSistemas.prepararHerramientaParaBloque(this.guardia, estadoArriba);
					this.guardia.swing(InteractionHand.MAIN_HAND);
					level.destroyBlock(arriba, true, this.guardia);
				}
				if (this.guardia.onGround() && level.getBlockState(pies).isAir()) {
					this.guardia.setDeltaMovement(new Vec3(0.0D, 0.42D, 0.0D));
					this.guardia.setPos(pies.getX() + 0.5D, pies.getY() + 1.05D, pies.getZ() + 0.5D);
					level.setBlockAndUpdate(pies, Blocks.COBBLESTONE.defaultBlockState());
					this.bloquesPilar.add(pies.immutable());
					this.cooldownAccion = 10;
					this.ticksSinAvance = 0;
				}
				return;
			}

			// 5. Bajada en escalera hacia menas profundas
			if (difY < -1) {
				this.excavarEscaleraAbajo(level, pies);
				return;
			}

			// 6. Abrir túnel horizontal si un bloque obstaculiza el paso hacia el objetivo
			this.excavarTunelAdelante(level, pies);
		}

		private void excavarEscaleraAbajo(Level level, BlockPos pies) {
			BlockPos frentePies = pies.relative(this.guardia.getDirection());
			BlockPos frenteCabeza = frentePies.above();
			BlockPos escalonAbajo = frentePies.below();
			BlockPos debajo = pies.below();

			if (this.hayPeligroLavaOBedrock(level, debajo) || this.hayPeligroLavaOBedrock(level, escalonAbajo) || this.hayPeligroLavaOBedrock(level, escalonAbajo.below())) {
				this.guardia.detenerPorPeligroLava();
				return;
			}

			if (this.picarSiSolido(level, frenteCabeza)) return;
			if (this.picarSiSolido(level, frentePies)) return;
			if (this.picarSiSolido(level, escalonAbajo)) return;
			if (this.picarSiSolido(level, debajo)) return;

			this.guardia.getNavigation().moveTo(escalonAbajo.getX() + 0.5D, escalonAbajo.getY(), escalonAbajo.getZ() + 0.5D, 1.1D);
			this.ticksSinAvance = 0;
		}

		private void excavarTunelAdelante(Level level, BlockPos pies) {
			BlockPos frentePies = pies.relative(this.guardia.getDirection());
			BlockPos frenteCabeza = frentePies.above();

			if (this.hayPeligroLavaOBedrock(level, frentePies) || this.hayPeligroLavaOBedrock(level, frenteCabeza)) {
				this.guardia.detenerPorPeligroLava();
				return;
			}

			if (this.picarSiSolido(level, frenteCabeza)) return;
			if (this.picarSiSolido(level, frentePies)) return;

			this.guardia.getNavigation().moveTo(frentePies.getX() + 0.5D, frentePies.getY(), frentePies.getZ() + 0.5D, 1.1D);
		}

		private boolean hayPeligroLavaOBedrock(Level level, BlockPos pos) {
			BlockState state = level.getBlockState(pos);
			return state.getFluidState().is(Fluids.LAVA) || state.is(Blocks.BEDROCK);
		}

		private boolean picarSiSolido(Level level, BlockPos pos) {
			BlockState state = level.getBlockState(pos);
			if (!state.isAir() && state.getFluidState().isEmpty() && state.getDestroySpeed(level, pos) >= 0.0F) {
				GuardiaSistemas.prepararHerramientaParaBloque(this.guardia, state);
				this.guardia.swing(InteractionHand.MAIN_HAND);
				level.destroyBlock(pos, true, this.guardia);
				this.cooldownAccion = 8;
				this.ticksSinAvance = 0;
				return true;
			}
			return false;
		}

		private BlockPos buscarBloqueObjetivo() {
			BlockPos centro = this.guardia.blockPosition();
			Level level = this.guardia.level();
			String trabajo = this.guardia.getTipoTrabajo();
			int minY = this.esMineriaProfunda(trabajo) ? Math.max(level.getMinY() + 2, centro.getY() - 80) : centro.getY() - 12;
			int maxY = Math.min(level.getMaxY() - 2, centro.getY() + 18);

			BlockPos masCercano = null;
			double mejorDist = Double.MAX_VALUE;

			for (int y = maxY; y >= minY; y--) {
				for (int dx = -14; dx <= 14; dx++) {
					for (int dz = -14; dz <= 14; dz++) {
						BlockPos pos = new BlockPos(centro.getX() + dx, y, centro.getZ() + dz);
						if (GuardiaSistemas.esBloqueObjetivo(trabajo, level.getBlockState(pos))) {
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
	}

	public static class SeguirDuenoGoal extends Goal {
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
			String trabajo = this.guardia.getTipoTrabajo();
			if (this.guardia.estaQuieto() || this.guardia.getTarget() != null || (!trabajo.equals("NINGUNA") && !trabajo.equals("CAZA"))) {
				return false;
			}
			Player p = this.guardia.getDueno();
			if (p == null || p.isSpectator() || !p.isAlive()) {
				return false;
			}
			if (trabajo.equals("CAZA") && this.guardia.distanceToSqr(p) < 400.0D) {
				return false;
			}
			double distReq = this.guardia.estaEnFormacion() ? 2.25D : (double) (this.distanciaInicio * this.distanciaInicio);
			if (this.guardia.distanceToSqr(p) < distReq) {
				return false;
			}
			this.dueno = p;
			return true;
		}

		@Override
		public boolean canContinueToUse() {
			String trabajo = this.guardia.getTipoTrabajo();
			if (this.guardia.estaQuieto() || this.guardia.getTarget() != null || (!trabajo.equals("NINGUNA") && !trabajo.equals("CAZA")) || this.dueno == null || !this.dueno.isAlive()) {
				return false;
			}
			double stopDist = this.guardia.estaEnFormacion() ? 1.5D : (double) (this.distanciaParada * this.distanciaParada);
			return this.guardia.distanceToSqr(this.dueno) > stopDist;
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

			// Teletransporte automático estilo lobo si está a >= 16 bloques
			if (this.guardia.distanceToSqr(this.dueno) >= 256.0D && !this.guardia.isPassenger()) {
				this.guardia.teletransportarCercaDe(this.dueno);
				return;
			}

			if (--this.contadorRuta <= 0) {
				this.contadorRuta = 10;
				Vec3 destino = this.guardia.calcularPosicionEscolta(this.dueno);
				if (this.guardia.getVehicle() instanceof AbstractHorse caballo) {
					caballo.getNavigation().moveTo(destino.x, destino.y, destino.z, this.velocidad);
				} else {
					this.guardia.getNavigation().moveTo(destino.x, destino.y, destino.z, this.velocidad);
				}
			}
		}
	}

	public static class DefenderDuenoGoal extends TargetGoal {
		private final AldeanoGuardiaEntity guardia;
		private LivingEntity atacante;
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
			this.atacante = dueno.getLastHurtByMob();
			int i = dueno.getLastHurtByMobTimestamp();
			return i != this.timestamp && this.atacante != null && !this.guardia.esAliado(this.atacante) && this.atacante.isAlive();
		}

		@Override
		public void start() {
			this.mob.setTarget(this.atacante);
			Player dueno = this.guardia.getDueno();
			if (dueno != null) {
				this.timestamp = dueno.getLastHurtByMobTimestamp();
			}
			super.start();
		}
	}

	public static class AyudarDuenoGoal extends TargetGoal {
		private final AldeanoGuardiaEntity guardia;
		private LivingEntity victima;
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
			this.victima = dueno.getLastHurtMob();
			int i = dueno.getLastHurtMobTimestamp();
			return i != this.timestamp && this.victima != null && !this.guardia.esAliado(this.victima) && this.victima.isAlive();
		}

		@Override
		public void start() {
			this.mob.setTarget(this.victima);
			Player dueno = this.guardia.getDueno();
			if (dueno != null) {
				this.timestamp = dueno.getLastHurtMobTimestamp();
			}
			super.start();
		}
	}

	public static class CazarAnimalesGoal extends TargetGoal {
		private final AldeanoGuardiaEntity guardia;
		private Animal presa;
		private int cooldownBusqueda = 0;

		public CazarAnimalesGoal(AldeanoGuardiaEntity guardia) {
			super(guardia, false);
			this.guardia = guardia;
			this.setFlags(EnumSet.of(Goal.Flag.TARGET));
		}

		@Override
		public boolean canUse() {
			if (!this.guardia.getTipoTrabajo().equals("CAZA") || this.guardia.estaQuieto()) {
				return false;
			}
			if (this.cooldownBusqueda > 0) {
				this.cooldownBusqueda--;
				return false;
			}
			this.cooldownBusqueda = 20;
			var animales = this.guardia.level().getEntitiesOfClass(
				Animal.class,
				this.guardia.getBoundingBox().inflate(20.0D),
				a -> a.isAlive() && !a.isBaby() && !(a instanceof AbstractHorse) && !this.guardia.esAliado(a)
			);
			if (animales.isEmpty()) {
				return false;
			}
			this.presa = animales.get(0);
			return true;
		}

		@Override
		public void start() {
			this.mob.setTarget(this.presa);
			super.start();
		}
	}
}
