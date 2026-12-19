package com.yolger.guardia.entity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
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

public class GuardiaMetas {

	private static final Map<UUID, BlockPos> BLOQUES_RESERVADOS = new HashMap<>();

	public static void liberarReserva(UUID idGuardia) {
		BLOQUES_RESERVADOS.remove(idGuardia);
	}

	private static boolean estaReservadoPorOtro(UUID miId, BlockPos pos) {
		for (Map.Entry<UUID, BlockPos> entry : BLOQUES_RESERVADOS.entrySet()) {
			if (!entry.getKey().equals(miId) && entry.getValue().equals(pos)) {
				return true;
			}
		}
		return false;
	}

	public static class SeguirDuenoGoal extends Goal {
		private final AldeanoGuardiaEntity guardia;
		private final double velocidad;
		private final float distanciaMinima;
		private final float distanciaMaxima;
		private Player dueno;
		private int ticksRecalculo;

		public SeguirDuenoGoal(AldeanoGuardiaEntity guardia, double velocidad, float distanciaMaxima, float distanciaMinima) {
			this.guardia = guardia;
			this.velocidad = velocidad;
			this.distanciaMaxima = distanciaMaxima;
			this.distanciaMinima = distanciaMinima;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			if (this.guardia.estaQuieto() || this.guardia.estaEnPatrulla() || this.guardia.getModoTrabajo() != null) {
				return false;
			}
			Player p = this.guardia.obtenerDueno();
			if (p == null || !p.isAlive() || p.isSpectator()) {
				return false;
			}
			if (this.guardia.distanceToSqr(p) < (double) (this.distanciaMaxima * this.distanciaMaxima)) {
				return false;
			}
			this.dueno = p;
			return true;
		}

		@Override
		public boolean canContinueToUse() {
			if (this.guardia.estaQuieto() || this.guardia.estaEnPatrulla() || this.guardia.getModoTrabajo() != null) {
				return false;
			}
			if (this.dueno == null || !this.dueno.isAlive() || this.dueno.isSpectator()) {
				return false;
			}
			return this.guardia.distanceToSqr(this.dueno) > (double) (this.distanciaMinima * this.distanciaMinima);
		}

		@Override
		public void start() {
			this.ticksRecalculo = 0;
		}

		@Override
		public void stop() {
			this.dueno = null;
			this.guardia.getNavigation().stop();
		}

		@Override
		public void tick() {
			if (this.dueno == null) {
				return;
			}
			this.guardia.getLookControl().setLookAt(this.dueno, 15.0F, (float) this.guardia.getMaxHeadXRot());
			if (--this.ticksRecalculo <= 0) {
				this.ticksRecalculo = 5;
				double distSq = this.guardia.distanceToSqr(this.dueno);
				if (distSq >= 400.0D && !this.guardia.isPassenger()) {
					this.intentarTeletransportarCerca(this.dueno.blockPosition());
				} else {
					this.guardia.getNavigation().moveTo(this.dueno, this.velocidad);
				}
			}
		}

		private void intentarTeletransportarCerca(BlockPos centro) {
			Level nivel = this.guardia.level();
			for (int i = 0; i < 12; i++) {
				int dx = this.guardia.getRandom().nextInt(5) - 2;
				int dz = this.guardia.getRandom().nextInt(5) - 2;
				if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1) {
					continue;
				}
				for (int dy = -2; dy <= 2; dy++) {
					BlockPos pos = centro.offset(dx, dy, dz);
					if (nivel.getBlockState(pos.below()).isSolid()
						&& nivel.getBlockState(pos).isAir()
						&& nivel.getBlockState(pos.above()).isAir()) {
						this.guardia.snapTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, this.guardia.getYRot(), this.guardia.getXRot());
						this.guardia.getNavigation().stop();
						return;
					}
				}
			}
		}
	}

	public static class PatrullarZonaGoal extends Goal {
		private final AldeanoGuardiaEntity guardia;
		private BlockPos centroPatrulla;
		private int anguloGrados;
		private int ticksEspera;

		public PatrullarZonaGoal(AldeanoGuardiaEntity guardia) {
			this.guardia = guardia;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			if (!this.guardia.estaEnPatrulla() || this.guardia.getTarget() != null) {
				return false;
			}
			Player dueno = this.guardia.obtenerDueno();
			if (dueno != null) {
				this.centroPatrulla = dueno.blockPosition();
			} else if (this.centroPatrulla == null) {
				this.centroPatrulla = this.guardia.blockPosition();
			}
			return true;
		}

		@Override
		public boolean canContinueToUse() {
			return this.guardia.estaEnPatrulla() && this.guardia.getTarget() == null;
		}

		@Override
		public void start() {
			this.anguloGrados = (this.guardia.getNumeroGuardia() * 72) % 360;
			this.ticksEspera = 0;
		}

		@Override
		public void tick() {
			Player dueno = this.guardia.obtenerDueno();
			if (dueno != null && this.guardia.distanceToSqr(dueno) < 900.0D) {
				this.centroPatrulla = dueno.blockPosition();
			}
			if (this.centroPatrulla == null) {
				return;
			}
			if (--this.ticksEspera <= 0) {
				this.ticksEspera = 18;
				this.anguloGrados = (this.anguloGrados + 45) % 360;
				double rad = Math.toRadians(this.anguloGrados);
				int radio = 7;
				int tx = this.centroPatrulla.getX() + (int) Math.round(Math.cos(rad) * radio);
				int tz = this.centroPatrulla.getZ() + (int) Math.round(Math.sin(rad) * radio);
				BlockPos destino = new BlockPos(tx, this.centroPatrulla.getY(), tz);
				this.guardia.getNavigation().moveTo(destino.getX() + 0.5D, destino.getY(), destino.getZ() + 0.5D, 1.05D);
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
			this.setFlags(EnumSet.of(Flag.TARGET));
		}

		@Override
		public boolean canUse() {
			Player dueno = this.guardia.obtenerDueno();
			if (dueno == null) {
				return false;
			}
			this.atacante = dueno.getLastHurtByMob();
			int i = dueno.getLastHurtByMobTimestamp();
			return i != this.timestamp && this.atacante != null && this.atacante.isAlive()
				&& !(this.atacante instanceof AldeanoGuardiaEntity) && !this.atacante.getUUID().equals(dueno.getUUID());
		}

		@Override
		public void start() {
			this.mob.setTarget(this.atacante);
			Player dueno = this.guardia.obtenerDueno();
			if (dueno != null) {
				this.timestamp = dueno.getLastHurtByMobTimestamp();
			}
			super.start();
		}
	}

	public static class AyudarDuenoGoal extends TargetGoal {
		private final AldeanoGuardiaEntity guardia;
		private LivingEntity objetivoDueno;
		private int timestamp;

		public AyudarDuenoGoal(AldeanoGuardiaEntity guardia) {
			super(guardia, false);
			this.guardia = guardia;
			this.setFlags(EnumSet.of(Flag.TARGET));
		}

		@Override
		public boolean canUse() {
			Player dueno = this.guardia.obtenerDueno();
			if (dueno == null) {
				return false;
			}
			this.objetivoDueno = dueno.getLastHurtMob();
			int i = dueno.getLastHurtMobTimestamp();
			return i != this.timestamp && this.objetivoDueno != null && this.objetivoDueno.isAlive()
				&& !(this.objetivoDueno instanceof AldeanoGuardiaEntity) && !this.objetivoDueno.getUUID().equals(dueno.getUUID());
		}

		@Override
		public void start() {
			this.mob.setTarget(this.objetivoDueno);
			Player dueno = this.guardia.obtenerDueno();
			if (dueno != null) {
				this.timestamp = dueno.getLastHurtMobTimestamp();
			}
			super.start();
		}
	}

	public static class RelevoCompaneroGoal extends TargetGoal {
		private final AldeanoGuardiaEntity guardia;
		private LivingEntity enemigoDeAliado;
		private int cooldownEscaneo;

		public RelevoCompaneroGoal(AldeanoGuardiaEntity guardia) {
			super(guardia, false);
			this.guardia = guardia;
			this.setFlags(EnumSet.of(Flag.TARGET));
		}

		@Override
		public boolean canUse() {
			if (this.guardia.getTarget() != null || --this.cooldownEscaneo > 0) {
				return false;
			}
			this.cooldownEscaneo = 10;
			AABB area = this.guardia.getBoundingBox().inflate(18.0D);
			List<AldeanoGuardiaEntity> aliados = this.guardia.level().getEntitiesOfClass(AldeanoGuardiaEntity.class, area);
			for (AldeanoGuardiaEntity aliado : aliados) {
				if (aliado == this.guardia || !aliado.isAlive()) {
					continue;
				}
				if (this.guardia.getDuenoUUID() != null && !this.guardia.getDuenoUUID().equals(aliado.getDuenoUUID())) {
					continue;
				}
				LivingEntity atacante = aliado.getLastHurtByMob();
				if (atacante != null && atacante.isAlive() && !(atacante instanceof AldeanoGuardiaEntity)
					&& !(atacante instanceof Player p && p.getUUID().equals(this.guardia.getDuenoUUID()))) {
					this.enemigoDeAliado = atacante;
					return true;
				}
			}
			return false;
		}

		@Override
		public void start() {
			this.mob.setTarget(this.enemigoDeAliado);
			super.start();
		}
	}

	public static class CazarAnimalesGoal extends TargetGoal {
		private final AldeanoGuardiaEntity guardia;
		private Animal presa;
		private int ticksBusqueda;

		public CazarAnimalesGoal(AldeanoGuardiaEntity guardia) {
			super(guardia, false);
			this.guardia = guardia;
			this.setFlags(EnumSet.of(Flag.TARGET));
		}

		@Override
		public boolean canUse() {
			if (this.guardia.estaQuieto() || this.guardia.estaEnPatrulla() || this.guardia.getModoTrabajo() != null) {
				return false;
			}
			if (this.guardia.getTarget() != null || --this.ticksBusqueda > 0) {
				return false;
			}
			this.ticksBusqueda = 25;
			if (!this.guardia.necesitaComida()) {
				return false;
			}
			AABB area = this.guardia.getBoundingBox().inflate(48.0D, 16.0D, 48.0D);
			List<Animal> animales = this.guardia.level().getEntitiesOfClass(Animal.class, area,
				a -> a.isAlive() && !a.isBaby());
			if (animales.isEmpty()) {
				return false;
			}
			animales.sort(Comparator.comparingDouble(this.guardia::distanceToSqr));
			this.presa = animales.get(0);
			return true;
		}

		@Override
		public void start() {
			this.mob.setTarget(this.presa);
			super.start();
		}
	}

	public static class TrabajarGoal extends Goal {
		private final AldeanoGuardiaEntity guardia;
		private BlockPos objetivoActual;
		private int ticksSinAvance;
		private int ticksEscaneo;
		private int ticksAccionBloque;
		private Direction direccionTunel;
		private final List<BlockPos> bloquesPilar = new ArrayList<>();
		private boolean desmontandoPilar;

		public TrabajarGoal(AldeanoGuardiaEntity guardia) {
			this.guardia = guardia;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			return !this.guardia.estaQuieto() && this.guardia.getModoTrabajo() != null && this.guardia.getTarget() == null;
		}

		@Override
		public boolean canContinueToUse() {
			return !this.guardia.estaQuieto() && this.guardia.getModoTrabajo() != null && this.guardia.getTarget() == null;
		}

		@Override
		public void start() {
			this.objetivoActual = null;
			this.ticksSinAvance = 0;
			this.ticksEscaneo = 0;
			this.ticksAccionBloque = 0;
			this.desmontandoPilar = false;
			Direction[] horizontales = new Direction[]{Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
			this.direccionTunel = horizontales[Math.abs(this.guardia.getNumeroGuardia()) % horizontales.length];
		}

		@Override
		public void stop() {
			liberarReserva(this.guardia.getUUID());
			this.objetivoActual = null;
			this.guardia.getNavigation().stop();
		}

		@Override
		public void tick() {
			String modo = this.guardia.getModoTrabajo();
			if (modo == null || !(this.guardia.level() instanceof ServerLevel serverLevel)) {
				return;
			}

			if (this.ticksAccionBloque > 0) {
				this.ticksAccionBloque--;
			}

			// 1. Si está desmontando su pilar al bajar, rompe cada bloque rápido (cada 3 ticks = 0.15s)
			if (this.desmontandoPilar) {
				this.ejecutarDesmontajePilarRapido(serverLevel);
				return;
			}

			// 2. Aspiradora prioritaria de ítems caídos cercanos (diamantes, menas, troncos)
			if (this.recogerItemsCercanosPrioritario(serverLevel)) {
				return;
			}

			// 3. Colocar antorcha si está minando en cueva totalmente oscura
			if (modo.startsWith("MINA_") && this.guardia.getBlockY() < 55) {
				this.colocarAntorchaSiOscuro(serverLevel);
			}

			// 4. Buscar veta o tronco en radio de 64 bloques (escaneo ligero cada 15 ticks)
			if (this.objetivoActual == null || !this.esBloqueValidoParaModo(serverLevel, this.objetivoActual, modo)) {
				liberarReserva(this.guardia.getUUID());
				this.objetivoActual = null;
				if (--this.ticksEscaneo <= 0) {
					this.ticksEscaneo = 15;
					this.objetivoActual = this.buscarBloqueObjetivo64(serverLevel, modo);
					if (this.objetivoActual != null) {
						BLOQUES_RESERVADOS.put(this.guardia.getUUID(), this.objetivoActual);
					}
				}
			}

			// 5. Si encontró un bloque objetivo real (sin Bedrock intermedio)
			if (this.objetivoActual != null) {
				this.trabajarHaciaObjetivo(serverLevel, this.objetivoActual, modo);
				return;
			}

			// 6. Si no hay vetas expuestas cerca en modo minería: explorar cueva o abrir túnel lateral 1x2 fluido
			if (modo.startsWith("MINA_")) {
				this.explorarCuevaOAbrirTunelFluido(serverLevel, modo);
			} else {
				// En modo TALA, avanzar en su dirección cardinal buscando árboles
				BlockPos adelante = this.guardia.blockPosition().relative(this.direccionTunel, 6);
				this.guardia.getNavigation().moveTo(adelante.getX() + 0.5D, adelante.getY(), adelante.getZ() + 0.5D, 1.15D);
			}
		}

		private boolean recogerItemsCercanosPrioritario(ServerLevel serverLevel) {
			AABB area = this.guardia.getBoundingBox().inflate(7.0D, 3.0D, 7.0D);
			List<ItemEntity> items = serverLevel.getEntitiesOfClass(ItemEntity.class, area, ItemEntity::isAlive);
			if (items.isEmpty()) {
				return false;
			}
			items.sort(Comparator.comparingDouble(this.guardia::distanceToSqr));
			ItemEntity masCercano = items.get(0);
			double distSq = this.guardia.distanceToSqr(masCercano);
			if (distSq <= 2.5D) {
				ItemStack stack = masCercano.getItem();
				ItemStack sobrante = this.guardia.guardarEnMochila(stack.copy());
				if (sobrante.isEmpty()) {
					masCercano.discard();
				} else {
					masCercano.setItem(sobrante);
				}
				return false;
			}
			this.guardia.getNavigation().moveTo(masCercano, 1.25D);
			return true;
		}

		private void colocarAntorchaSiOscuro(ServerLevel serverLevel) {
			BlockPos pies = this.guardia.blockPosition();
			if (serverLevel.getMaxLocalRawBrightness(pies) <= 1 && serverLevel.getBlockState(pies).isAir()
				&& serverLevel.getBlockState(pies.below()).isSolid()) {
				if (this.guardia.consumirItemDeMochila(Items.TORCH, 1)) {
					serverLevel.setBlock(pies, Blocks.TORCH.defaultBlockState(), 3);
					serverLevel.playSound(null, pies, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.7F, 1.1F);
				}
			}
		}

		private void trabajarHaciaObjetivo(ServerLevel serverLevel, BlockPos objetivo, String modo) {
			this.guardia.getLookControl().setLookAt(objetivo.getX() + 0.5D, objetivo.getY() + 0.5D, objetivo.getZ() + 0.5D);
			double distSq = this.guardia.distanceToSqr(objetivo.getX() + 0.5D, objetivo.getY() + 0.5D, objetivo.getZ() + 0.5D);
			int difY = objetivo.getY() - this.guardia.getBlockY();

			// Si el objetivo está alto (árbol o veta en techo), construir pilar rápido cada 3 ticks
			if (difY >= 2 && Math.abs(objetivo.getX() - this.guardia.getBlockX()) <= 2 && Math.abs(objetivo.getZ() - this.guardia.getBlockZ()) <= 2) {
				if (distSq <= 16.0D && this.tieneVisionDirecta(serverLevel, objetivo)) {
					this.romperBloqueConHerramienta(serverLevel, objetivo, modo);
					return;
				}
				this.subirPilarRapido(serverLevel);
				return;
			}

			// Si está dentro de alcance cercano (<= 3.8 bloques), comprobar línea de visión real (sin atravesar paredes)
			if (distSq <= 14.5D) {
				if (this.tieneVisionDirecta(serverLevel, objetivo)) {
					this.guardia.getNavigation().stop();
					this.romperBloqueConHerramienta(serverLevel, objetivo, modo);
					if (!this.bloquesPilar.isEmpty()) {
						this.desmontandoPilar = true;
					}
					return;
				} else {
					// Hay una pared en medio: abrir paso bloque a bloque hacia el mineral (nunca Bedrock)
					BlockPos bloqueo = this.obtenerPrimerBloqueEnLinea(serverLevel, objetivo);
					if (bloqueo != null) {
						if (serverLevel.getBlockState(bloqueo).is(Blocks.BEDROCK)) {
							// Si hay Bedrock bloqueando, descartar este mineral
							liberarReserva(this.guardia.getUUID());
							this.objetivoActual = null;
							return;
						}
						this.romperBloqueConHerramienta(serverLevel, bloqueo, modo);
						return;
					}
				}
			}

			// Caminar hacia el objetivo o abrir túnel directo si está enterrado
			this.guardia.getNavigation().moveTo(objetivo.getX() + 0.5D, objetivo.getY(), objetivo.getZ() + 0.5D, 1.2D);
			if (++this.ticksSinAvance >= 14) {
				this.ticksSinAvance = 0;
				this.abrirPasoHaciaCoordenada(serverLevel, objetivo, modo);
			}
		}

		private boolean tieneVisionDirecta(ServerLevel serverLevel, BlockPos objetivo) {
			Vec3 inicio = this.guardia.getEyePosition();
			Vec3 fin = Vec3.atCenterOf(objetivo);
			BlockHitResult hit = serverLevel.clip(new ClipContext(inicio, fin, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this.guardia));
			return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(objetivo);
		}

		private BlockPos obtenerPrimerBloqueEnLinea(ServerLevel serverLevel, BlockPos objetivo) {
			Vec3 inicio = this.guardia.getEyePosition();
			Vec3 fin = Vec3.atCenterOf(objetivo);
			BlockHitResult hit = serverLevel.clip(new ClipContext(inicio, fin, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this.guardia));
			if (hit.getType() == HitResult.Type.BLOCK && !hit.getBlockPos().equals(objetivo)) {
				return hit.getBlockPos();
			}
			return null;
		}

		private void subirPilarRapido(ServerLevel serverLevel) {
			if (this.ticksAccionBloque > 0) {
				return;
			}
			BlockPos pies = this.guardia.blockPosition();
			if (!serverLevel.getBlockState(pies.above(2)).isAir()) {
				this.romperBloqueConHerramienta(serverLevel, pies.above(2), "MINA_PIEDRA");
				return;
			}
			if (this.guardia.consumirMaterialConstruccion()) {
				this.ticksAccionBloque = 3; // Muy fluido: 1 bloque cada 0.15s
				this.guardia.setDeltaMovement(this.guardia.getDeltaMovement().x, 0.42D, this.guardia.getDeltaMovement().z);
				this.guardia.swing(InteractionHand.MAIN_HAND);
				serverLevel.setBlock(pies, Blocks.COBBLESTONE.defaultBlockState(), 3);
				serverLevel.playSound(null, pies, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 0.8F, 1.1F);
				if (!this.bloquesPilar.contains(pies)) {
					this.bloquesPilar.add(pies);
				}
			}
		}

		private void ejecutarDesmontajePilarRapido(ServerLevel serverLevel) {
			if (this.bloquesPilar.isEmpty()) {
				this.desmontandoPilar = false;
				return;
			}
			if (this.ticksAccionBloque > 0) {
				return;
			}
			BlockPos ultimo = this.bloquesPilar.get(this.bloquesPilar.size() - 1);
			BlockState estado = serverLevel.getBlockState(ultimo);
			if (estado.is(Blocks.COBBLESTONE) || estado.is(Blocks.DIRT)) {
				this.ticksAccionBloque = 3; // Desmontaje fluido cada 0.15s
				this.guardia.swing(InteractionHand.MAIN_HAND);
				serverLevel.destroyBlock(ultimo, false, this.guardia);
				this.guardia.guardarEnMochila(new ItemStack(Items.COBBLESTONE));
			}
			this.bloquesPilar.remove(this.bloquesPilar.size() - 1);
			if (this.bloquesPilar.isEmpty()) {
				this.desmontandoPilar = false;
			}
		}

		private void explorarCuevaOAbrirTunelFluido(ServerLevel serverLevel, String modo) {
			int capaIdeal = this.obtenerCapaIdeal(modo);
			BlockPos pies = this.guardia.blockPosition();

			// Si estamos muy arriba de la capa del mineral, bajar en escalera segura (sin lava ni caída libre)
			if (pies.getY() > capaIdeal + 4) {
				BlockPos frente = pies.relative(this.direccionTunel);
				BlockPos abajoFrente = frente.below();
				if (this.esPeligroso(serverLevel, abajoFrente) || this.esPeligroso(serverLevel, abajoFrente.below())) {
					this.direccionTunel = this.direccionTunel.getClockWise();
					return;
				}
				if (!serverLevel.getBlockState(frente.above()).isAir()) {
					this.romperBloqueConHerramienta(serverLevel, frente.above(), modo);
					return;
				}
				if (!serverLevel.getBlockState(frente).isAir()) {
					this.romperBloqueConHerramienta(serverLevel, frente, modo);
					return;
				}
				if (!serverLevel.getBlockState(abajoFrente).isAir()) {
					this.romperBloqueConHerramienta(serverLevel, abajoFrente, modo);
					return;
				}
				this.guardia.getNavigation().moveTo(abajoFrente.getX() + 0.5D, abajoFrente.getY(), abajoFrente.getZ() + 0.5D, 1.2D);
				return;
			}

			// Ya en capa ideal: si hay cueva abierta adelante con suelo firme, caminar por la cueva
			BlockPos frente = pies.relative(this.direccionTunel);
			if (serverLevel.getBlockState(frente).isAir() && serverLevel.getBlockState(frente.above()).isAir()) {
				if (this.esPeligroso(serverLevel, frente.below()) || this.esPeligroso(serverLevel, frente.below(2))) {
					// Poner puente rápido si hay hueco seguro o girar
					if (serverLevel.getBlockState(frente.below()).isAir() && !this.esPeligroso(serverLevel, frente.below(2))
						&& this.guardia.consumirMaterialConstruccion()) {
						serverLevel.setBlock(frente.below(), Blocks.COBBLESTONE.defaultBlockState(), 3);
						serverLevel.playSound(null, frente.below(), SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 0.7F, 1.1F);
					} else {
						this.direccionTunel = this.direccionTunel.getClockWise();
					}
					return;
				}
				this.guardia.getNavigation().moveTo(frente.getX() + 0.5D, frente.getY(), frente.getZ() + 0.5D, 1.2D);
				return;
			}

			// Si hay pared en frente, abrir túnel lateral 1x2 rápido y fluido
			if (this.esPeligroso(serverLevel, frente) || this.esPeligroso(serverLevel, frente.above())
				|| serverLevel.getBlockState(frente).is(Blocks.BEDROCK)) {
				this.direccionTunel = this.direccionTunel.getClockWise();
				return;
			}
			if (!serverLevel.getBlockState(frente.above()).isAir()) {
				this.romperBloqueConHerramienta(serverLevel, frente.above(), modo);
				return;
			}
			if (!serverLevel.getBlockState(frente).isAir()) {
				this.romperBloqueConHerramienta(serverLevel, frente, modo);
			}
		}

		private void abrirPasoHaciaCoordenada(ServerLevel serverLevel, BlockPos destino, String modo) {
			BlockPos pies = this.guardia.blockPosition();
			int dx = Integer.compare(destino.getX(), pies.getX());
			int dz = Integer.compare(destino.getZ(), pies.getZ());
			int dy = Integer.compare(destino.getY(), pies.getY());

			BlockPos paso = (dx != 0) ? pies.offset(dx, 0, 0) : (dz != 0 ? pies.offset(0, 0, dz) : pies.offset(0, dy, 0));
			if (this.esPeligroso(serverLevel, paso) || serverLevel.getBlockState(paso).is(Blocks.BEDROCK)) {
				return;
			}
			if (!serverLevel.getBlockState(paso.above()).isAir() && !serverLevel.getBlockState(paso.above()).is(Blocks.BEDROCK)) {
				this.romperBloqueConHerramienta(serverLevel, paso.above(), modo);
			} else if (!serverLevel.getBlockState(paso).isAir()) {
				this.romperBloqueConHerramienta(serverLevel, paso, modo);
			} else if (dy < 0 && !serverLevel.getBlockState(pies.below()).isAir() && !serverLevel.getBlockState(pies.below()).is(Blocks.BEDROCK)) {
				this.romperBloqueConHerramienta(serverLevel, pies.below(), modo);
			}
		}

		private boolean esPeligroso(ServerLevel serverLevel, BlockPos pos) {
			BlockState state = serverLevel.getBlockState(pos);
			return state.is(Blocks.LAVA) || state.is(Blocks.FIRE) || state.is(Blocks.MAGMA_BLOCK) || !state.getFluidState().isEmpty();
		}

		private void romperBloqueConHerramienta(ServerLevel serverLevel, BlockPos pos, String modo) {
			if (this.ticksAccionBloque > 0) {
				return;
			}
			BlockState estado = serverLevel.getBlockState(pos);
			if (estado.isAir() || estado.is(Blocks.BEDROCK)) {
				return;
			}

			// Velocidad ágil y fluida según nivel del guardia (3 a 5 ticks entre bloques)
			int delayBase = Math.max(3, 6 - (this.guardia.getNivel() / 6));
			this.ticksAccionBloque = delayBase;

			this.guardia.equiparHerramientaParaBloque(estado);
			this.guardia.swing(InteractionHand.MAIN_HAND);

			boolean eraObjetivoExacto = this.esBloqueValidoParaModo(serverLevel, pos, modo);
			List<ItemStack> drops = Block.getDrops(estado, serverLevel, pos, null, this.guardia, this.guardia.getMainHandItem());
			serverLevel.destroyBlock(pos, false, this.guardia);
			serverLevel.sendParticles(ParticleTypes.CRIT, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, 4, 0.2D, 0.2D, 0.2D, 0.05D);

			for (ItemStack drop : drops) {
				ItemStack sobrante = this.guardia.guardarEnMochila(drop);
				if (!sobrante.isEmpty()) {
					Block.popResource(serverLevel, pos, sobrante);
				}
			}

			if (eraObjetivoExacto) {
				int xp = GuardiaSistemas.calcularXpPorBloque(estado);
				this.guardia.ganarExperiencia(xp);
				this.guardia.registrarBloqueRecolectado(1);
			}
		}

		private int obtenerCapaIdeal(String modo) {
			return switch (modo) {
				case "MINA_DIAMANTE", "MINA_REDSTONE" -> -54;
				case "MINA_ORO" -> -16;
				case "MINA_LAPIS" -> 0;
				case "MINA_HIERRO" -> 16;
				case "MINA_COBRE" -> 48;
				case "MINA_CARBON", "MINA_ESMERALDA" -> 90;
				default -> this.guardia.getBlockY();
			};
		}

		private BlockPos buscarBloqueObjetivo64(ServerLevel serverLevel, String modo) {
			BlockPos centro = this.guardia.blockPosition();
			int minY = Math.max(serverLevel.getMinY() + 1, centro.getY() - 64);
			int maxY = Math.min(serverLevel.getMaxY() - 1, centro.getY() + 64);

			// 1. Búsqueda fina cercana (radio 16)
			BlockPos cercano = this.escanearRango(serverLevel, centro, 16, minY, maxY, 1, modo);
			if (cercano != null) {
				return cercano;
			}

			// 2. Búsqueda media (radio 36, paso 2 para 0 lag)
			BlockPos medio = this.escanearRango(serverLevel, centro, 36, minY, maxY, 2, modo);
			if (medio != null) {
				return medio;
			}

			// 3. Búsqueda lejana completa hasta 64 bloques en todas las direcciones (paso 3)
			return this.escanearRango(serverLevel, centro, 64, minY, maxY, 3, modo);
		}

		private BlockPos escanearRango(ServerLevel serverLevel, BlockPos centro, int radioXZ, int minY, int maxY, int paso, String modo) {
			BlockPos mejor = null;
			double mejorDistSq = Double.MAX_VALUE;
			BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

			for (int dx = -radioXZ; dx <= radioXZ; dx += paso) {
				for (int dz = -radioXZ; dz <= radioXZ; dz += paso) {
					for (int y = minY; y <= maxY; y += paso) {
						cursor.set(centro.getX() + dx, y, centro.getZ() + dz);
						if (estaReservadoPorOtro(this.guardia.getUUID(), cursor)) {
							continue;
						}
						if (this.esBloqueValidoParaModo(serverLevel, cursor, modo)) {
							double dSq = cursor.distSqr(centro);
							if (dSq < mejorDistSq) {
								mejorDistSq = dSq;
								mejor = cursor.immutable();
							}
						}
					}
				}
			}
			return mejor;
		}

		private boolean esBloqueValidoParaModo(ServerLevel serverLevel, BlockPos pos, String modo) {
			BlockState state = serverLevel.getBlockState(pos);
			if (state.isAir() || state.is(Blocks.BEDROCK)) {
				return false;
			}
			return switch (modo) {
				case "TALA_MADERA" -> state.is(BlockTags.LOGS);
				case "MINA_DIAMANTE" -> state.is(Blocks.DIAMOND_ORE) || state.is(Blocks.DEEPSLATE_DIAMOND_ORE);
				case "MINA_HIERRO" -> state.is(Blocks.IRON_ORE) || state.is(Blocks.DEEPSLATE_IRON_ORE);
				case "MINA_ORO" -> state.is(Blocks.GOLD_ORE) || state.is(Blocks.DEEPSLATE_GOLD_ORE) || state.is(Blocks.NETHER_GOLD_ORE);
				case "MINA_CARBON" -> state.is(Blocks.COAL_ORE) || state.is(Blocks.DEEPSLATE_COAL_ORE);
				case "MINA_COBRE" -> state.is(Blocks.COPPER_ORE) || state.is(Blocks.DEEPSLATE_COPPER_ORE);
				case "MINA_REDSTONE" -> state.is(Blocks.REDSTONE_ORE) || state.is(Blocks.DEEPSLATE_REDSTONE_ORE);
				case "MINA_LAPIS" -> state.is(Blocks.LAPIS_ORE) || state.is(Blocks.DEEPSLATE_LAPIS_ORE);
				case "MINA_ESMERALDA" -> state.is(Blocks.EMERALD_ORE) || state.is(Blocks.DEEPSLATE_EMERALD_ORE);
				case "MINA_CUARZO" -> state.is(Blocks.NETHER_QUARTZ_ORE);
				case "MINA_ESCOMBROS" -> state.is(Blocks.ANCIENT_DEBRIS);
				case "MINA_OBSIDIANA" -> state.is(Blocks.OBSIDIAN) || state.is(Blocks.CRYING_OBSIDIAN);
				case "MINA_PIEDRA" -> state.is(Blocks.STONE) || state.is(Blocks.COBBLESTONE) || state.is(Blocks.DEEPSLATE) || state.is(Blocks.ANDESITE) || state.is(Blocks.DIORITE) || state.is(Blocks.GRANITE);
				case "MINA_TIERRA" -> state.is(Blocks.DIRT) || state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.SAND) || state.is(Blocks.GRAVEL);
				default -> false;
			};
		}
	}
}
