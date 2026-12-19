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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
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
		private BlockPos objetivoActual = null;
		private int ticksPicado = 0;
		private int ticksAntorcha = 0;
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
			Direction[] horizontales = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
			this.direccionTunel = horizontales[Math.abs(this.guardia.getNumeroGuardia()) % horizontales.length];
			this.objetivoActual = null;
			this.ticksPicado = 0;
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

			if (this.objetivoActual == null || !esBloqueValidoParaModo(serverLevel, this.objetivoActual, modo)) {
				this.objetivoActual = buscarBloqueObjetivo(serverLevel, modo);
				this.ticksPicado = 0;
			}

			if (this.objetivoActual == null) {
				if ("MINAR".equals(modo)) {
					avanzarTunelSeguro(serverLevel);
				}
				return;
			}

			double distSq = this.guardia.distanceToSqr(
				this.objetivoActual.getX() + 0.5D,
				this.objetivoActual.getY() + 0.5D,
				this.objetivoActual.getZ() + 0.5D
			);

			if (distSq > 12.25D) {
				this.guardia.getNavigation().moveTo(
					this.objetivoActual.getX() + 0.5D,
					this.objetivoActual.getY(),
					this.objetivoActual.getZ() + 0.5D,
					1.18D
				);
				return;
			}

			BlockPos bloqueAQuitar = obtenerBloqueEnLineaDeVision(serverLevel, this.objetivoActual);
			if (bloqueAQuitar == null) {
				this.objetivoActual = null;
				return;
			}

			BlockState estado = serverLevel.getBlockState(bloqueAQuitar);
			if (estado.isAir() || estado.is(Blocks.BEDROCK) || estado.getDestroySpeed(serverLevel, bloqueAQuitar) < 0) {
				this.objetivoActual = null;
				return;
			}

			this.guardia.getLookControl().setLookAt(
				bloqueAQuitar.getX() + 0.5D,
				bloqueAQuitar.getY() + 0.5D,
				bloqueAQuitar.getZ() + 0.5D,
				30.0F,
				30.0F
			);

			int delayBase = Math.max(3, 5 - (this.guardia.getNivel() / 8));
			if (++this.ticksPicado >= delayBase) {
				this.ticksPicado = 0;
				this.guardia.swing(InteractionHand.MAIN_HAND);
				this.guardia.equiparHerramientaParaBloque(estado);

				List<ItemStack> drops = net.minecraft.world.level.block.Block.getDrops(
					estado,
					serverLevel,
					bloqueAQuitar,
					serverLevel.getBlockEntity(bloqueAQuitar),
					this.guardia,
					this.guardia.getMainHandItem()
				);

				serverLevel.destroyBlock(bloqueAQuitar, false, this.guardia);
				for (ItemStack drop : drops) {
					ItemStack sobrante = this.guardia.guardarEnMochila(drop);
					if (!sobrante.isEmpty()) {
						this.guardia.spawnAtLocation(serverLevel, sobrante);
					}
				}

				if (bloqueAQuitar.equals(this.objetivoActual)) {
					int xp = GuardiaSistemas.calcularXpPorBloque(estado);
					this.guardia.ganarExperiencia(xp);
					this.guardia.registrarBloqueRecolectado(1);
					this.objetivoActual = null;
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

		private BlockPos obtenerBloqueEnLineaDeVision(Level level, BlockPos destino) {
			Vec3 ojos = this.guardia.getEyePosition();
			Vec3 centro = new Vec3(destino.getX() + 0.5D, destino.getY() + 0.5D, destino.getZ() + 0.5D);
			BlockHitResult hit = level.clip(new ClipContext(ojos, centro, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this.guardia));
			if (hit.getType() == HitResult.Type.BLOCK) {
				BlockPos golpeado = hit.getBlockPos();
				if (!golpeado.equals(destino)) {
					BlockState st = level.getBlockState(golpeado);
					if (st.is(Blocks.BEDROCK) || st.getDestroySpeed(level, golpeado) < 0) {
						return null;
					}
					return golpeado;
				}
			}
			return destino;
		}

		private void avanzarTunelSeguro(ServerLevel level) {
			BlockPos frentePies = this.guardia.blockPosition().relative(this.direccionTunel);
			BlockPos frenteCabeza = frentePies.above();
			BlockPos sueloFrente = frentePies.below();

			if (level.getBlockState(sueloFrente).isAir() || !level.getFluidState(sueloFrente).isEmpty()) {
				if (this.guardia.consumirMaterialConstruccion()) {
					level.setBlock(sueloFrente, Blocks.COBBLESTONE.defaultBlockState(), 3);
				} else {
					this.direccionTunel = this.direccionTunel.getClockWise();
					return;
				}
			}

			if (!level.getBlockState(frenteCabeza).isAir()) {
				this.objetivoActual = frenteCabeza;
				return;
			}
			if (!level.getBlockState(frentePies).isAir()) {
				this.objetivoActual = frentePies;
				return;
			}
			this.guardia.getNavigation().moveTo(frentePies.getX() + 0.5D, frentePies.getY(), frentePies.getZ() + 0.5D, 1.15D);
		}

		private BlockPos buscarBloqueObjetivo(ServerLevel level, String modo) {
			BlockPos centro = this.guardia.blockPosition();
			int radio = "TALAR".equals(modo) ? 24 : 20;
			BlockPos mejor = null;
			double mejorDist = Double.MAX_VALUE;

			for (int dx = -radio; dx <= radio; dx += 2) {
				for (int dy = -8; dy <= 10; dy++) {
					for (int dz = -radio; dz <= radio; dz += 2) {
						BlockPos pos = centro.offset(dx, dy, dz);
						if (!esBloqueValidoParaModo(level, pos, modo)) continue;
						if (obtenerBloqueEnLineaDeVision(level, pos) == null) continue;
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
