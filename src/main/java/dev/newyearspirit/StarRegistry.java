package dev.newyearspirit;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Запоминает, где стоят Звёзды ёлки (Верхний мир), чтобы Гринч знал, куда приходить. */
public final class StarRegistry {
    private static final List<BlockPos> STARS = new ArrayList<>();

    private StarRegistry() {}

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("newyearspirit_stars.txt");
    }

    public static void load() {
        STARS.clear();
        if (!Files.exists(path())) return;
        try {
            for (String line : Files.readAllLines(path(), StandardCharsets.UTF_8)) {
                String[] p = line.trim().split("\\s+");
                if (p.length == 3) {
                    STARS.add(new BlockPos(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])));
                }
            }
        } catch (IOException | NumberFormatException e) {
            NewYearSpirit.LOGGER.warn("Не удалось прочитать список звёзд", e);
        }
    }

    private static void save() {
        List<String> lines = new ArrayList<>();
        for (BlockPos p : STARS) lines.add(p.getX() + " " + p.getY() + " " + p.getZ());
        try {
            Files.write(path(), lines, StandardCharsets.UTF_8);
        } catch (IOException e) {
            NewYearSpirit.LOGGER.warn("Не удалось сохранить список звёзд", e);
        }
    }

    public static void add(BlockPos pos) {
        BlockPos p = pos.toImmutable();
        if (!STARS.contains(p)) {
            STARS.add(p);
            save();
        }
    }

    /** Возвращает любую загруженную и существующую звезду или null. Заодно чистит удалённые. */
    public static BlockPos findLoadedStar(ServerWorld world) {
        BlockPos found = null;
        boolean changed = false;
        Iterator<BlockPos> it = STARS.iterator();
        while (it.hasNext()) {
            BlockPos p = it.next();
            if (!world.getChunkManager().isChunkLoaded(p.getX() >> 4, p.getZ() >> 4)) continue;
            if (world.getBlockState(p).getBlock() instanceof StarBlock) {
                if (found == null) found = p;
            } else {
                it.remove();
                changed = true;
            }
        }
        if (changed) save();
        return found;
    }
}
