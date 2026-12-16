package com.eecs3311.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import com.eecs3311.backend.ai.AiSettings;

@SpringBootApplication
@EnableConfigurationProperties(AiSettings.class)
public class BackendApplication {
    public static void main(String[] args) {
        if (args.length == 1 && "--eval-session".equals(args[0])) {
            com.eecs3311.backend.evaluation.EvalSession.main(args);
            return;
        }
        SpringApplication.run(BackendApplication.class, args);
    }
}
