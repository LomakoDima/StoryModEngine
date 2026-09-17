package com.dimalab.storymodengine.common.entity.ai;

import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

public final class NpcDestroyBlockGoal extends Goal {

    private static final double REACH = 4.5D;
    private static final int HIT_SOUND_INTERVAL_TICKS = 4;

    private final NpcEntity npc;
    private boolean breaking;
    private int breakTicks;

    public NpcDestroyBlockGoal(NpcEntity npc) {
        this.npc = npc;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return npc.destroyBlockTarget() != null;
    }

    @Override
    public boolean canContinueToUse() {
        return npc.destroyBlockTarget() != null;
    }

    @Override
    public void stop() {
        abort();
        npc.getNavigation().stop();
    }

    @Override
    public void tick() {
        BlockPos pos = npc.destroyBlockTarget();
        if (pos == null) {
            return;
        }
        Vec3 center = Vec3.atCenterOf(pos);
        if (npc.distanceToSqr(center) > REACH * REACH) {
            breaking = false;
            npc.setBreakingBlockAnim(false);
            npc.getNavigation().moveTo(center.x, center.y, center.z, 1.0D);
            return;
        }
        npc.getNavigation().stop();
        npc.getLookControl().setLookAt(center.x, center.y, center.z);

        ServerLevel level = (ServerLevel) npc.level();
        ServerPlayer fake = npc.fakePlayer();
        Direction face = Direction.getNearest(npc.getX() - center.x, npc.getEyeY() - center.y, npc.getZ() - center.z);

        if (!breaking) {
            BlockState state = level.getBlockState(pos);
            if (state.getDestroyProgress(fake, level, pos) <= 0.0F) {
                EngineLog.channel("Npc").warn("npc_break_block: block at {} can't be broken by anything", pos);
                finish();
                return;
            }
            if (npc.destroyBlockRequireTool() && !fake.hasCorrectToolForDrops(state)) {
                EngineLog.channel("Npc").warn("npc_break_block: wrong tool for block at {} and requireCorrectTool is true", pos);
                finish();
                return;
            }
            fake.gameMode.handleBlockBreakAction(pos, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, face, level.getMaxBuildHeight(), 0);
            breaking = true;
            breakTicks = 0;
            npc.setBreakingBlockAnim(true);
            return;
        }

        breakTicks++;
        fake.swing(InteractionHand.MAIN_HAND);
        if (breakTicks % HIT_SOUND_INTERVAL_TICKS == 0) {
            SoundType soundType = level.getBlockState(pos).getSoundType();
            level.playSound(null, pos, soundType.getHitSound(), SoundSource.BLOCKS, soundType.getVolume() * 0.5F, soundType.getPitch() * 0.8F);
        }
        fake.gameMode.tick();
        BlockState current = level.getBlockState(pos);
        if (current.isAir()) {
            breaking = false;
            finish();
            return;
        }
        float progress = current.getDestroyProgress(fake, level, pos) * breakTicks;
        if (progress >= 1.0F) {
            fake.gameMode.handleBlockBreakAction(pos, ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK, face, level.getMaxBuildHeight(), 0);
            breaking = false;
            finish();
        }
    }

    private void abort() {
        if (!breaking) {
            return;
        }
        BlockPos pos = npc.destroyBlockTarget();
        if (pos != null) {
            ServerLevel level = (ServerLevel) npc.level();
            npc.fakePlayer().gameMode.handleBlockBreakAction(pos, ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK, Direction.UP, level.getMaxBuildHeight(), 0);
        }
        breaking = false;
        finish();
    }

    private void finish() {
        npc.setBreakingBlockAnim(false);
        npc.setDestroyBlockTarget(null);
    }
}
