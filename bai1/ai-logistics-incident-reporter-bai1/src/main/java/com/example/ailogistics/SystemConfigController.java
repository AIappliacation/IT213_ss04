package com.example.ailogistics;

import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/incident")
public class SystemConfigController {

    private final Environment environment;

    public SystemConfigController(Environment environment) {
        this.environment = environment;
    }

    @GetMapping("/config")
    public Map<String, Object> config() {
        String[] activeProfiles = environment.getActiveProfiles();
        String profile = activeProfiles.length > 0 ? activeProfiles[0] : "default";

        String model;
        String provider;

        if ("cloud".equals(profile)) {
            provider = "OpenRouter";
            model = environment.getProperty(
                    "spring.ai.openai.chat.options.model",
                    "unknown"
            );
        } else {
            provider = "Ollama";
            model = environment.getProperty(
                    "spring.ai.ollama.chat.options.model",
                    "unknown"
            );
        }

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("application", environment.getProperty("spring.application.name"));
        response.put("activeProfile", profile);
        response.put("provider", provider);
        response.put("model", model);

        return response;
    }
}
