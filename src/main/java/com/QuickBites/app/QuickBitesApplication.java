package com.QuickBites.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import java.util.Map;

@SpringBootApplication
public class QuickBitesApplication {
	

	public static void main(String[] args) {
	
		SpringApplication app = new SpringApplication(QuickBitesApplication.class);
		app.setDefaultProperties(Map.of("spring.config.name", "quickbites-core"));
		app.run(args);

	}

}
