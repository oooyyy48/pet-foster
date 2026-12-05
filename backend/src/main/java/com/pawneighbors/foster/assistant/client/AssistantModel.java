package com.pawneighbors.foster.assistant.client;

import com.pawneighbors.foster.assistant.model.AssistantTypes.Failure;
import com.pawneighbors.foster.assistant.model.AssistantTypes.Knowledge;
import java.util.List;

public interface AssistantModel {
    boolean configured();
    String modelId();
    Selection selectAnswer(List<Knowledge> candidates);

    record Selection(Long knowledgeId, Failure failure) {
    }
}
