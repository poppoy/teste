package com.baiaaquarios;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class BaiaAquariosApplication {
    public static void main(String[] args) {
        SpringApplication.run(BaiaAquariosApplication.class, args);
    }
}
