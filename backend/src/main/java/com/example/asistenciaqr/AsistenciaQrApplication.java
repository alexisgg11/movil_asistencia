package com.example.asistenciaqr;

import com.example.asistenciaqr.application.AccessService;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class AsistenciaQrApplication {
    public static void main(String[] args) {
        SpringApplication.run(AsistenciaQrApplication.class, args);
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    ApplicationRunner prepareAdministrator(AccessService access, @Value("${ADMIN_DNI:}") String dni,
                                           @Value("${ADMIN_NAME:}") String name,
                                           @Value("${ADMIN_PASSWORD:}") String password) {
        return args -> access.bootstrap(dni, name, password);
    }
}
