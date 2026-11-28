package dev.newyearspirit;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Properties;

/** Конфиг: config/newyearspirit.properties */
public final class Config {
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    /** Часовой пояс, по которому идёт отсчёт. */
    public static ZoneId zone = ZoneId.systemDefault();
    /** Свой момент праздника (например за день до Нового года). null = настоящий Новый год. */
    public static ZonedDateTime eventTime = null;
    /** Подарки с неба не только в декабре. */
    public static boolean giftsAnyMonth = false;
    /** За сколько минут до праздника приходит Гринч (0 = не приходит). */
    public static int grinchMinutesBefore = 30;

    private Config() {}

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("newyearspirit.properties");
    }

    public static void load() {
        Properties props = new Properties();
        boolean exists = Files.exists(path());
        if (exists) {
            try (var in = Files.newBufferedReader(path(), StandardCharsets.UTF_8)) {
                props.load(in);
            } catch (IOException e) {
                NewYearSpirit.LOGGER.warn("Не удалось прочитать конфиг, беру значения по умолчанию", e);
            }
        }
        try {
            zone = ZoneId.of(props.getProperty("timezone", zone.getId()).trim());
        } catch (Exception e) {
            NewYearSpirit.LOGGER.warn("Неверный timezone в конфиге, использую системный");
            zone = ZoneId.systemDefault();
        }
        giftsAnyMonth = Boolean.parseBoolean(props.getProperty("gifts_any_month", "false").trim());
        try {
            grinchMinutesBefore = Integer.parseInt(props.getProperty("grinch_minutes_before", "30").trim());
        } catch (NumberFormatException e) {
            grinchMinutesBefore = 30;
        }
        eventTime = null;
        String text = props.getProperty("event_time", "").trim();
        if (!text.isEmpty()) {
            try {
                eventTime = LocalDateTime.parse(text, FMT).atZone(zone);
            } catch (DateTimeParseException e) {
                NewYearSpirit.LOGGER.warn("Неверный event_time в конфиге (нужно yyyy-MM-dd HH:mm), игнорирую");
            }
        }
        if (!exists) save();
    }

    public static void save() {
        Properties props = new Properties();
        props.setProperty("timezone", zone.getId());
        props.setProperty("event_time", eventTime == null ? "" : eventTime.toLocalDateTime().format(FMT));
        props.setProperty("gifts_any_month", String.valueOf(giftsAnyMonth));
        props.setProperty("grinch_minutes_before", String.valueOf(grinchMinutesBefore));
        try (var out = Files.newBufferedWriter(path(), StandardCharsets.UTF_8)) {
            props.store(out, "New Year Spirit. timezone: например Europe/Moscow. "
                    + "event_time: свой момент праздника в формате yyyy-MM-dd HH:mm (пусто = настоящий Новый год), "
                    + "меняется командой /newyear settime. gifts_any_month=true: подарки с неба не только в декабре. "
                    + "grinch_minutes_before: за сколько минут до праздника приходит Гринч (0 = не приходит)");
        } catch (IOException e) {
            NewYearSpirit.LOGGER.warn("Не удалось сохранить конфиг", e);
        }
    }
}
