package com.pawneighbors.foster.assistant.client;

import static org.assertj.core.api.Assertions.assertThat;

import com.pawneighbors.foster.assistant.model.AssistantTypes.Failure;
import com.pawneighbors.foster.assistant.model.AssistantTypes.FaqMode;
import com.pawneighbors.foster.assistant.model.AssistantTypes.Knowledge;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class DeepSeekAssistantModelTest {
    @Test
    void reportsMissingConfigurationWithoutProviderAndDoesNotPrintCredentials() {
        var properties = new AssistantProperties("", "deepseek-chat", "internal-test-value",
                Duration.ofSeconds(8), true, Duration.ofDays(7), FaqMode.RULE_ONLY);
        var model = new DeepSeekAssistantModel(properties);
        assertThat(model.configured()).isFalse();
        assertThat(model.selectAnswer(List.of(new Knowledge(1, "寄养", "常见问题", "标准答复", null, true, null))).failure())
                .isEqualTo(Failure.MODEL_NOT_CONFIGURED);
        assertThat(properties.toString()).doesNotContain("internal-test-value");
    }
}
