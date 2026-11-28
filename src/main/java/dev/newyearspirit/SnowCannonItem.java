package dev.newyearspirit;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.thrown.SnowballEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

/** Снежная пушка: ПКМ - залп из 5 снежков. Патроны не нужны. */
public class SnowCannonItem extends Item {
    public SnowCannonItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (world instanceof ServerWorld) {
            for (int i = 0; i < 5; i++) {
                SnowballEntity snowball = new SnowballEntity(world, user);
                snowball.addCommandTag("nys_snow");
                snowball.setVelocity(user, user.getPitch(), user.getYaw(), 0.0f, 1.6f, 9.0f);
                world.spawnEntity(snowball);
            }
            world.playSound(null, user.getX(), user.getY(), user.getZ(),
                    SoundEvents.ENTITY_SNOWBALL_THROW, SoundCategory.PLAYERS, 0.9f, 0.7f);
            user.getItemCooldownManager().set(this, 12);
        }
        return TypedActionResult.success(stack);
    }
}
