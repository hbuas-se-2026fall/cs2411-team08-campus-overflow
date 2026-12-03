package com.campusoverflow.ai.infrastructure.http;

import com.campusoverflow.ai.application.AiInferenceClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** AiInferenceClient 的 REST 实现：POST &lt;ai-service&gt;/ai-runs，带内部令牌（E8）。 */
@Component
public class AiInferenceClientAdapter implements AiInferenceClient {

    private final RestClient client;
    private final String internalToken;

    public AiInferenceClientAdapter(@Value("${co.ai.inference.base-url:http://localhost:8000}") String baseUrl,
                                    @Value("${co.security.internal-token:dev-internal-token}") String internalToken) {
        this.internalToken = internalToken;
        this.client = RestClient.builder().baseUrl(baseUrl).build();
    }

    @Override
    public void dispatch(long runId, long questionId, long courseId, long questionVersion, long actorId,
                         String questionTitle) {
        client.post().uri("/ai-runs")
                .header("X-Internal-Token", internalToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new DispatchBody(runId, questionId, courseId, questionVersion, actorId, questionTitle))
                .retrieve()
                .toBodilessEntity();
    }

    record DispatchBody(long runId, long questionId, long courseId, long questionVersion,
                        long actorId, String questionTitle) {
    }
}
