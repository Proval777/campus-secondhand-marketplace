package com.campus.market;

import com.campus.market.config.MarketDataDirectory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.assertj.core.api.Assertions.assertThat;

class MarketDataDirectoryTest {
    @TempDir Path directory;

    @Test void ideClassesAndPackagedJarUseTheSameDataDirectory() throws Exception {
        Path backend = directory.resolve("backend");
        Path project = Files.createDirectories(backend.resolve("java333"));
        Files.createFile(project.resolve("pom.xml"));
        Path classes = Files.createDirectories(project.resolve("target/classes"));
        assertThat(MarketDataDirectory.resolve(classes)).isEqualTo(backend.resolve("data"));
        assertThat(MarketDataDirectory.resolve(project.resolve("target"))).isEqualTo(backend.resolve("data"));
    }

    @Test void deployedJarKeepsDataBesideTheApplication() {
        Path deployed = directory.resolve("release");
        assertThat(MarketDataDirectory.resolve(deployed)).isEqualTo(deployed.resolve("data"));
    }
}
