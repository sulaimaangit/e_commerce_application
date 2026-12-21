package com.example.auth_service;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.example.auth_service.entity.UserAuth;
import com.example.auth_service.repository.AuthRepo;

@SpringBootApplication
@org.springframework.scheduling.annotation.EnableScheduling
public class AuthServiceApplication {
	@Bean
	CommandLineRunner bootstrapAdmin(AuthRepo repo, PasswordEncoder encoder,
			@Value("${app.bootstrap-admin.email:}") String email,
			@Value("${app.bootstrap-admin.password:}") String password) {
		return args -> {
			if (email != null && !email.isBlank() && password != null && password.length() >= 8 && !repo.existsByEmail(email.trim().toLowerCase())) {
				UserAuth admin = new UserAuth(); admin.setName("Administrator"); admin.setEmail(email.trim().toLowerCase());
				admin.setPassword(encoder.encode(password)); admin.setRole("ROLE_ADMIN"); admin.markEmailVerified(); repo.save(admin);
			}
		};
	}

	public static void main(String[] args) {
		SpringApplication.run(AuthServiceApplication.class, args);
	}

}
