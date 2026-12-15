package com.campusoverflow.ai.infrastructure.http;

import com.campusoverflow.ai.application.MaterialFileStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/** MaterialFileStore 的 REST 实现：把文件流交给 Python 受控存储端点，带内部令牌（E8）。 */
@Component
public class MaterialFileStoreAdapter implements MaterialFileStore {

    private final RestClient client;
    private final String internalToken;

    public MaterialFileStoreAdapter(@Value("${co.ai.inference.base-url:http://localhost:8000}") String baseUrl,
                                    @Value("${co.security.internal-token:dev-internal-token}") String internalToken) {
        this.internalToken = internalToken;
        // 与 AiInferenceClientAdapter 一致：强制 HTTP/1.1，避免明文端点 h2c 升级被 uvicorn 拒绝。
        this.client = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(new org.springframework.http.client.SimpleClientHttpRequestFactory())
                .build();
    }

    @Override
    public StoredFile store(byte[] content, String originalFilename) {
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return originalFilename == null ? "material" : originalFilename;
            }
        });
        StoredFileResponse response = client.post()
                .uri("/internal/materials/files")
                .header("X-Internal-Token", internalToken)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(body)
                .retrieve()
                .body(StoredFileResponse.class);
        if (response == null || response.storagePath() == null || response.storagePath().isBlank()) {
            throw new IllegalStateException("受控存储返回的文件名无效");
        }
        return new StoredFile(response.storagePath(), response.sourceHash(),
                response.contentType() == null ? "application/octet-stream" : response.contentType());
    }

    private record StoredFileResponse(String storagePath, String sourceHash, String contentType) {
    }
}
