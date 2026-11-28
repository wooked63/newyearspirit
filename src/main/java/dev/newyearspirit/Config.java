package dev.newyearspirit;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.util.Properties;

/** Простой конфиг: config/newyearspirit.properties */
public final class Config {
    public static ZoneId zone = ZoneId.systemDefault();
    public static boolean testCommands = false;

    private Config() {}

    public static void load() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("newyearspirit.properties");
        Properties props = new Properties();
        try {
            if (Files.exists(path)) {
                try (var in = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                    props.load(in);
                }
            } else {
                props.setProperty("timezone", ZoneId.systemDefault().getId());
                props.setProperty("test_commands", "false");
                try (var out = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                    props.store(out, "New Year Spirit. timezone: например Europe/Moscow, Europe/Kyiv, Asia/Almaty. "
                            + "test_commands=true включает /newyear test ... и подарки с неба вне декабря");
                }
            }
        } catch (IOException e) {
            NewYearSpirit.LOGGER.warn("Не удалось прочитать конфиг, беру значения по умолчанию", e);
        }
        try {
            zone = ZoneId.of(props.getProperty("timezone", zone.getId()).trim());
        } catch (Exception e) {
            NewYearSpirit.LOGGER.warn("Неверный timezone в конфиге, использую системный");
            zone = ZoneId.systemDefault();
        }
        testCommands = Boolean.parseBoolean(props.getProperty("test_commands", "false").trim());
    }
}
