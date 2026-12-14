package cz.kramek;

import org.springframework.boot.SpringApplication;

public class TestKramekApplication {

	public static void main(String[] args) {
		SpringApplication.from(KramekApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
