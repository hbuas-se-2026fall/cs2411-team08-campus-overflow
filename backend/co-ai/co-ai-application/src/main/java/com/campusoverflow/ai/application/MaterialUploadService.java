package com.campusoverflow.ai.application;

import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.security.Actor;
import org.springframework.stereotype.Service;

/**
 * 教师端资料上传用例（B15）：接收原始文件字节 → 受控存储落盘 → 注册资料版本 → 派发解析入库。
 * 后缀白名单与大小上限在此先做一次前置校验，Python 入库前会再校验一遍（双保险）。
 */
@Service
public class MaterialUploadService {

    private static final int MAX_BYTES = 20 * 1024 * 1024;

    private final MaterialService materials;
    private final MaterialFileStore files;
    private final AiInferenceClient inference;

    public MaterialUploadService(MaterialService materials, MaterialFileStore files, AiInferenceClient inference) {
        this.materials = materials;
        this.files = files;
        this.inference = inference;
    }

    /** 上传并注册课程资料，返回新建资料视图；派发失败时置 FAILED 并原样抛出。 */
    public MaterialView upload(Actor actor, long courseId, String title,
                               String originalFilename, byte[] content) {
        // 先校验课程管理权限：越权请求不得触发写盘，避免产生无人认领的孤儿文件。
        materials.requireManageable(actor, courseId);
        if (content == null || content.length == 0) {
            throw new BusinessRuleException("AI-4015", "资料文件不能为空");
        }
        if (content.length > MAX_BYTES) {
            throw new BusinessRuleException("AI-4015", "资料文件超过 20MB 上限");
        }
        String suffix = suffixOf(originalFilename);
        if (!suffix.equals(".md") && !suffix.equals(".markdown") && !suffix.equals(".doc")
                && !suffix.equals(".docx")) {
            throw new BusinessRuleException("AI-4015",
                    "仅支持 Markdown（.md/.markdown）与 Word（.doc/.docx）格式");
        }

        MaterialFileStore.StoredFile stored = files.store(content, originalFilename);
        MaterialView view = materials.upload(actor, courseId, title, stored.contentType(),
                stored.storagePath(), stored.sourceHash());
        try {
            inference.dispatchIngest(view.id(), courseId, stored.storagePath(),
                    view.versionNo(), stored.sourceHash());
        } catch (RuntimeException e) {
            materials.markFailed(view.id());
            throw e;
        }
        return view;
    }

    private static String suffixOf(String filename) {
        if (filename == null) {
            return "";
        }
        int dot = filename.lastIndexOf('.');
        return dot < 0 ? "" : filename.substring(dot).toLowerCase(java.util.Locale.ROOT);
    }
}
