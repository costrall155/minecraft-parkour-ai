package com.parkourai.core.config;

import com.parkourai.core.model.Bounds;
import com.parkourai.core.model.CourseDefinition;
import com.parkourai.core.model.MovementProfile;
import com.parkourai.core.model.Point3;
import com.parkourai.core.model.ResetMode;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

public final class ParkourConfig {
    private MovementProfile profile = MovementProfile.BALANCED;
    private double cameraSensitivity = 1.0;
    private double maxTurnSpeed = 9.0;
    private double cameraAcceleration = 1.2;
    private double cameraDeceleration = 2.0;
    private double cameraNoise = 0.12;
    private boolean predictiveAim = true;
    private int scanIntervalTicks = 4;
    private int scanRadius = 8;
    private int maxRouteSteps = 4;
    private boolean autoBackup = true;
    private int backupIntervalMinutes = 10;
    private int maxBackups = 10;
    private CourseDefinition course = CourseDefinition.empty();

    public static Path configFile(Path gameDirectory) {
        return gameDirectory.resolve("config").resolve("parkour-ai").resolve("config.properties");
    }

    public static Path databaseFile(Path gameDirectory) {
        return gameDirectory.resolve("config").resolve("parkour-ai").resolve("parkour.db");
    }

    public static Path backupDirectory(Path gameDirectory) {
        return gameDirectory.resolve("config").resolve("parkour-ai").resolve("backups");
    }

    public static ParkourConfig load(Path file) {
        ParkourConfig config = new ParkourConfig();
        if (file == null) {
            return config;
        }
        if (!Files.exists(file)) {
            config.save(file);
            return config;
        }
        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(file)) {
            properties.load(input);
        } catch (IOException | RuntimeException ex) {
            return config;
        }
        try {
            config.profile = MovementProfile.fromName(properties.getProperty("profile", "BALANCED"));
            config.cameraSensitivity = parseDouble(properties, "camera.sensitivity", 1.0);
            config.maxTurnSpeed = parseDouble(properties, "camera.maxTurnSpeed", 9.0);
            config.cameraAcceleration = parseDouble(properties, "camera.acceleration", 1.2);
            config.cameraDeceleration = parseDouble(properties, "camera.deceleration", 2.0);
            config.cameraNoise = parseDouble(properties, "camera.noise", 0.12);
            config.predictiveAim = Boolean.parseBoolean(properties.getProperty("camera.predictiveAim", "true"));
            config.scanIntervalTicks = Math.max(1, parseInt(properties, "scan.intervalTicks", 4));
            config.scanRadius = Math.max(4, Math.min(14, parseInt(properties, "scan.radius", 8)));
            config.maxRouteSteps = Math.max(1, Math.min(6, parseInt(properties, "route.maxSteps", 4)));
            config.autoBackup = Boolean.parseBoolean(properties.getProperty("backup.auto", "true"));
            config.backupIntervalMinutes = Math.max(1, parseInt(properties, "backup.intervalMinutes", 10));
            config.maxBackups = Math.max(1, parseInt(properties, "backup.maxBackups", 10));
            config.course = parseCourse(properties);
        } catch (RuntimeException ex) {
            // Keep defaults for malformed values.
        }
        return config;
    }

    public void save(Path file) {
        if (file == null) {
            return;
        }
        try {
            Path parent = file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Properties properties = toProperties();
            try (OutputStream output = Files.newOutputStream(file)) {
                properties.store(output, "Minecraft Parkour AI configuration");
            }
        } catch (IOException ex) {
            // Config save failures must not stop the game.
        }
    }

    public Properties toProperties() {
        Properties properties = new Properties();
        properties.setProperty("profile", profile.name());
        properties.setProperty("camera.sensitivity", Double.toString(cameraSensitivity));
        properties.setProperty("camera.maxTurnSpeed", Double.toString(maxTurnSpeed));
        properties.setProperty("camera.acceleration", Double.toString(cameraAcceleration));
        properties.setProperty("camera.deceleration", Double.toString(cameraDeceleration));
        properties.setProperty("camera.noise", Double.toString(cameraNoise));
        properties.setProperty("camera.predictiveAim", Boolean.toString(predictiveAim));
        properties.setProperty("scan.intervalTicks", Integer.toString(scanIntervalTicks));
        properties.setProperty("scan.radius", Integer.toString(scanRadius));
        properties.setProperty("route.maxSteps", Integer.toString(maxRouteSteps));
        properties.setProperty("backup.auto", Boolean.toString(autoBackup));
        properties.setProperty("backup.intervalMinutes", Integer.toString(backupIntervalMinutes));
        properties.setProperty("backup.maxBackups", Integer.toString(maxBackups));
        properties.setProperty("course.name", course.name());
        properties.setProperty("course.start", formatPoint(course.start()));
        properties.setProperty("course.finish", formatPoint(course.finish()));
        properties.setProperty("course.checkpoints", formatPoints(course.checkpoints()));
        properties.setProperty("course.bounds", course.bounds().isValid()
            ? String.format(Locale.ROOT, "%.3f,%.3f,%.3f,%.3f,%.3f,%.3f",
                course.bounds().minX(), course.bounds().minY(), course.bounds().minZ(),
                course.bounds().maxX(), course.bounds().maxY(), course.bounds().maxZ())
            : "");
        properties.setProperty("course.markerRadius", Double.toString(course.markerRadius()));
        properties.setProperty("course.repeat", Boolean.toString(course.repeat()));
        properties.setProperty("course.useBoundaries", Boolean.toString(course.useBoundaries()));
        properties.setProperty("course.resetMode", course.resetMode().name());
        properties.setProperty("course.resetCommand", course.resetCommand());
        return properties;
    }

    private static CourseDefinition parseCourse(Properties properties) {
        String name = properties.getProperty("course.name", "default");
        Point3 start = parsePoint(properties.getProperty("course.start", ""));
        Point3 finish = parsePoint(properties.getProperty("course.finish", ""));
        List<Point3> checkpoints = parsePoints(properties.getProperty("course.checkpoints", ""));
        Bounds bounds = parseBounds(properties.getProperty("course.bounds", ""));
        double radius = parseDouble(properties, "course.markerRadius", 1.5);
        boolean repeat = Boolean.parseBoolean(properties.getProperty("course.repeat", "true"));
        boolean useBoundaries = Boolean.parseBoolean(properties.getProperty("course.useBoundaries", "false"));
        ResetMode resetMode;
        try {
            resetMode = ResetMode.valueOf(properties.getProperty("course.resetMode", "NONE").trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            resetMode = ResetMode.NONE;
        }
        String resetCommand = properties.getProperty("course.resetCommand", "");
        return new CourseDefinition(
            name, start, checkpoints, finish, bounds, radius, repeat, useBoundaries, resetMode, resetCommand
        );
    }

    private static Point3 parsePoint(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String[] parts = value.split(",");
        if (parts.length < 3) {
            return null;
        }
        try {
            return new Point3(
                Double.parseDouble(parts[0].trim()),
                Double.parseDouble(parts[1].trim()),
                Double.parseDouble(parts[2].trim())
            );
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static List<Point3> parsePoints(String value) {
        List<Point3> points = new ArrayList<>();
        if (value == null || value.isBlank()) {
            return points;
        }
        for (String part : value.split(";")) {
            Point3 point = parsePoint(part);
            if (point != null) {
                points.add(point);
            }
        }
        return points;
    }

    private static Bounds parseBounds(String value) {
        if (value == null || value.isBlank()) {
            return Bounds.empty();
        }
        String[] parts = value.split(",");
        if (parts.length < 6) {
            return Bounds.empty();
        }
        try {
            return new Bounds(
                Double.parseDouble(parts[0].trim()),
                Double.parseDouble(parts[1].trim()),
                Double.parseDouble(parts[2].trim()),
                Double.parseDouble(parts[3].trim()),
                Double.parseDouble(parts[4].trim()),
                Double.parseDouble(parts[5].trim())
            );
        } catch (NumberFormatException ex) {
            return Bounds.empty();
        }
    }

    private static String formatPoint(Point3 point) {
        if (point == null) {
            return "";
        }
        return String.format(Locale.ROOT, "%.3f,%.3f,%.3f", point.x(), point.y(), point.z());
    }

    private static String formatPoints(List<Point3> points) {
        if (points == null || points.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < points.size(); i++) {
            if (i > 0) {
                builder.append(';');
            }
            builder.append(formatPoint(points.get(i)));
        }
        return builder.toString();
    }

    private static double parseDouble(Properties properties, String key, double fallback) {
        try {
            return Double.parseDouble(properties.getProperty(key, Double.toString(fallback)).trim());
        } catch (RuntimeException ex) {
            return fallback;
        }
    }

    private static int parseInt(Properties properties, String key, int fallback) {
        try {
            return Integer.parseInt(properties.getProperty(key, Integer.toString(fallback)).trim());
        } catch (RuntimeException ex) {
            return fallback;
        }
    }

    public MovementProfile profile() {
        return profile;
    }

    public void setProfile(MovementProfile profile) {
        this.profile = profile == null ? MovementProfile.BALANCED : profile;
    }

    public MovementProfile cycleProfile() {
        profile = profile.next();
        return profile;
    }

    public double cameraSensitivity() {
        return cameraSensitivity;
    }

    public double maxTurnSpeed() {
        return maxTurnSpeed;
    }

    public double cameraAcceleration() {
        return cameraAcceleration;
    }

    public double cameraDeceleration() {
        return cameraDeceleration;
    }

    public double cameraNoise() {
        return cameraNoise;
    }

    public boolean predictiveAim() {
        return predictiveAim;
    }

    public int scanIntervalTicks() {
        return scanIntervalTicks;
    }

    public int scanRadius() {
        return scanRadius;
    }

    public int maxRouteSteps() {
        return maxRouteSteps;
    }

    public boolean autoBackup() {
        return autoBackup;
    }

    public int backupIntervalMinutes() {
        return backupIntervalMinutes;
    }

    public int maxBackups() {
        return maxBackups;
    }

    public CourseDefinition course() {
        return course;
    }

    public void setCourse(CourseDefinition course) {
        this.course = course == null ? CourseDefinition.empty() : course;
    }
}
