package dev.newyearspirit;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.RevengeGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Гринч - босс новогоднего ивента.
 * Обычное оружие почти не берёт его (x0.2). В полную силу работают только новогодние штуки:
 *  - Леденцовая трость (x1.5)
 *  - снежки из Снежной пушки (6 урона)
 *  - салют (фейерверки из арбалета)
 * Каждые ~15 секунд он сбивает ёлочную игрушку рядом и лечится.
 */
public class GrinchEntity extends HostileEntity {
    private final ServerBossBar bossBar = new ServerBossBar(Text.translatable("entity." + NewYearSpirit.MOD_ID + ".grinch"),
            BossBar.Color.GREEN, BossBar.Style.NOTCHED_10);
    private int stealTimer = 300;
    private int lastHintAge = -1000;

    public GrinchEntity(EntityType<? extends GrinchEntity> type, World world) {
        super(type, world);
        this.experiencePoints = 150;
    }

    public static DefaultAttributeContainer.Builder createGrinchAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 300.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.27)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 7.0)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 48.0)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.7)
                .add(EntityAttributes.GENERIC_ARMOR, 4.0);
    }

    @Override
    protected void initGoals() {
        this.goalSelector.add(0, new SwimGoal(this));
        this.goalSelector.add(2, new MeleeAttackGoal(this, 1.1, false));
        this.goalSelector.add(7, new WanderAroundFarGoal(this, 0.8));
        this.goalSelector.add(8, new LookAtEntityGoal(this, PlayerEntity.class, 12.0f));
        this.goalSelector.add(8, new LookAroundGoal(this));
        this.targetSelector.add(1, new RevengeGoal(this));
        this.targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        float result;
        Entity direct = source.getSource();
        Entity attacker = source.getAttacker();
        boolean special = true;
        if (source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            result = amount;
        } else if (source.isOf(DamageTypes.FIREWORKS)) {
            result = Math.max(amount, 8.0f);
        } else if (direct != null && direct.getCommandTags().contains("nys_snow")) {
            result = 6.0f;
        } else if (attacker instanceof LivingEntity living && living.getMainHandStack().getItem() instanceof CandyCaneItem) {
            result = amount * 1.5f;
        } else {
            result = amount * 0.2f;
            special = false;
        }
        if (!special && attacker instanceof ServerPlayerEntity player && this.age - lastHintAge > 80) {
            lastHintAge = this.age;
            player.sendMessage(Text.literal("Гринча не берёт обычное оружие! Нужна леденцовая трость, снежная пушка или салют.")
                    .formatted(Formatting.YELLOW), true);
        }
        return super.damage(source, result);
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        bossBar.setPercent(this.getHealth() / this.getMaxHealth());
        if (this.getWorld() instanceof ServerWorld world) {
            if (--stealTimer <= 0) stealOrnament(world);
        }
    }

    /** Сбивает ёлочную игрушку рядом (она выпадает предметом) и лечится. */
    private void stealOrnament(ServerWorld world) {
        BlockPos origin = this.getBlockPos();
        List<BlockPos> found = new ArrayList<>();
        for (BlockPos p : BlockPos.iterate(origin.add(-12, -6, -12), origin.add(12, 10, 12))) {
            if (world.getBlockState(p).getBlock() instanceof OrnamentBlock) found.add(p.toImmutable());
        }
        if (found.isEmpty()) {
            stealTimer = 100;
            return;
        }
        BlockPos pick = found.get(this.random.nextInt(found.size()));
        world.breakBlock(pick, true, this);
        this.heal(6.0f);
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (player.squaredDistanceTo(this) < 80 * 80) {
                player.sendMessage(Text.literal("Гринч сбивает ёлочную игрушку и лечится! Подбери её и повесь обратно.")
                        .formatted(Formatting.RED), true);
            }
        }
        stealTimer = 300;
    }

    @Override
    public void onStartedTrackingBy(ServerPlayerEntity player) {
        super.onStartedTrackingBy(player);
        bossBar.addPlayer(player);
    }

    @Override
    public void onStoppedTrackingBy(ServerPlayerEntity player) {
        super.onStoppedTrackingBy(player);
        bossBar.removePlayer(player);
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        bossBar.clearPlayers();
    }

    @Override
    public void onDeath(DamageSource damageSource) {
        super.onDeath(damageSource);
        if (this.getWorld() instanceof ServerWorld world) {
            bossBar.clearPlayers();
            MinecraftServer server = world.getServer();
            server.getPlayerManager().broadcast(Text.literal("Гринч повержен! Новый год спасён!")
                    .formatted(Formatting.GOLD, Formatting.BOLD), false);
            Countdown.rocketsAround(world, this.getBlockPos(), 10);
            for (ServerPlayerEntity player : world.getPlayers()) {
                if (player.squaredDistanceTo(this) < 96 * 96) {
                    for (int i = 0; i < 2; i++) player.giveItemStack(new ItemStack(NewYearSpirit.randomGiftItem()));
                }
            }
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.ENTITY_WITCH_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ENTITY_WITCH_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENTITY_WITCH_DEATH;
    }
}
