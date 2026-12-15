package com.campusoverflow.ai.application;

import com.campusoverflow.ai.domain.DefaultSourceUsagePolicy;
import com.campusoverflow.ai.domain.Material;
import com.campusoverflow.ai.domain.MaterialRepository;
import com.campusoverflow.ai.domain.SourceUsagePolicy;
import com.campusoverflow.identity.api.IdentityApi;
import com.campusoverflow.shared.domain.ConflictException;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import com.campusoverflow.shared.security.Actor;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.logging.Logger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 用例：课程资料入库（B08/B10-1）。Java 是业务主脑——负责鉴权、版本状态机、来源许可与持久化；
 * 解析/分块/embedding 由 Python 侧执行，完成后回调本服务的 markReady/markFailed。
 */
@Service
public class MaterialService {

    private static final Logger log = Logger.getLogger(MaterialService.class.getName());

    private final MaterialRepository materials;
    private final IdentityApi identity;
    private final ChunkIngestPort chunkIngest;
    private final Clock clock;
    private final SourceUsagePolicy sourcePolicy = new DefaultSourceUsagePolicy();
    private final AiInferenceClient inference;
    private final SourceInvalidationPort sourceInvalidation;

    /** 兼容旧调用的构造器（测试桩使用默认来源策略、无 Qdrant 清理通道、无来源失效钩子）。 */
    public MaterialService(MaterialRepository materials, IdentityApi identity,
                           ChunkIngestPort chunkIngest, Clock clock) {
        this(materials, identity, chunkIngest, clock, null, NO_OP_INVALIDATION);
    }

    /** 兼容 B10-1 调用的构造器（无来源失效钩子）。 */
    public MaterialService(MaterialRepository materials, IdentityApi identity,
                           ChunkIngestPort chunkIngest, Clock clock, AiInferenceClient inference) {
        this(materials, identity, chunkIngest, clock, inference, NO_OP_INVALIDATION);
    }

    @Autowired
    public MaterialService(MaterialRepository materials, IdentityApi identity,
                           ChunkIngestPort chunkIngest, Clock clock, AiInferenceClient inference,
                           SourceInvalidationPort sourceInvalidation) {
        this.materials = materials;
        this.identity = identity;
        this.chunkIngest = chunkIngest;
        this.clock = clock;
        this.inference = inference;
        this.sourceInvalidation = sourceInvalidation;
    }

    private static final SourceInvalidationPort NO_OP_INVALIDATION = (materialId, courseId, now) -> { };

    /** 注册资料版本（二进制已由受控存储落盘，此处登记元数据）。课程教师/管理员可操作。 */
    @Transactional
    public MaterialView upload(Actor actor, long courseId, String title, String contentType, String storagePath) {
        return upload(actor, courseId, title, contentType, storagePath, null);
    }

    /** B10-1：上传可带来源哈希（内容摘要由调用方/Python 计算；可为空）。 */
    @Transactional
    public MaterialView upload(Actor actor, long courseId, String title, String contentType,
                               String storagePath, String sourceHash) {
        requireManageable(actor, courseId);
        materials.findActiveByCourseAndTitle(courseId, title)
                .ifPresent(m -> {
                    throw new ConflictException("AI-4005", "该课程已存在同名有效资料");
                });
        Material saved = materials.save(Material.upload(0, courseId, title, contentType, storagePath,
                actor.userId(), 1, sourceHash, 0, clock.instant()));
        return toView(saved);
    }

    /** B10-1：为已有资料派生新版本；旧版本在处理期间继续有效。 */
    @Transactional
    public MaterialView createVersion(Actor actor, long materialId, String contentType,
                                      String storagePath, String sourceHash) {
        Material current = requireMaterial(materialId);
        requireManageable(actor, current.courseId());
        Material next = materials.save(current.newVersion(0, storagePath, sourceHash, clock.instant()));
        return toView(next);
    }

    @Transactional(readOnly = true)
    public PageResult<MaterialView> list(Actor actor, long courseId, PageRequest page) {
        requireMember(actor, courseId);
        return materials.findByCourse(courseId, page).map(MaterialService::toView);
    }

    @Transactional(readOnly = true)
    public MaterialView get(Actor actor, long materialId) {
        Material m = requireMaterial(materialId);
        requireMember(actor, m.courseId());
        return toView(m);
    }

    /** Python 解析完成时回调：UPLOADED/FAILED → PROCESSING → READY。 */
    @Transactional
    public void markReady(long materialId) {
        Material m = requireMaterial(materialId);
        m.startProcessing();
        m.markReady();
        materials.save(m);
    }

    /** Python 解析失败时回调。 */
    @Transactional
    public void markFailed(long materialId) {
        Material m = requireMaterial(materialId);
        m.startProcessing();
        m.markFailed();
        materials.save(m);
    }

    /** 发布：仅教师/管理员，READY → PUBLISHED；若派生自旧版本则原子令旧版本失效。 */
    @Transactional
    public void publish(Actor actor, long materialId) {
        Material m = requireMaterial(materialId);
        requireManageable(actor, m.courseId());
        sourcePolicy.assertAllowed(SourceUsagePolicy.Usage.PUBLISH, m);
        if (m.replacesId() > 0) {
            Material previous = requireMaterial(m.replacesId());
            Instant now = clock.instant();
            m.publishReplacing(previous, now);
            materials.save(previous);
            dispose(previous);
            // B10-3：旧版本来源失效 → 为引用它的已发布答案生成 SOURCE_INVALID 复核任务
            sourceInvalidation.onMaterialInvalidated(previous.id(), previous.courseId(), now);
        } else {
            m.publish();
        }
        materials.save(m);
    }

    /** 停用：仅教师/管理员；立即使来源失效并清理向量。 */
    @Transactional
    public void disable(Actor actor, long materialId) {
        Material m = requireMaterial(materialId);
        requireManageable(actor, m.courseId());
        sourcePolicy.assertAllowed(SourceUsagePolicy.Usage.READ_STUDENT, m);
        Instant now = clock.instant();
        m.disable(now);
        materials.save(m);
        dispose(m);
        // B10-3：来源失效 → 为引用它的已发布答案生成 SOURCE_INVALID 复核任务
        sourceInvalidation.onMaterialInvalidated(m.id(), m.courseId(), now);
    }

    /** 供 Python 入库回调使用：取某课程可作为证据来源的资料（内部调用，经内部令牌守护）。 */
    @Transactional(readOnly = true)
    public List<MaterialView> usableByCourse(long courseId) {
        return materials.findUsableByCourse(courseId).stream()
                .filter(Material::isUsable)
                .map(MaterialService::toView)
                .toList();
    }

    /** B09 原签名：登记分块（兼容已有调用）。 */
    @Transactional
    public List<Long> replaceChunks(long materialId, List<ChunkMeta> chunks) {
        Material material = requireMaterial(materialId);
        return replaceChunks(materialId, material.courseId(), 1, null, chunks);
    }

    /** B10-1：登记分块时写入版本与来源哈希。 */
    @Transactional
    public List<Long> replaceChunks(long materialId, long courseId, int versionNo,
                                    String sourceHash, List<ChunkMeta> chunks) {
        Material material = requireMaterial(materialId);
        return chunkIngest.replaceChunks(materialId, material.courseId(), versionNo, sourceHash, chunks);
    }

    /** 运维/Python 回调：仅清理向量，不改资料状态。 */
    public void disposeForMaintenance(long materialId, long courseId) {
        if (inference == null) {
            return;
        }
        try {
            inference.disposeIngest(materialId, courseId);
        } catch (RuntimeException e) {
            log.log(java.util.logging.Level.WARNING,
                    "运维清理 Qdrant 向量失败: material=" + materialId + ", course=" + courseId, e);
        }
    }

    private void dispose(Material material) {
        if (inference == null) {
            return;
        }
        try {
            inference.disposeIngest(material.id(), material.courseId());
        } catch (RuntimeException e) {
            // 状态真相源已提交；向量清理失败不回滚资料状态，由运维重试/定时任务兜底
            log.log(java.util.logging.Level.WARNING,
                    "清理 Qdrant 向量失败: material=" + material.id() + ", course=" + material.courseId(), e);
        }
    }

    private Material requireMaterial(long id) {
        return materials.findById(id)
                .orElseThrow(() -> new com.campusoverflow.shared.domain.NotFoundException("AI-4006", "资料不存在"));
    }

    /** 供文件上传用例在写盘前前置校验课程管理权限，避免越权请求产生孤儿文件。 */
    public void requireManageable(Actor actor, long courseId) {
        if (!actor.isAdmin() && !identity.canManageCourse(actor.userId(), courseId)) {
            throw new ForbiddenException("AI-4007", "无权管理该课程资料");
        }
    }

    private void requireMember(Actor actor, long courseId) {
        if (!actor.isAdmin() && !identity.isCourseMember(actor.userId(), courseId)) {
            throw new ForbiddenException("AI-4007", "非课程成员无权查看资料");
        }
    }

    private static MaterialView toView(Material m) {
        return new MaterialView(m.id(), m.courseId(), m.title(), m.contentType(),
                m.status().name(), m.uploaderId(), m.createdAt(), m.versionNo(),
                m.sourceHash(), m.replacesId(), m.validFrom(), m.validTo());
    }
}
