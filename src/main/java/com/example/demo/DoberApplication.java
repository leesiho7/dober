package com.example.demo;

import com.example.demo.config.RequiredEnvironmentCheck;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class DoberApplication {

	public static void main(String[] args) {
		SpringApplication application = new SpringApplication(DoberApplication.class);
		application.addListeners(new RequiredEnvironmentCheck());
		application.run(args);
	}

}
