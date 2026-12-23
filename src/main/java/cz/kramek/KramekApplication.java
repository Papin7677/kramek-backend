package cz.kramek;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
@EnableAsync                    // event listeners (emails, packets) run off the request thread
public class KramekApplication {

    public static void main(String[] args) {
        SpringApplication.run(KramekApplication.class, args);
    }

}
