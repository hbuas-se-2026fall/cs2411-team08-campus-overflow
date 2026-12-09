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
        // 强制 HTTP/1.1：JDK HttpClient 默认对明文端点发起 h2c 升级，uvicorn 会拒绝
        // （B09 联调修复："Unsupported upgrade request" → 400 Invalid HTTP request）
        this.client = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(new org.springframework.http.client.SimpleClientHttpRequestFactory())
                .build();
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

    @Override
    public void dispatchIngest(long materialId, long courseId, String storagePath) {
        dispatchIngest(materialId, courseId, storagePath, 1, null);
    }

    @Override
    public void dispatchIngest(long materialId, long courseId, String storagePath,
                               int versionNo, String sourceHash) {
        client.post().uri("/internal/materials/ingest")
                .header("X-Internal-Token", internalToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new IngestBody(materialId, courseId, storagePath, versionNo, sourceHash))
                .retrieve()
                .toBodilessEntity();
    }

    @Override
    public void disposeIngest(long materialId, long courseId) {
        client.post().uri("/internal/materials/{id}/dispose", materialId)
                .header("X-Internal-Token", internalToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new DisposeBody(courseId))
                .retrieve()
                .toBodilessEntity();
    }

    record DispatchBody(long runId, long questionId, long courseId, long questionVersion,
                        long actorId, String questionTitle) {
    }

    record IngestBody(long materialId, long courseId, String storagePath,
                      int materialVersion, String sourceHash) {
    }

    record DisposeBody(long courseId) {
    }
}
