package com.teachingassistant;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling // the Sunday parent update (agent.WeeklyParentUpdate)
public class Application {

	public static void main(String[] args) {
		SpringApplication.run(Application.class, args);
	}
}
