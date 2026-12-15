package com.campusoverflow.ai.interfaces;

import com.campusoverflow.ai.application.AiInferenceClient;
import com.campusoverflow.ai.application.MaterialService;
import com.campusoverflow.ai.application.MaterialUploadService;
import com.campusoverflow.ai.application.MaterialView;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import com.campusoverflow.shared.security.Actor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;

/** 课程资料 REST 端点（默认 authenticated；细粒度授权在应用层做）。 */
@Tag(name = "课程资料 Course Materials")
@RestController
public class MaterialController {

    private final MaterialService materials;
    private final AiInferenceClient inference;
    private final MaterialUploadService uploads;

    public MaterialController(MaterialService materials, AiInferenceClient inference,
                              MaterialUploadService uploads) {
        this.materials = materials;
        this.inference = inference;
        this.uploads = uploads;
    }

    @Operation(summary = "教师端上传资料文件（Markdown/Word）：写入受控存储并注册、派发解析")
    @PostMapping(value = "/api/v1/courses/{courseId}/materials/upload",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, Object>> uploadFile(@Parameter(hidden = true) Actor actor,
                                                          @PathVariable long courseId,
                                                          @RequestPart("file") MultipartFile file,
                                                          @RequestParam("title") String title) throws IOException {
        MaterialView view = uploads.upload(actor, courseId, title,
                file.getOriginalFilename(), file.getBytes());
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "id", view.id(),
                "title", view.title(),
                "status", view.status()));
    }

    @Operation(summary = "注册资料版本（元数据；二进制另行走受控存储）")
    @PostMapping("/api/v1/courses/{courseId}/materials")
    public ResponseEntity<Map<String, Long>> upload(@Parameter(hidden = true) Actor actor,
                                                     @PathVariable long courseId,
                                                     @RequestBody UploadRequest req) {
        MaterialView view = materials.upload(actor, courseId, req.title(), req.contentType(), req.storagePath(),
                req.sourceHash());
        // 事务已提交后异步派发 Python 解析入库（B09 联调补齐）；派发失败置 FAILED 并原样抛出
        try {
            inference.dispatchIngest(view.id(), courseId, req.storagePath(), view.versionNo(), view.sourceHash());
        } catch (RuntimeException e) {
            materials.markFailed(view.id());
            throw e;
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", view.id()));
    }

    @Operation(summary = "课程资料列表")
    @GetMapping("/api/v1/courses/{courseId}/materials")
    public PageResult<MaterialView> list(@Parameter(hidden = true) Actor actor,
                                         @PathVariable long courseId,
                                         @RequestParam(defaultValue = "1") int page,
                                         @RequestParam(defaultValue = "20") int size) {
        return materials.list(actor, courseId, new PageRequest(page, size));
    }

    @Operation(summary = "资料详情")
    @GetMapping("/api/v1/materials/{id}")
    public MaterialView get(@Parameter(hidden = true) Actor actor, @PathVariable long id) {
        return materials.get(actor, id);
    }

    @Operation(summary = "为资料创建新版本（教师/管理员；旧版本在处理期间继续有效）")
    @PostMapping("/api/v1/materials/{id}/versions")
    public ResponseEntity<Map<String, Long>> createVersion(@Parameter(hidden = true) Actor actor,
                                                           @PathVariable long id,
                                                           @RequestBody VersionRequest req) {
        MaterialView view = materials.createVersion(actor, id, req.contentType(), req.storagePath(), req.sourceHash());
        try {
            inference.dispatchIngest(view.id(), view.courseId(), req.storagePath(),
                    view.versionNo(), view.sourceHash());
        } catch (RuntimeException e) {
            materials.markFailed(view.id());
            throw e;
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", view.id()));
    }

    @Operation(summary = "发布资料（教师/管理员）")
    @PostMapping("/api/v1/materials/{id}/publish")
    public void publish(@Parameter(hidden = true) Actor actor, @PathVariable long id) {
        materials.publish(actor, id);
    }

    @Operation(summary = "停用资料（教师/管理员）")
    @PostMapping("/api/v1/materials/{id}/disable")
    public void disable(@Parameter(hidden = true) Actor actor, @PathVariable long id) {
        materials.disable(actor, id);
    }

    public record UploadRequest(@NotBlank String title, @NotBlank String contentType,
                                @NotBlank String storagePath, String sourceHash) {

        /** 兼容旧调用：无来源哈希。 */
        public UploadRequest(String title, String contentType, String storagePath) {
            this(title, contentType, storagePath, null);
        }
    }

    public record VersionRequest(@NotBlank String contentType, @NotBlank String storagePath, String sourceHash) {
    }
}
