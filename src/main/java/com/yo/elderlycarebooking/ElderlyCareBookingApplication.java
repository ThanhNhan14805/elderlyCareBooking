package com.yo.elderlycarebooking;

import com.yo.elderlycarebooking.config.AppJwtProperties;
import com.yo.elderlycarebooking.config.AppPaymentProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties({AppJwtProperties.class, AppPaymentProperties.class})
public class ElderlyCareBookingApplication {

    public static void main(String[] args) {
        SpringApplication.run(ElderlyCareBookingApplication.class, args);
    }
}
