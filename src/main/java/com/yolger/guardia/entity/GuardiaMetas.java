package com.yolger.guardia.entity;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

public final class GuardiaMetas {
	private GuardiaMetas() {
	}

	public static class TrabajarGoal extends Goal {
		private final AldeanoGuardiaEntity guardia;
		private BlockPos objetivoPos;
		private int ticksSinAvance = 0;
		private int cooldownAccion = 0;
		private int dirX = 1;
		private int dirZ = 0;
		private boolean direccionInicializada = false;
		private final List<BlockPos> bloquesPilar = new ArrayList<>();
		private boolean bajandoPilar = false;

		public TrabajarGoal(AldeanoGuardiaEntity guardia) {
			this.guardia = guardia;
			this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
		}

		private void inicializarDireccionPorNumero() {
			if (this.direccionInicializada) {
				return;
			}
			this.direccionInicializada = true;
			int idx = Math.abs(this.guardia.getNumeroGuardia() - 1) % 8;
			switch (idx) {
				case 0 -> { this.dirX = 1; this.dirZ = 0; }
				case 1 -> { this.dirX = -1; this.dirZ = 0; }
				case 2 -> { this.dirX = 0; this.dirZ = 1; }
				case 3 -> { this.dirX = 0; this.dirZ = -1; }
				case 4 -> { this.dirX = 1; this.dirZ = 1; }
				case 5 -> { this.dirX = -1; this.dirZ = -1; }
				case 6 -> { this.dirX = 1; this.dirZ = -1; }
				default -> { this.dirX = -1; this.dirZ = 1; }
			}
		}

		@Override
		public boolean canUse() {
			if (!this.bloquesPilar.isEmpty()) {
				this.bajandoPilar = true;
				return true;
			}
			if (this.guardia.estaQuieto() || this.guardia.getTarget() != null) {
				return false;
			}
			String trabajo = this.guardia.getTipoTrabajo();
			if (trabajo.equals("NINGUNA") || trabajo.equals("CAZA")) {
				return false;
			}
			this.inicializarDireccionPorNumero();
			this.objetivoPos = this.buscarBloqueObjetivo();
			return true;
		}

		@Override
		public boolean canContinueToUse() {
			if (this.bajandoPilar && !this.bloquesPilar.isEmpty()) {
				return true;
			}
			if (this.guardia.estaQuieto() || this.guardia.getTarget() != null) {
				return false;
			}
			String trabajo = this.guardia.getTipoTrabajo();
			return !trabajo.equals("NINGUNA") && !trabajo.equals("CAZA");
		}

		@Override
		public void start() {
			this.ticksSinAvance = 0;
			this.inicializarDireccionPorNumero();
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
			Level level = this.guardia.level();
			if (this.cooldownAccion > 0) {
				this.cooldownAccion--;
				return;
			}

			if (this.bajandoPilar || (!this.bloquesPilar.isEmpty() && this.guardia.getTipoTrabajo().equals("NINGUNA"))) {
				if (this.desmontarPilarPaso(level)) {
					return;
				}
				this.bajandoPilar = false;
			}

			String trabajo = this.guardia.getTipoTrabajo();
			if (trabajo.equals("NINGUNA") || trabajo.equals("CAZA") || this.guardia.estaQuieto()) {
				return;
			}

			if (this.objetivoPos == null || !this.esBloqueObjetivo(level.getBlockState(this.objetivoPos)) || this.ticksSinAvance > 140) {
				this.objetivoPos = this.buscarBloqueObjetivo();
				this.ticksSinAvance = 0;
			}

			BlockPos pies = this.guardia.blockPosition();

			if (this.objetivoPos != null) {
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

				if (distSq <= 20.25D) {
					BlockState estadoObj = level.getBlockState(this.objetivoPos);
					if (this.esBloqueObjetivo(estadoObj)) {
						this.picarBloqueConRegistro(level, this.objetivoPos, estadoObj, true);
						this.cooldownAccion = 8;
						this.ticksSinAvance = 0;
						this.objetivoPos = this.buscarBloqueObjetivo();
						if (this.objetivoPos == null && !this.bloquesPilar.isEmpty()) {
							this.bajandoPilar = true;
						}
					}
					return;
				}

				this.ticksSinAvance++;
				int difY = this.objetivoPos.getY() - pies.getY();
				int dx = Integer.compare(this.objetivoPos.getX(), pies.getX());
				int dz = Integer.compare(this.objetivoPos.getZ(), pies.getZ());

				// Subir con pilar si el objetivo esta arriba y cerca en horizontal
				if (difY > 2 && Math.abs(this.objetivoPos.getX() - pies.getX()) <= 2 && Math.abs(this.objetivoPos.getZ() - pies.getZ()) <= 2) {
					BlockPos arriba = pies.above(2);
					BlockState estArriba = level.getBlockState(arriba);
					if (!estArriba.isAir() && estArriba.getDestroySpeed(level, arriba) >= 0.0F) {
						this.picarBloqueConRegistro(level, arriba, estArriba, false);
						this.cooldownAccion = 7;
						return;
					}
					if (this.guardia.onGround() && level.getBlockState(pies).isAir()) {
						this.guardia.setDeltaMovement(new Vec3(0.0D, 0.42D, 0.0D));
						this.guardia.setPos(pies.getX() + 0.5D, pies.getY() + 1.05D, pies.getZ() + 0.5D);
						level.setBlockAndUpdate(pies, Blocks.COBBLESTONE.defaultBlockState());
						this.bloquesPilar.add(pies.immutable());
						this.cooldownAccion = 8;
						this.ticksSinAvance = 0;
					}
					return;
				}

				// Si hay una cueva natural abierta hacia el objetivo, caminar por ella
				if (this.hayCuevaAbierta(level, pies, dx, dz)) {
					this.guardia.getNavigation().moveTo(
						this.objetivoPos.getX() + 0.5D,
						this.objetivoPos.getY(),
						this.objetivoPos.getZ() + 0.5D,
						1.15D
					);
				}

				if (difY < -1) {
					this.excavarEscaleraAbajo(level, pies, dx, dz);
				} else {
					this.excavarTunelHorizontal(level, pies, dx, dz);
				}
				return;
			}

			// No hay bloque objetivo visible en 64 bloques: explorar cuevas o excavar hacia la capa ideal y luego tunel lateral
			int alturaIdeal = GuardiaSistemas.alturaIdealTrabajo(trabajo);
			if (!trabajo.equals("MADERA") && !trabajo.equals("TIERRA") && !trabajo.equals("PIEDRA") && pies.getY() > alturaIdeal + 3) {
				if (this.explorarCuevaCercana(level, pies)) {
					return;
				}
				this.excavarEscaleraAbajo(level, pies, this.dirX, this.dirZ);
			} else {
				if (this.explorarCuevaCercana(level, pies)) {
					return;
				}
				this.excavarTunelHorizontal(level, pies, this.dirX, this.dirZ);
			}
		}

		private boolean hayCuevaAbierta(Level level, BlockPos pies, int dx, int dz) {
			if (dx == 0 && dz == 0) {
				return false;
			}
			BlockPos frente = pies.offset(dx, 0, dz);
			return level.getBlockState(frente).isAir() && level.getBlockState(frente.above()).isAir();
		}

		private boolean explorarCuevaCercana(Level level, BlockPos pies) {
			for (Direction dir : Direction.Plane.HORIZONTAL) {
				BlockPos paso = pies.relative(dir);
				BlockPos paso2 = pies.relative(dir, 2);
				if (level.getBlockState(paso).isAir() && level.getBlockState(paso.above()).isAir()
					&& level.getBlockState(paso2).isAir() && level.getBlockState(paso2.above()).isAir()) {
					if (!level.getBlockState(paso2.below()).isAir() && !level.getBlockState(paso2.below()).getFluidState().is(Fluids.LAVA)) {
						this.dirX = dir.getStepX();
						this.dirZ = dir.getStepZ();
						this.guardia.getNavigation().moveTo(paso2.getX() + 0.5D, paso2.getY(), paso2.getZ() + 0.5D, 1.1D);
						this.cooldownAccion = 8;
						return true;
					}
				}
			}
			return false;
		}

		private void excavarEscaleraAbajo(Level level, BlockPos pies, int dx, int dz) {
			if (dx == 0 && dz == 0) {
				dx = this.dirX;
				dz = this.dirZ;
			}
			BlockPos debajo = pies.below();
			BlockPos dosDebajo = pies.below(2);
			if (this.esPeligroso(level, debajo) || this.esPeligroso(level, dosDebajo)) {
				this.rotarDireccion();
				this.excavarTunelHorizontal(level, pies, this.dirX, this.dirZ);
				return;
			}

			BlockPos frentePies = pies.offset(dx, 0, dz);
			BlockPos frenteCabeza = frentePies.above();
			BlockPos frenteAbajo = frentePies.below();

			if (this.esPeligroso(level, frentePies) || this.esPeligroso(level, frenteCabeza) || this.esPeligroso(level, frenteAbajo)) {
				this.rotarDireccion();
				return;
			}

			if (this.romperSiSolido(level, frenteCabeza)) {
				return;
			}
			if (this.romperSiSolido(level, frentePies)) {
				return;
			}
			if (this.romperSiSolido(level, frenteAbajo)) {
				return;
			}

			this.guardia.getNavigation().moveTo(frenteAbajo.getX() + 0.5D, frenteAbajo.getY(), frenteAbajo.getZ() + 0.5D, 1.1D);
			this.cooldownAccion = 6;
		}

		private void excavarTunelHorizontal(Level level, BlockPos pies, int dx, int dz) {
			if (dx == 0 && dz == 0) {
				dx = this.dirX;
				dz = this.dirZ;
			}
			BlockPos frentePies = pies.offset(dx, 0, dz);
			BlockPos frenteCabeza = frentePies.above();
			BlockPos sueloFrente = frentePies.below();

			if (this.esPeligroso(level, frentePies) || this.esPeligroso(level, frenteCabeza) || this.esPeligroso(level, sueloFrente)) {
				this.rotarDireccion();
				return;
			}

			if (this.romperSiSolido(level, frenteCabeza)) {
				return;
			}
			if (this.romperSiSolido(level, frentePies)) {
				return;
			}

			if (level.getBlockState(sueloFrente).isAir()) {
				level.setBlockAndUpdate(sueloFrente, Blocks.COBBLESTONE.defaultBlockState());
			}

			this.guardia.getNavigation().moveTo(frentePies.getX() + 0.5D, frentePies.getY(), frentePies.getZ() + 0.5D, 1.1D);
			this.cooldownAccion = 6;
		}

		private void rotarDireccion() {
			int viejoX = this.dirX;
			this.dirX = -this.dirZ;
			this.dirZ = viejoX;
			if (this.dirX == 0 && this.dirZ == 0) {
				this.dirX = 1;
			}
		}

		private boolean esPeligroso(Level level, BlockPos pos) {
			BlockState state = level.getBlockState(pos);
			if (state.getFluidState().is(Fluids.LAVA) || state.is(Blocks.LAVA) || state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE)) {
				return true;
			}
			return state.is(Blocks.BEDROCK);
		}

		private boolean romperSiSolido(Level level, BlockPos pos) {
			BlockState state = level.getBlockState(pos);
			if (state.isAir() || !state.getFluidState().isEmpty()) {
				return false;
			}
			if (state.getDestroySpeed(level, pos) < 0.0F) {
				this.rotarDireccion();
				return true;
			}
			boolean cuentaParaMeta = this.esBloqueObjetivo(state);
			this.picarBloqueConRegistro(level, pos, state, cuentaParaMeta);
			this.cooldownAccion = 7;
			return true;
		}

		private void picarBloqueConRegistro(Level level, BlockPos pos, BlockState state, boolean cuentaParaMeta) {
			String herramienta = GuardiaSistemas.herramientaParaBloque(state, this.guardia.getTipoTrabajo());
			this.guardia.equiparHerramienta(herramienta);
			this.guardia.swing(InteractionHand.MAIN_HAND);
			level.destroyBlock(pos, true, this.guardia);
			this.guardia.ganarXp(GuardiaSistemas.xpPorBloque(state));
			if (cuentaParaMeta) {
				this.guardia.registrarBloqueRecolectado();
			}
		}

		private boolean desmontarPilarPaso(Level level) {
			while (!this.bloquesPilar.isEmpty()) {
				BlockPos tope = this.bloquesPilar.get(this.bloquesPilar.size() - 1);
				BlockState st = level.getBlockState(tope);
				if (!st.is(Blocks.COBBLESTONE)) {
					this.bloquesPilar.remove(this.bloquesPilar.size() - 1);
					continue;
				}
				this.guardia.equiparHerramienta("MINERIA");
				this.guardia.swing(InteractionHand.MAIN_HAND);
				level.destroyBlock(tope, true, this.guardia);
				this.bloquesPilar.remove(this.bloquesPilar.size() - 1);
				this.cooldownAccion = 6;
				return true;
			}
			return false;
		}

		private BlockPos buscarBloqueObjetivo() {
			BlockPos centro = this.guardia.blockPosition();
			Level level = this.guardia.level();
			String trabajo = this.guardia.getTipoTrabajo();
			BlockPos masCercano = null;
			double mejorPuntuacion = Double.MAX_VALUE;

			int radioH = 64;
			int minY = Math.max(level.getMinY() + 1, centro.getY() - 64);
			int maxY = Math.min(level.getMaxY() - 1, centro.getY() + 64);

			// Barrido cercano preciso (16 bloques)
			for (int dx = -16; dx <= 16; dx++) {
				for (int dz = -16; dz <= 16; dz++) {
					for (int y = Math.max(minY, centro.getY() - 16); y <= Math.min(maxY, centro.getY() + 16); y++) {
						BlockPos pos = new BlockPos(centro.getX() + dx, y, centro.getZ() + dz);
						if (this.esBloqueObjetivo(level.getBlockState(pos))) {
							double score = this.calcularPuntuacion(centro, pos);
							if (score < mejorPuntuacion) {
								mejorPuntuacion = score;
								masCercano = pos.immutable();
							}
						}
					}
				}
			}
			if (masCercano != null) {
				return masCercano;
			}

			// Barrido amplio hasta 64 bloques en todas las direcciones (paso 2 para rendimiento en 2GB RAM / Aternos)
			int offsetParidad = Math.abs(this.guardia.getNumeroGuardia()) % 2;
			for (int dx = -radioH + offsetParidad; dx <= radioH; dx += 2) {
				for (int dz = -radioH + offsetParidad; dz <= radioH; dz += 2) {
					for (int y = minY; y <= maxY; y += 2) {
						BlockPos pos = new BlockPos(centro.getX() + dx, y, centro.getZ() + dz);
						if (this.esBloqueObjetivo(level.getBlockState(pos))) {
							double score = this.calcularPuntuacion(centro, pos);
							if (score < mejorPuntuacion) {
								mejorPuntuacion = score;
								masCercano = pos.immutable();
							}
						}
					}
				}
			}
			return masCercano;
		}

		private double calcularPuntuacion(BlockPos centro, BlockPos pos) {
			double d = centro.distSqr(pos);
			int dx = pos.getX() - centro.getX();
			int dz = pos.getZ() - centro.getZ();
			// Favorece ligeramente la direccion asignada a este guardia para que no vayan todos al mismo bloque
			if ((dx * this.dirX + dz * this.dirZ) > 0) {
				d *= 0.85D;
			}
			return d;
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
			if (this.guardia.estaQuieto() || this.guardia.getTarget() != null || !this.guardia.getTipoTrabajo().equals("NINGUNA")
				|| this.dueno == null || !this.dueno.isAlive()) {
				return false;
			}
			return this.guardia.distanceToSqr(this.dueno) > (double) (this.distanciaParada * this.distanciaParada);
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
			double distSq = this.guardia.distanceToSqr(this.dueno);

			if (distSq >= 256.0D) {
				this.guardia.teletransportarCercaDe(this.dueno, this.guardia.getNumeroGuardia());
				return;
			}

			if (--this.contadorRuta <= 0) {
				this.contadorRuta = 10;
				if (this.guardia.getVehicle() instanceof AbstractHorse caballo) {
					caballo.getNavigation().moveTo(this.dueno, this.velocidad * 1.15D);
				} else {
					this.guardia.getNavigation().moveTo(this.dueno, this.velocidad);
				}
			}
		}
	}

	public static class DefenderDuenoGoal extends TargetGoal {
		private final AldeanoGuardiaEntity guardia;
		private LivingEntity atacante;
		private int timestampAtaque;

		public DefenderDuenoGoal(AldeanoGuardiaEntity guardia) {
			super(guardia, false);
			this.guardia = guardia;
			this.setFlags(EnumSet.of(Goal.Flag.TARGET));
		}

		@Override
		public boolean canUse() {
			Player dueno = this.guardia.getDueno();
			if (dueno == null || !dueno.isAlive()) {
				return false;
			}
			this.atacante = dueno.getLastHurtByMob();
			int time = dueno.getLastHurtByMobTimestamp();
			return time != this.timestampAtaque
				&& this.atacante != null
				&& this.atacante.isAlive()
				&& !this.guardia.esAliado(this.atacante)
				&& this.canAttack(this.atacante, TargetingConditions.DEFAULT);
		}

		@Override
		public void start() {
			this.mob.setTarget(this.atacante);
			Player dueno = this.guardia.getDueno();
			if (dueno != null) {
				this.timestampAtaque = dueno.getLastHurtByMobTimestamp();
			}
			super.start();
		}
	}

	public static class AyudarDuenoGoal extends TargetGoal {
		private final AldeanoGuardiaEntity guardia;
		private LivingEntity victima;
		private int timestampGolpe;

		public AyudarDuenoGoal(AldeanoGuardiaEntity guardia) {
			super(guardia, false);
			this.guardia = guardia;
			this.setFlags(EnumSet.of(Goal.Flag.TARGET));
		}

		@Override
		public boolean canUse() {
			Player dueno = this.guardia.getDueno();
			if (dueno == null || !dueno.isAlive()) {
				return false;
			}
			this.victima = dueno.getLastHurtMob();
			int time = dueno.getLastHurtMobTimestamp();
			return time != this.timestampGolpe
				&& this.victima != null
				&& this.victima.isAlive()
				&& !this.guardia.esAliado(this.victima)
				&& this.canAttack(this.victima, TargetingConditions.DEFAULT);
		}

		@Override
		public void start() {
			this.mob.setTarget(this.victima);
			Player dueno = this.guardia.getDueno();
			if (dueno != null) {
				this.timestampGolpe = dueno.getLastHurtMobTimestamp();
			}
			super.start();
		}
	}

	public static class CazarAnimalesGoal extends TargetGoal {
		private final AldeanoGuardiaEntity guardia;
		private Animal presa;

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
			var animales = this.guardia.level().getEntitiesOfClass(
				Animal.class,
				this.guardia.getBoundingBox().inflate(24.0D),
				a -> a.isAlive() && !a.isBaby() && !(a instanceof AbstractHorse)
			);
			if (animales.isEmpty()) {
				return false;
			}
			animales.sort((a, b) -> Double.compare(this.guardia.distanceToSqr(a), this.guardia.distanceToSqr(b)));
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
