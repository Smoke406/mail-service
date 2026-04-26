package ru.diplom.pochta.protocol;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class ProtocolGatewayServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(ProtocolGatewayServiceApplication.class, args);
    }
}
