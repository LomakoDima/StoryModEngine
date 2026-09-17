package com.dimalab.storymodengine.common.entity.ai;

import com.dimalab.storymodengine.common.entity.npc.ItemClaims;
import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

public final class NpcCollectItemsGoal extends Goal {

    private static final int REPATH_INTERVAL_TICKS = 20;

    private final NpcEntity npc;
    private int repathCooldown;
    private UUID claimedItem;

    public NpcCollectItemsGoal(NpcEntity npc) {
        this.npc = npc;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        return npc.collectFilter() != null;
    }

    @Override
    public boolean canContinueToUse() {
        return npc.collectFilter() != null;
    }

    @Override
    public void stop() {
        releaseClaim();
        npc.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (repathCooldown-- > 0) {
            return;
        }
        repathCooldown = REPATH_INTERVAL_TICKS;

        ServerLevel level = (ServerLevel) npc.level();
        ItemEntity target = currentClaimedItem(level);
        if (target == null) {
            target = claimNearest(level);
        }
        if (target != null) {
            npc.getNavigation().moveTo(target, 1.0D);
        }
    }

    private ItemEntity currentClaimedItem(ServerLevel level) {
        if (claimedItem == null) {
            return null;
        }
        Entity entity = level.getEntity(claimedItem);
        if (entity instanceof ItemEntity item && item.isAlive() && !item.getItem().isEmpty()) {
            return item;
        }
        releaseClaim();
        return null;
    }

    private ItemEntity claimNearest(ServerLevel level) {
        String filterId = npc.collectFilter();
        Item wanted = null;
        if (filterId != null && !filterId.isEmpty()) {
            wanted = ForgeRegistries.ITEMS.getValue(parseId(filterId));
            if (wanted == null) {
                return null;
            }
        }
        Item finalWanted = wanted;
        AABB box = npc.getBoundingBox().inflate(npc.collectRadius());
        List<ItemEntity> candidates = level.getEntitiesOfClass(ItemEntity.class, box,
                e -> e.isAlive() && !e.getItem().isEmpty() && (finalWanted == null || e.getItem().is(finalWanted)));
        candidates.sort(Comparator.comparingDouble(npc::distanceToSqr));

        for (ItemEntity candidate : candidates) {
            if (ItemClaims.claim(level, candidate.getUUID(), npc.getUUID())) {
                claimedItem = candidate.getUUID();
                return candidate;
            }
        }
        return null;
    }

    private void releaseClaim() {
        if (claimedItem != null) {
            ItemClaims.release((ServerLevel) npc.level(), claimedItem, npc.getUUID());
            claimedItem = null;
        }
    }

    private static ResourceLocation parseId(String raw) {
        return raw.contains(":") ? new ResourceLocation(raw) : new ResourceLocation("minecraft", raw);
    }
}
