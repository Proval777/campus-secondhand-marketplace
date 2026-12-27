package com.campus.market.config;

import java.nio.file.Files;
import java.nio.file.Path;

public final class MarketDataDirectory {
    private MarketDataDirectory() {}

    public static Path resolve(Path applicationDirectory) {
        Path directory = applicationDirectory.toAbsolutePath().normalize();
        for (Path candidate = directory; candidate != null; candidate = candidate.getParent()) {
            if (Files.isRegularFile(candidate.resolve("pom.xml"))) {
                // IDEA opens the outer backend folder. Use its existing data
                // directory for both IDEA and Maven/JAR launches.
                return candidate.getParent().resolve("data");
            }
        }
        return directory.resolve("data");
    }
}
