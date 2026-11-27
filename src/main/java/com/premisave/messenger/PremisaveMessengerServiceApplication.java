package com.premisave.messenger;

import com.premisave.messenger.settings.RuntimeSettingsBootListener;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableAsync;

import io.github.cdimascio.dotenv.Dotenv;


@SpringBootApplication
@EnableFeignClients
@EnableAsync
public class PremisaveMessengerServiceApplication {

	public static void main(String[] args) {
		Dotenv dotenv = Dotenv.configure()
                .ignoreIfMissing()
                .load();

        dotenv.entries().forEach(entry ->
                System.setProperty(entry.getKey(), entry.getValue()));
		SpringApplication application = new SpringApplication(PremisaveMessengerServiceApplication.class);
		// Puts the settings saved from the admin screens in front of .env before any bean is built.
		application.addListeners(new RuntimeSettingsBootListener());
		application.run(args);
		System.out.println("Premisave Messenger Service started successfully!");
	}

}
