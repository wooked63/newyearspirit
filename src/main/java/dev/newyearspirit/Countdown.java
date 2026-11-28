package dev.newyearspirit;

import com.mojang.brigadier.arguments.StringArgumentType;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.block.BlockState;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.FireworkExplosionComponent;
import net.minecraft.component.type.FireworksComponent;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.projectile.FireworkRocketEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.Heightmap;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Вся новогодняя логика сервера:
 *  - боссбар с отсчётом до праздника (настоящий Новый год или своё время)
 *  - отсчёт 10..1 титрами и салют + титул "С Новым годом!" в момент праздника
 *  - подарки, падающие с неба в декабре (чаще при дожде/снегопаде)
 *  - команда /newyear (админские подкоманды требуют оператора)
 */
public final class Countdown {
    private static ServerBossBar bar;
    private static int lastYear = -1;
    private static int fireworkTicks = 0;
    private static int giftTimerSeconds = 0;
    private static ZonedDateTime firedCustom = null;

    private static final int[] COLORS = {0xFF3030, 0x30FF30, 0xFFD700, 0xFFFFFF, 0x3090FF, 0xFF60C0, 0x40E0D0};
    private static final String[] DIRS = {"север", "северо-восток", "восток", "юго-восток", "юг", "юго-запад", "запад", "северо-запад"};

    private Countdown() {}

    public static void init() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            bar = new ServerBossBar(Text.literal("До Нового года..."), BossBar.Color.RED, BossBar.Style.NOTCHED_20);
            lastYear = ZonedDateTime.now(Config.zone).getYear();
            fireworkTicks = 0;
            giftTimerSeconds = 0;
            firedCustom = null;
            loadSanta();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            if (bar != null) bar.clearPlayers();
            bar = null;
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity player = handler.getPlayer();
            if (bar != null) bar.addPlayer(player);
            player.sendMessage(Text.literal("Добро пожаловать на новогодний сервер! ").formatted(Formatting.GREEN)
                    .append(Text.literal(timeLeftText(ZonedDateTime.now(Config.zone))).formatted(Formatting.GOLD)), false);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            if (bar != null) bar.removePlayer(handler.getPlayer());
        });
        ServerTickEvents.END_SERVER_TICK.register(Countdown::tick);

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(CommandManager.literal("newyear")
                        .executes(ctx -> {
                            String text = timeLeftText(ZonedDateTime.now(Config.zone));
                            ctx.getSource().sendFeedback(() -> Text.literal(text).formatted(Formatting.GOLD), false);
                            return 1;
                        })
                        .then(CommandManager.literal("santa")
                                .executes(ctx -> {
                                    ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
                                    String target = SANTA.get(p.getUuidAsString());
                                    if (target == null) {
                                        ctx.getSource().sendError(Text.literal("Жеребьёвка Тайного Санты ещё не проводилась"));
                                        return 0;
                                    }
                                    ctx.getSource().sendFeedback(() -> Text.literal("Ты Тайный Санта для: " + target)
                                            .formatted(Formatting.GOLD), false);
                                    return 1;
                                })
                                .then(CommandManager.literal("draw")
                                        .requires(src -> src.hasPermissionLevel(2))
                                        .executes(ctx -> drawSanta(ctx.getSource()))))
                        // --- команды для операторов ---
                        .then(CommandManager.literal("start")
                                .requires(src -> src.hasPermissionLevel(2))
                                .executes(ctx -> {
                                    ZonedDateTime n = ZonedDateTime.now(Config.zone);
                                    celebrate(ctx.getSource().getServer(),
                                            n.getMonthValue() == 12 ? n.getYear() + 1 : n.getYear(), true);
                                    return 1;
                                }))
                        .then(CommandManager.literal("fireworks")
                                .requires(src -> src.hasPermissionLevel(2))
                                .executes(ctx -> {
                                    fireworkTicks = 20 * 20;
                                    return 1;
                                }))
                        .then(CommandManager.literal("gift")
                                .requires(src -> src.hasPermissionLevel(2))
                                .executes(ctx -> {
                                    ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
                                    boolean ok = dropGiftNear(ctx.getSource().getWorld(), player);
                                    if (!ok) ctx.getSource().sendError(Text.literal("Не нашёл места для подарка, попробуй ещё раз"));
                                    return ok ? 1 : 0;
                                }))
                        .then(CommandManager.literal("settime")
                                .requires(src -> src.hasPermissionLevel(2))
                                .then(CommandManager.literal("reset").executes(ctx -> {
                                    Config.eventTime = null;
                                    Config.save();
                                    ctx.getSource().sendFeedback(() -> Text.literal("Свой момент праздника сброшен, отсчёт идёт до настоящего Нового года")
                                            .formatted(Formatting.YELLOW), true);
                                    return 1;
                                }))
                                .then(CommandManager.argument("date", StringArgumentType.word())
                                        .then(CommandManager.argument("time", StringArgumentType.word())
                                                .executes(ctx -> setTime(ctx.getSource(),
                                                        StringArgumentType.getString(ctx, "date"),
                                                        StringArgumentType.getString(ctx, "time"))))))));
    }

    private static int setTime(ServerCommandSource source, String date, String time) {
        try {
            ZonedDateTime t = LocalDate.parse(date).atTime(LocalTime.parse(time)).atZone(Config.zone);
            if (!t.isAfter(ZonedDateTime.now(Config.zone))) {
                source.sendError(Text.literal("Это время уже прошло"));
                return 0;
            }
            Config.eventTime = t;
            Config.save();
            source.sendFeedback(() -> Text.literal("Праздник назначен на " + date + " " + time
                    + " (" + Config.zone + ")").formatted(Formatting.GREEN), true);
            return 1;
        } catch (DateTimeParseException e) {
            source.sendError(Text.literal("Формат: /newyear settime 2026-12-30 21:00"));
            return 0;
        }
    }

    // ---------------- время ----------------

    private static ZonedDateTime nextNewYear(ZonedDateTime now) {
        return ZonedDateTime.of(now.getYear() + 1, 1, 1, 0, 0, 0, 0, Config.zone);
    }

    private static boolean customActive(ZonedDateTime now) {
        return Config.eventTime != null && now.isBefore(Config.eventTime);
    }

    private static ZonedDateTime target(ZonedDateTime now) {
        return customActive(now) ? Config.eventTime : nextNewYear(now);
    }

    public static String timeLeftText(ZonedDateTime now) {
        Duration d = Duration.between(now, target(now));
        long days = d.toDays();
        String hms = String.format("%02d:%02d:%02d", d.toHoursPart(), d.toMinutesPart(), d.toSecondsPart());
        String prefix = customActive(now) ? "До праздника: " : "До Нового года: ";
        return days >= 1 ? prefix + days + " д. " + hms : prefix + hms;
    }

    // ---------------- тик ----------------

    private static void tick(MinecraftServer server) {
        if (bar == null) return;

        if (fireworkTicks > 0) {
            if (fireworkTicks % 8 == 0) burst(server);
            fireworkTicks--;
        }

        if (server.getTicks() % 20 != 0) return;

        ZonedDateTime now = ZonedDateTime.now(Config.zone);

        // настоящий Новый год
        if (now.getYear() != lastYear) {
            lastYear = now.getYear();
            celebrate(server, now.getYear(), false);
        }
        // свой момент праздника (срабатывает один раз, в течение минуты после времени)
        ZonedDateTime custom = Config.eventTime;
        if (custom != null && !custom.equals(firedCustom)
                && !now.isBefore(custom) && now.isBefore(custom.plusSeconds(60))) {
            firedCustom = custom;
            celebrate(server, custom.getMonthValue() == 12 ? custom.getYear() + 1 : custom.getYear(), true);
        }

        updateBar(server, now);
        giftTick(server, now);
    }

    private static void updateBar(MinecraftServer server, ZonedDateTime now) {
        Duration d = Duration.between(now, target(now));
        bar.setName(Text.literal(timeLeftText(now)).formatted(Formatting.WHITE));
        bar.setPercent(Math.min(1.0f, Math.max(0f, d.getSeconds() / (31f * 86400f))));
        if (d.getSeconds() < 60) bar.setColor(BossBar.Color.GREEN);
        else if (d.getSeconds() < 3600) bar.setColor(BossBar.Color.YELLOW);
        else bar.setColor(BossBar.Color.RED);

        long secs = d.getSeconds();
        if (secs >= 1 && secs <= 10) {
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                title(p, Text.literal(String.valueOf(secs)).formatted(Formatting.GOLD, Formatting.BOLD), Text.empty(), 0, 18, 2);
                p.playSoundToPlayer(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.MASTER, 1.0f, 0.8f + (10 - secs) * 0.05f);
            }
        }
    }

    /** Праздник: титул, салют, подарки. early=true - празднуем заранее. */
    private static void celebrate(MinecraftServer server, int year, boolean early) {
        fireworkTicks = 20 * 40;
        String sub = early ? "С наступающим " + year + " годом!" : "Ура! Наступил " + year + " год";
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            title(p, Text.literal("С Новым годом!").formatted(Formatting.GOLD, Formatting.BOLD),
                    Text.literal(sub).formatted(Formatting.GREEN), 10, 100, 30);
            p.playSoundToPlayer(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.MASTER, 1.0f, 1.0f);
            for (int i = 0; i < 3; i++) p.giveItemStack(new ItemStack(NewYearSpirit.randomGiftItem()));
        }
        server.getPlayerManager().broadcast(Text.literal("С Новым годом! Каждому выдано по 3 подарка.")
                .formatted(Formatting.GOLD), false);
    }

    private static void title(ServerPlayerEntity player, Text title, Text subtitle, int in, int stay, int out) {
        player.networkHandler.sendPacket(new TitleFadeS2CPacket(in, stay, out));
        player.networkHandler.sendPacket(new SubtitleS2CPacket(subtitle));
        player.networkHandler.sendPacket(new TitleS2CPacket(title));
    }

    // ---------------- Тайный Санта ----------------

    private static final Map<String, String> SANTA = new HashMap<>();

    private static Path santaPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("newyearspirit_santa.properties");
    }

    private static void loadSanta() {
        SANTA.clear();
        if (!Files.exists(santaPath())) return;
        Properties props = new Properties();
        try (var in = Files.newBufferedReader(santaPath(), StandardCharsets.UTF_8)) {
            props.load(in);
        } catch (IOException e) {
            NewYearSpirit.LOGGER.warn("Не удалось прочитать жеребьёвку Санты", e);
            return;
        }
        for (String key : props.stringPropertyNames()) SANTA.put(key, props.getProperty(key));
    }

    private static void saveSanta() {
        Properties props = new Properties();
        props.putAll(SANTA);
        try (var out = Files.newBufferedWriter(santaPath(), StandardCharsets.UTF_8)) {
            props.store(out, "Тайный Санта: uuid дарящего = ник того, кому дарить");
        } catch (IOException e) {
            NewYearSpirit.LOGGER.warn("Не удалось сохранить жеребьёвку Санты", e);
        }
    }

    private static int drawSanta(ServerCommandSource source) {
        MinecraftServer server = source.getServer();
        List<ServerPlayerEntity> players = new ArrayList<>(server.getPlayerManager().getPlayerList());
        if (players.size() < 2) {
            source.sendError(Text.literal("Для жеребьёвки нужно минимум 2 игрока онлайн"));
            return 0;
        }
        Collections.shuffle(players);
        SANTA.clear();
        for (int i = 0; i < players.size(); i++) {
            ServerPlayerEntity giver = players.get(i);
            ServerPlayerEntity target = players.get((i + 1) % players.size());
            SANTA.put(giver.getUuidAsString(), target.getName().getString());
            giver.sendMessage(Text.literal("Тайный Санта! Ты даришь подарок игроку: ").formatted(Formatting.GREEN)
                    .append(Text.literal(target.getName().getString()).formatted(Formatting.GOLD, Formatting.BOLD))
                    .append(Text.literal(". Никому не говори! Напомнить: /newyear santa").formatted(Formatting.GREEN)), false);
        }
        saveSanta();
        server.getPlayerManager().broadcast(Text.literal("Жеребьёвка Тайного Санты проведена! Каждому в личные сообщения пришло, кому дарить подарок.")
                .formatted(Formatting.GOLD), false);
        return 1;
    }

    /** Салют вокруг точки (используется ёлкой). */
    public static void rocketsAround(ServerWorld world, BlockPos pos, int count) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int i = 0; i < count; i++) {
            spawnRocket(world, pos.getX() + 0.5 + r.nextDouble(-3, 3), pos.getY() + 1.0, pos.getZ() + 0.5 + r.nextDouble(-3, 3));
        }
    }

    // ---------------- салют ----------------

    private static void burst(MinecraftServer server) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (ServerWorld world : server.getWorlds()) {
            for (ServerPlayerEntity p : world.getPlayers()) {
                double x = p.getX() + r.nextDouble(-8, 8);
                double z = p.getZ() + r.nextDouble(-8, 8);
                spawnRocket(world, x, p.getY(), z);
            }
        }
    }

    public static void spawnRocket(ServerWorld world, double x, double y, double z) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        FireworkExplosionComponent.Type[] shapes = FireworkExplosionComponent.Type.values();
        List<FireworkExplosionComponent> explosions = new ArrayList<>();
        int count = 1 + r.nextInt(2);
        for (int i = 0; i < count; i++) {
            IntList colors = new IntArrayList();
            colors.add(COLORS[r.nextInt(COLORS.length)]);
            colors.add(COLORS[r.nextInt(COLORS.length)]);
            IntList fade = new IntArrayList();
            fade.add(COLORS[r.nextInt(COLORS.length)]);
            explosions.add(new FireworkExplosionComponent(shapes[r.nextInt(shapes.length)], colors, fade,
                    r.nextBoolean(), r.nextBoolean()));
        }
        ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
        rocket.set(DataComponentTypes.FIREWORKS, new FireworksComponent(1 + r.nextInt(2), explosions));
        world.spawnEntity(new FireworkRocketEntity(world, x, y, z, rocket));
    }

    // ---------------- подарки с неба ----------------

    private static void giftTick(MinecraftServer server, ZonedDateTime now) {
        if (now.getMonthValue() != 12 && !Config.giftsAnyMonth) return;
        ServerWorld world = server.getOverworld();
        List<ServerPlayerEntity> players = world.getPlayers();
        if (players.isEmpty()) return;
        giftTimerSeconds++;
        int interval = world.isRaining() ? 180 : 600; // секунд: при снегопаде каждые 3 мин, иначе каждые 10
        if (giftTimerSeconds < interval) return;
        giftTimerSeconds = 0;
        dropGiftNear(world, players.get(ThreadLocalRandom.current().nextInt(players.size())));
    }

    public static boolean dropGiftNear(ServerWorld world, ServerPlayerEntity player) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int attempt = 0; attempt < 16; attempt++) {
            double angle = r.nextDouble(Math.PI * 2);
            double dist = r.nextDouble(18, 48);
            double dx = Math.cos(angle) * dist, dz = Math.sin(angle) * dist;
            int x = (int) Math.floor(player.getX() + dx);
            int z = (int) Math.floor(player.getZ() + dz);
            if (!world.getChunkManager().isChunkLoaded(x >> 4, z >> 4)) continue;
            int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos pos = new BlockPos(x, y, z);
            BlockState here = world.getBlockState(pos);
            BlockPos belowPos = pos.down();
            BlockState below = world.getBlockState(belowPos);
            if (!(here.isAir() || here.isReplaceable())) continue;
            if (!below.getFluidState().isEmpty()) continue;
            if (!below.isSideSolidFullSquare(world, belowPos, Direction.UP)) continue;

            world.setBlockState(pos, NewYearSpirit.randomGiftBlock().getDefaultState());
            world.spawnParticles(ParticleTypes.END_ROD, x + 0.5, y + 1.0, z + 0.5, 40, 0.3, 0.8, 0.3, 0.03);
            // N = -Z, E = +X
            double deg = Math.toDegrees(Math.atan2(dx, -dz));
            int idx = (int) Math.round(((deg % 360) + 360) % 360 / 45.0) % 8;
            player.sendMessage(Text.literal("Рядом упал новогодний подарок! Ищи примерно в " + (int) dist
                    + " блоках на " + DIRS[idx] + ".").formatted(Formatting.AQUA), false);
            return true;
        }
        return false;
    }
}
