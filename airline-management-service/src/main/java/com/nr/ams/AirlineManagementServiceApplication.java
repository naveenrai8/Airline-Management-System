package com.nr.ams;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class AirlineManagementServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(AirlineManagementServiceApplication.class, args);
	}

}
