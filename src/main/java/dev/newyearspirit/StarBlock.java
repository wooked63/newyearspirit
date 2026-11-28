package dev.newyearspirit;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.IntProperty;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Звезда ёлки. Ставь на макушку ёлки, которую построил из любых блоков, и вешай
 * ёлочные игрушки (OrnamentBlock) вокруг и ниже звезды. Чем больше игрушек, тем выше уровень
 * звезды (ярче свет), а на каждом новом уровне все игроки получают подарки и салют.
 */
public class StarBlock extends Block {
    public static final IntProperty LEVEL = IntProperty.of("level", 0, 4);
    /** Сколько игрушек нужно для уровней 1..4. */
    public static final int[] THRESHOLDS = {5, 15, 30, 50};

    public StarBlock(Settings settings) {
        super(settings);
        setDefaultState(this.getDefaultState().with(LEVEL, 0));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(LEVEL);
    }

    @Override
    public void onPlaced(World world, BlockPos pos, BlockState state, LivingEntity placer, ItemStack itemStack) {
        super.onPlaced(world, pos, state, placer, itemStack);
        if (world instanceof ServerWorld serverWorld && serverWorld.getRegistryKey() == World.OVERWORLD) {
            StarRegistry.add(pos);
        }
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (world instanceof ServerWorld serverWorld) {
            if (serverWorld.getRegistryKey() == World.OVERWORLD) StarRegistry.add(pos);
            refresh(serverWorld, pos);
            BlockState now = serverWorld.getBlockState(pos);
            if (!(now.getBlock() instanceof StarBlock)) return ActionResult.SUCCESS;
            int level = now.get(LEVEL);
            int count = countOrnaments(serverWorld, pos);
            String next = level >= THRESHOLDS.length
                    ? "Ёлка украшена по максимуму!"
                    : "До следующей награды ещё " + Math.max(0, THRESHOLDS[level] - count) + " игрушек";
            player.sendMessage(Text.literal("Игрушек на ёлке: " + count + ". " + next).formatted(Formatting.GOLD), true);
        }
        return ActionResult.SUCCESS;
    }

    public static int countOrnaments(World world, BlockPos star) {
        int count = 0;
        for (BlockPos p : BlockPos.iterate(star.add(-8, -16, -8), star.add(8, 1, 8))) {
            if (world.getBlockState(p).getBlock() instanceof OrnamentBlock) count++;
        }
        return count;
    }

    public static int levelFor(int count) {
        int level = 0;
        for (int i = 0; i < THRESHOLDS.length; i++) {
            if (count >= THRESHOLDS[i]) level = i + 1;
        }
        return level;
    }

    /** Вызывается, когда рядом поставили игрушку: ищем звёзды над ней. */
    public static void refreshNear(ServerWorld world, BlockPos ornamentPos) {
        for (BlockPos p : BlockPos.iterate(ornamentPos.add(-8, 0, -8), ornamentPos.add(8, 16, 8))) {
            if (world.getBlockState(p).getBlock() instanceof StarBlock) {
                refresh(world, p.toImmutable());
            }
        }
    }

    public static void refresh(ServerWorld world, BlockPos starPos) {
        BlockState state = world.getBlockState(starPos);
        if (!(state.getBlock() instanceof StarBlock)) return;
        int current = state.get(LEVEL);
        int target = levelFor(countOrnaments(world, starPos));
        if (target > current) {
            world.setBlockState(starPos, state.with(LEVEL, target));
            reward(world, starPos, target);
        }
    }

    private static void reward(ServerWorld world, BlockPos pos, int level) {
        MinecraftServer server = world.getServer();
        server.getPlayerManager().broadcast(Text.literal("Ёлка засияла ярче! Уровень " + level + " из " + THRESHOLDS.length
                + ". Всем подарки!").formatted(Formatting.GOLD), false);
        world.playSound(null, pos, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.BLOCKS, 1.0f, 1.0f);
        Countdown.rocketsAround(world, pos, 4 + level * 2);
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            for (int i = 0; i < level; i++) {
                player.giveItemStack(new ItemStack(NewYearSpirit.randomGiftItem()));
            }
        }
    }
}
