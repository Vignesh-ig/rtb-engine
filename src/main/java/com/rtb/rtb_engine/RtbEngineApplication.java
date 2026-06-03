package com.rtb.rtb_engine;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Contact;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@OpenAPIDefinition(
        info = @Info(
                title = "RTB Engine API",
                version = "1.0",
                description = "Real-Time Bidding Engine — OpenRTB 2.x compliant. " +
                        "Implements Impression Publisher, DSP Bidder Simulation, " +
                        "Timed-Window Auction (100ms), Win Notice, and Auction Log APIs.",
                contact = @Contact(name = "RTB Engine", url = "http://localhost:8081/swagger-ui.html")))
public class RtbEngineApplication {

    public static void main(String[] args) {
        SpringApplication.run(RtbEngineApplication.class, args);
    }
}
