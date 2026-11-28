package dev.newyearspirit;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Подарок: ПКМ (или сломать) - из него высыпается лут из loot_table/blocks/gift_*.json */
public class GiftBlock extends Block {
    public GiftBlock(Settings settings) {
        super(settings);
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (world instanceof ServerWorld serverWorld) {
            double x = pos.getX() + 0.5, y = pos.getY() + 0.7, z = pos.getZ() + 0.5;
            serverWorld.breakBlock(pos, true, player);
            serverWorld.playSound(null, pos, SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.BLOCKS, 0.8f, 1.4f);
            serverWorld.spawnParticles(ParticleTypes.END_ROD, x, y, z, 30, 0.35, 0.4, 0.35, 0.05);
            serverWorld.spawnParticles(ParticleTypes.SNOWFLAKE, x, y, z, 25, 0.4, 0.4, 0.4, 0.03);
        }
        return ActionResult.SUCCESS;
    }
}
