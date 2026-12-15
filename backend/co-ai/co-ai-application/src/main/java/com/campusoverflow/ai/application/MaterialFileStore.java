package com.campusoverflow.ai.application;

/**
 * 资料二进制受控存储端口：把浏览器上传的文件字节交给受控存储（Python ai-service 的
 * MATERIAL_STORAGE_PATH 目录），由服务端生成安全文件名并返回内容摘要。
 * Java 只登记元数据，不自行拼装存储路径，避免路径穿越。
 */
public interface MaterialFileStore {

    StoredFile store(byte[] content, String originalFilename);

    /** @param storagePath 受控目录内的服务端文件名；@param sourceHash SHA-256；@param contentType MIME 类型。 */
    record StoredFile(String storagePath, String sourceHash, String contentType) {
    }
}
