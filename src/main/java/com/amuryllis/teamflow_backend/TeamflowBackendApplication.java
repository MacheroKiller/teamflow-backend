package com.amuryllis.teamflow_backend;

import com.amuryllis.teamflow_backend.account.ResetPassword;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class TeamflowBackendApplication {

	public static void main(String[] args) {
		if (args.length > 0 && args[0].equals(ResetPassword.COMMAND)) {
			System.exit(ResetPassword.run(args));
		}
		SpringApplication.run(TeamflowBackendApplication.class, args);
	}

}
