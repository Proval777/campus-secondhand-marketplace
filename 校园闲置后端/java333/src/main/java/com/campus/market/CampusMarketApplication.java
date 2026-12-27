package com.campus.market;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.system.ApplicationHome;
import com.campus.market.config.MarketDataDirectory;
import java.util.Map;

@MapperScan("com.campus.market.mapper")
@SpringBootApplication
public class CampusMarketApplication {
    public static void main(String[] args) {
        var application = new SpringApplication(CampusMarketApplication.class);
        var home = new ApplicationHome(CampusMarketApplication.class);
        String dataDirectory = MarketDataDirectory.resolve(home.getDir().toPath()).toString().replace('\\', '/');
        application.setDefaultProperties(Map.of("app.data-dir", dataDirectory));
        application.run(args);
    }
}
