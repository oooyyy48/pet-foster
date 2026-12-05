package com.pawneighbors.foster.assistant.client;

import com.pawneighbors.foster.assistant.model.AssistantTypes.FaqMode;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("foster.assistant")
public record AssistantProperties(String baseUrl, String model, String apiKey, Duration modelTimeout,
                                  boolean checkpointCreateTables, Duration checkpointRetention, FaqMode faqMode) {
    @Override
    public String toString() {
        return "AssistantProperties[modelTimeout=" + modelTimeout + ", checkpointRetention=" + checkpointRetention + "]";
    }
}
