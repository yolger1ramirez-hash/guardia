package com.yolger.guardia.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;

public class GuardiaMetas {

	public static class SeguirDuenoGoal extends Goal {
		private final AldeanoGuardiaEntity guardia;
		private int recalcTicks = 0;

		public SeguirDuenoGoal(AldeanoGuardiaEntity guardia) {
			this.guardia = guardia;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			if (this.guardia.estaQuieto() || this.guardia.estaEnPatrulla() || this.guardia.getModoTrabajo() != null) {
				return false;
			}
			Player p = this.guardia.obtenerDueno();
			if (p == null || !p.isAlive() || p.level() != this.guardia.level()) return false;
			return this.guardia.distanceToSqr(p) > 20.0D;
		}

		@Override
		public boolean canContinueToUse() {
			if (this.guardia.estaQuieto() || this.guardia.estaEnPatrulla() || this.guardia.getModoTrabajo() != null) {
				return false;
			}
			Player p = this.guardia.obtenerDueno();
			if (p == null || !p.isAlive() || p.level() != this.guardia.level()) return false;
			return this.guardia.distanceToSqr(p) > 9.0D;
		}

		@Override
		public void tick() {
			Player p = this.guardia.obtenerDueno();
			if (p == null) return;
			this.guardia.getLookControl().setLookAt(p, 30.0F, 30.0F);
			if (--this.recalcTicks <= 0) {
				this.recalcTicks = 6;
				double distSq = this.guardia.distanceToSqr(p);
				if (distSq > 900.0D) {
					this.guardia.teletransportarCercaDe(p);
				} else {
					this.guardia.getNavigation().moveTo(p, 1.25D);
				}
			}
		}
	}

	public static class PatrullarZonaGoal extends Goal {
		private final AldeanoGuardiaEntity guardia;
		private int anguloGrados = 0;
		private int ticksEspera = 0;

		public PatrullarZonaGoal(AldeanoGuardiaEntity guardia) {
			this.guardia = guardia;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			if (!this.guardia.estaEnPatrulla() || this.guardia.getTarget() != null) return false;
			Player dueno = this.guardia.obtenerDueno();
			return dueno != null && dueno.isAlive() && dueno.level() == this.guardia.level();
		}

		@Override
		public boolean canContinueToUse() {
			return this.guardia.estaEnPatrulla() && this.guardia.getTarget() == null;
		}

		@Override
		public void start() {
			this.anguloGrados = (this.guardia.getNumeroGuardia() * 72) % 360;
		}

		@Override
		public void tick() {
			Player dueno = this.guardia.obtenerDueno();
			if (dueno == null) return;
			if (--this.ticksEspera > 0) return;

			double rad = Math.toRadians(this.anguloGrados);
			double destinoX = dueno.getX() + Math.cos(rad) * 7.0D;
			double destinoZ = dueno.getZ() + Math.sin(rad) * 7.0D;
			this.guardia.getNavigation().moveTo(destinoX, dueno.getY(), destinoZ, 1.05D);

			if (this.guardia.distanceToSqr(destinoX, dueno.getY(), destinoZ) < 4.5D) {
				this.anguloGrados = (this.anguloGrados + 45) % 360;
				this.ticksEspera = 15;
			}
		}
	}

	public static class RelevoCompaneroGoal extends Goal {
		private final AldeanoGuardiaEntity guardia;
		private int checkTicks = 0;

		public RelevoCompaneroGoal(AldeanoGuardiaEntity guardia) {
			this.guardia = guardia;
		}

		@Override
		public boolean canUse() {
			if (this.guardia.getTarget() != null) return false;
			return ++this.checkTicks % 10 == 0;
		}

		@Override
		public void start() {
			AABB area = this.guardia.getBoundingBox().inflate(18.0D);
			List<AldeanoGuardiaEntity> aliados = this.guardia.level().getEntitiesOfClass(
				AldeanoGuardiaEntity.class,
				area,
				a -> a != this.guardia && a.isAlive() && this.guardia.esAliado(a)
			);
			for (AldeanoGuardiaEntity aliado : aliados) {
				LivingEntity atacante = aliado.getLastHurtByMob();
				if (atacante != null && atacante.isAlive() && !this.guardia.esAliado(atacante)) {
					this.guardia.setTarget(atacante);
					break;
				}
			}
		}
	}

	public static class ComerPanTacticoGoal extends Goal {
		private final AldeanoGuardiaEntity guardia;
		private int cooldown = 0;

		public ComerPanTacticoGoal(AldeanoGuardiaEntity guardia) {
			this.guardia = guardia;
		}

		@Override
		public boolean canUse() {
			if (this.cooldown > 0) {
				this.cooldown--;
				return false;
			}
			return this.guardia.necesitaComida();
		}

		@Override
		public void start() {
			if (this.guardia.consumirItemDeMochila(Items.BREAD, 1)) {
				this.guardia.heal(6.0F);
				this.guardia.level().playSound(null, this.guardia.blockPosition(), SoundEvents.GENERIC_EAT.value(), SoundSource.NEUTRAL, 0.9F, 1.0F);
				this.cooldown = 30;
			}
		}
	}

	public static class TrabajarGoal extends Goal {
		private final AldeanoGuardiaEntity guardia;
		private BlockPos mineralMeta = null;
		private int ticksPicado = 0;
		private int ticksAntorcha = 0;
		private int ticksAtascado = 0;
		private int ticksEscaneo = 0;
		private Vec3 ultimaPos = Vec3.ZERO;
		private Direction direccionTunel = Direction.NORTH;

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
			this.direccionTunel = this.guardia.getDirection();
			if (this.direccionTunel.getAxis().isVertical()) {
				this.direccionTunel = Direction.NORTH;
			}
			this.mineralMeta = null;
			this.ticksPicado = 0;
			this.ticksAtascado = 0;
			this.ticksEscaneo = 0;
			this.ultimaPos = this.guardia.position();
		}

		@Override
		public void tick() {
			if (!(this.guardia.level() instanceof ServerLevel serverLevel)) return;
			String modo = this.guardia.getModoTrabajo();
			if (modo == null) return;

			recogerDropsCercanos(serverLevel);

			if (++this.ticksAntorcha >= 25) {
				this.ticksAntorcha = 0;
				BlockPos pies = this.guardia.blockPosition();
				if (serverLevel.getMaxLocalRawBrightness(pies) <= 2 && serverLevel.getBlockState(pies).isAir()) {
					if (this.guardia.consumirItemDeMochila(Items.TORCH, 1)) {
						serverLevel.setBlock(pies, Blocks.TORCH.defaultBlockState(), 3);
					}
				}
			}

			if (this.mineralMeta != null && !esBloqueValidoParaModo(serverLevel, this.mineralMeta, modo)) {
				this.mineralMeta = null;
			}

			if (this.mineralMeta == null && --this.ticksEscaneo <= 0) {
				this.ticksEscaneo = 12;
				this.mineralMeta = buscarBloqueObjetivo(serverLevel, modo);
			}

			if (this.mineralMeta == null) {
				if ("MINAR".equals(modo)) {
					avanzarTunelEnDireccion(serverLevel, this.direccionTunel, true);
				}
				return;
			}

			if (this.guardia.position().distanceToSqr(this.ultimaPos) < 0.03D) {
				this.ticksAtascado++;
			} else {
				this.ticksAtascado = 0;
				this.ultimaPos = this.guardia.position();
			}

			double distSq = this.guardia.distanceToSqr(
				this.mineralMeta.getX() + 0.5D,
				this.mineralMeta.getY() + 0.5D,
				this.mineralMeta.getZ() + 0.5D
			);

			if (distSq <= 14.0D) {
				BlockPos bloqueIntermedio = buscarBloqueEnMedio(serverLevel, this.mineralMeta);
				if (bloqueIntermedio != null) {
					picarBloqueConAnimacion(serverLevel, bloqueIntermedio, false);
				} else {
					picarBloqueConAnimacion(serverLevel, this.mineralMeta, true);
				}
				return;
			}

			if (this.ticksAtascado < 6) {
				this.guardia.getNavigation().moveTo(
					this.mineralMeta.getX() + 0.5D,
					this.mineralMeta.getY(),
					this.mineralMeta.getZ() + 0.5D,
					1.22D
				);
			}

			if (this.ticksAtascado >= 6 || this.guardia.getNavigation().isDone()) {
				abrirCaminoHacia(serverLevel, this.mineralMeta);
			}
		}

		private BlockPos buscarBloqueEnMedio(ServerLevel level, BlockPos destino) {
			BlockPos pies = this.guardia.blockPosition();
			BlockPos ojos = pies.above();
			int dx = Integer.compare(destino.getX(), pies.getX());
			int dy = Integer.compare(destino.getY(), pies.getY());
			int dz = Integer.compare(destino.getZ(), pies.getZ());

			if (dy < 0) {
				BlockPos abajo = pies.below();
				if (!abajo.equals(destino) && esRompible(level, abajo)) return abajo;
			}

			BlockPos pasoOjos = ojos.offset(dx, Integer.compare(destino.getY(), ojos.getY()), dz);
			if (!pasoOjos.equals(destino) && esRompible(level, pasoOjos)) return pasoOjos;

			BlockPos pasoPies = pies.offset(dx, 0, dz);
			if (!pasoPies.equals(destino) && esRompible(level, pasoPies)) return pasoPies;

			return null;
		}

		private void abrirCaminoHacia(ServerLevel level, BlockPos destino) {
			BlockPos pies = this.guardia.blockPosition();
			int dx = destino.getX() - pies.getX();
			int dy = destino.getY() - pies.getY();
			int dz = destino.getZ() - pies.getZ();

			Direction dir;
			if (Math.abs(dx) >= Math.abs(dz)) {
				dir = dx >= 0 ? Direction.EAST : Direction.WEST;
			} else {
				dir = dz >= 0 ? Direction.SOUTH : Direction.NORTH;
			}

			if (dy < -1) {
				BlockPos adelante = pies.relative(dir);
				if (esRompible(level, adelante.above())) {
					picarBloqueConAnimacion(level, adelante.above(), false);
					return;
				}
				if (esRompible(level, adelante)) {
					picarBloqueConAnimacion(level, adelante, false);
					return;
				}
				BlockPos escalonAbajo = adelante.below();
				if (esRompible(level, escalonAbajo)) {
					picarBloqueConAnimacion(level, escalonAbajo, false);
					return;
				}
				BlockPos bajoPies = pies.below();
				if (esRompible(level, bajoPies)) {
					picarBloqueConAnimacion(level, bajoPies, false);
					return;
				}
			}

			if (dy > 1) {
				BlockPos techo = pies.above(2);
				if (esRompible(level, techo)) {
					picarBloqueConAnimacion(level, techo, false);
					return;
				}
				BlockPos escalonArriba = pies.relative(dir).above(2);
				if (esRompible(level, escalonArriba)) {
					picarBloqueConAnimacion(level, escalonArriba, false);
					return;
				}
			}

			avanzarTunelEnDireccion(level, dir, false);
		}

		private void avanzarTunelEnDireccion(ServerLevel level, Direction dir, boolean bajarSiSuperficie) {
			BlockPos pies = this.guardia.blockPosition();
			BlockPos frentePies = pies.relative(dir);
			BlockPos frenteCabeza = frentePies.above();
			BlockPos sueloFrente = frentePies.below();

			if (bajarSiSuperficie && level.canSeeSky(pies) && esRompible(level, sueloFrente)) {
				if (esRompible(level, frenteCabeza)) {
					picarBloqueConAnimacion(level, frenteCabeza, false);
					return;
				}
				if (esRompible(level, frentePies)) {
					picarBloqueConAnimacion(level, frentePies, false);
					return;
				}
				picarBloqueConAnimacion(level, sueloFrente, false);
				return;
			}

			if (level.getBlockState(sueloFrente).isAir() || !level.getFluidState(sueloFrente).isEmpty()) {
				if (this.guardia.consumirMaterialConstruccion()) {
					level.setBlock(sueloFrente, Blocks.COBBLESTONE.defaultBlockState(), 3);
				} else if (!level.getFluidState(sueloFrente).isEmpty()) {
					this.direccionTunel = this.direccionTunel.getClockWise();
					return;
				}
			}

			if (esRompible(level, frenteCabeza)) {
				picarBloqueConAnimacion(level, frenteCabeza, false);
				return;
			}
			if (esRompible(level, frentePies)) {
				picarBloqueConAnimacion(level, frentePies, false);
				return;
			}

			if (level.getBlockState(frenteCabeza).is(Blocks.BEDROCK) || level.getBlockState(frentePies).is(Blocks.BEDROCK)) {
				this.direccionTunel = this.direccionTunel.getClockWise();
				this.mineralMeta = null;
				return;
			}

			this.guardia.getNavigation().moveTo(frentePies.getX() + 0.5D, frentePies.getY(), frentePies.getZ() + 0.5D, 1.22D);
			this.ticksAtascado = 0;
		}

		private boolean esRompible(Level level, BlockPos pos) {
			BlockState st = level.getBlockState(pos);
			return !st.isAir() && !st.is(Blocks.BEDROCK) && st.getFluidState().isEmpty() && st.getDestroySpeed(level, pos) >= 0;
		}

		private void picarBloqueConAnimacion(ServerLevel serverLevel, BlockPos pos, boolean esMetaFinal) {
			BlockState estado = serverLevel.getBlockState(pos);
			if (!esRompible(serverLevel, pos)) {
				if (esMetaFinal) this.mineralMeta = null;
				return;
			}

			this.guardia.getLookControl().setLookAt(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, 30.0F, 30.0F);

			int delayBase = Math.max(3, 5 - (this.guardia.getNivel() / 8));
			if (++this.ticksPicado >= delayBase) {
				this.ticksPicado = 0;
				this.ticksAtascado = 0;
				this.guardia.swing(InteractionHand.MAIN_HAND);
				this.guardia.equiparHerramientaParaBloque(estado);

				List<ItemStack> drops = net.minecraft.world.level.block.Block.getDrops(
					estado,
					serverLevel,
					pos,
					serverLevel.getBlockEntity(pos),
					this.guardia,
					this.guardia.getMainHandItem()
				);

				serverLevel.destroyBlock(pos, false, this.guardia);
				for (ItemStack drop : drops) {
					ItemStack sobrante = this.guardia.guardarEnMochila(drop);
					if (!sobrante.isEmpty()) {
						this.guardia.spawnAtLocation(serverLevel, sobrante);
					}
				}

				if (esMetaFinal || esBloqueValidoParaModo(serverLevel, pos, this.guardia.getModoTrabajo())) {
					int xp = GuardiaSistemas.calcularXpPorBloque(estado);
					this.guardia.ganarExperiencia(xp);
					this.guardia.registrarBloqueRecolectado(1);
					if (esMetaFinal) this.mineralMeta = null;
				}
			}
		}

		private void recogerDropsCercanos(ServerLevel level) {
			AABB caja = this.guardia.getBoundingBox().inflate(4.5D);
			List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class, caja, ItemEntity::isAlive);
			for (ItemEntity itemEntity : items) {
				ItemStack stack = itemEntity.getItem();
				if (stack.isEmpty()) continue;
				ItemStack sobrante = this.guardia.guardarEnMochila(stack.copy());
				if (sobrante.isEmpty()) {
					itemEntity.discard();
				} else {
					itemEntity.setItem(sobrante);
				}
			}
		}

		private BlockPos buscarBloqueObjetivo(ServerLevel level, String modo) {
			BlockPos centro = this.guardia.blockPosition();
			int radio = "TALAR".equals(modo) ? 20 : ("PIEDRA".equals(this.guardia.getFiltroRecurso()) ? 10 : 22);
			BlockPos mejor = null;
			double mejorDist = Double.MAX_VALUE;

			for (int dx = -radio; dx <= radio; dx++) {
				for (int dy = -12; dy <= 8; dy++) {
					for (int dz = -radio; dz <= radio; dz++) {
						BlockPos pos = centro.offset(dx, dy, dz);
						if (!esBloqueValidoParaModo(level, pos, modo)) continue;
						double d = pos.distSqr(centro);
						if (d < mejorDist) {
							mejorDist = d;
							mejor = pos;
						}
					}
				}
			}
			return mejor;
		}

		private boolean esBloqueValidoParaModo(Level level, BlockPos pos, String modo) {
			BlockState st = level.getBlockState(pos);
			if (st.isAir() || st.is(Blocks.BEDROCK)) return false;
			if ("TALAR".equals(modo)) {
				return st.is(BlockTags.LOGS);
			}
			if ("MINAR".equals(modo)) {
				String filtro = this.guardia.getFiltroRecurso();
				if ("PIEDRA".equals(filtro)) {
					return st.is(Blocks.STONE) || st.is(Blocks.DEEPSLATE) || st.is(Blocks.COBBLESTONE)
						|| st.is(Blocks.ANDESITE) || st.is(Blocks.GRANITE) || st.is(Blocks.DIORITE) || st.is(Blocks.TUFF);
				}
				if ("DIAMANTE".equals(filtro)) {
					return st.is(Blocks.DIAMOND_ORE) || st.is(Blocks.DEEPSLATE_DIAMOND_ORE);
				}
				if ("HIERRO".equals(filtro)) {
					return st.is(Blocks.IRON_ORE) || st.is(Blocks.DEEPSLATE_IRON_ORE);
				}
				if ("ORO".equals(filtro)) {
					return st.is(Blocks.GOLD_ORE) || st.is(Blocks.DEEPSLATE_GOLD_ORE);
				}
				if ("CARBON".equals(filtro)) {
					return st.is(Blocks.COAL_ORE) || st.is(Blocks.DEEPSLATE_COAL_ORE);
				}
				return st.is(Blocks.DIAMOND_ORE) || st.is(Blocks.DEEPSLATE_DIAMOND_ORE)
					|| st.is(Blocks.IRON_ORE) || st.is(Blocks.DEEPSLATE_IRON_ORE)
					|| st.is(Blocks.GOLD_ORE) || st.is(Blocks.DEEPSLATE_GOLD_ORE)
					|| st.is(Blocks.COAL_ORE) || st.is(Blocks.DEEPSLATE_COAL_ORE)
					|| st.is(Blocks.EMERALD_ORE) || st.is(Blocks.DEEPSLATE_EMERALD_ORE)
					|| st.is(Blocks.REDSTONE_ORE) || st.is(Blocks.DEEPSLATE_REDSTONE_ORE)
					|| st.is(Blocks.LAPIS_ORE) || st.is(Blocks.DEEPSLATE_LAPIS_ORE);
			}
			return false;
		}
	}
}
