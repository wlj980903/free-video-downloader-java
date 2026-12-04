package com.saveany;

import com.saveany.config.SaveAnyProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
@EnableConfigurationProperties(SaveAnyProperties.class)
public class SaveAnyApplication {

    public static void main(String[] args) {
        ConsoleEncoding.applyIfNeeded();
        DotEnvLoader.loadOptional(".env");
        SpringApplication.run(SaveAnyApplication.class, args);
    }
}
