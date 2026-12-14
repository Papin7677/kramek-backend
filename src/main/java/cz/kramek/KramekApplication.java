package cz.kramek;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class KramekApplication {

    public static void main(String[] args) {
        SpringApplication.run(KramekApplication.class, args);
    }

}
