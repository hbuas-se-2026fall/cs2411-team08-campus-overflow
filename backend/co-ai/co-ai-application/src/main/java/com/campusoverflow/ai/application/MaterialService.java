package com.campusoverflow.ai.application;

import com.campusoverflow.ai.domain.Material;
import com.campusoverflow.ai.domain.MaterialRepository;
import com.campusoverflow.identity.api.IdentityApi;
import com.campusoverflow.shared.domain.ConflictException;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import com.campusoverflow.shared.security.Actor;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 用例：课程资料入库（B08）。Java 是业务主脑——负责鉴权、状态机与持久化；
 * 解析/分块/embedding 由 Python 侧执行，完成后回调本服务的 markReady/markFailed。
 */
@Service
public class MaterialService {

    private final MaterialRepository materials;
    private final IdentityApi identity;
    private final ChunkIngestPort chunkIngest;
    private final Clock clock;

    public MaterialService(MaterialRepository materials, IdentityApi identity,
                           ChunkIngestPort chunkIngest, Clock clock) {
        this.materials = materials;
        this.identity = identity;
        this.chunkIngest = chunkIngest;
        this.clock = clock;
    }

    /** 注册资料版本（二进制已由受控存储落盘，此处登记元数据）。课程教师/管理员可操作。 */
    @Transactional
    public MaterialView upload(Actor actor, long courseId, String title, String contentType, String storagePath) {
        requireManageable(actor, courseId);
        materials.findActiveByCourseAndTitle(courseId, title)
                .ifPresent(m -> {
                    throw new ConflictException("AI-4005", "该课程已存在同名有效资料");
                });
        Material saved = materials.save(
                Material.upload(0, courseId, title, contentType, storagePath, actor.userId(), clock.instant()));
        return toView(saved);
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

    /** 发布：仅教师/管理员，READY → PUBLISHED。 */
    @Transactional
    public void publish(Actor actor, long materialId) {
        Material m = requireMaterial(materialId);
        requireManageable(actor, m.courseId());
        m.publish();
        materials.save(m);
    }

    /** 停用：仅教师/管理员，使来源立即可用于新回答。 */
    @Transactional
    public void disable(Actor actor, long materialId) {
        Material m = requireMaterial(materialId);
        requireManageable(actor, m.courseId());
        m.disable();
        materials.save(m);
    }

    /** 供 Python 入库回调使用：取某课程可作为证据来源的资料（内部调用，经内部令牌守护）。 */
    @Transactional(readOnly = true)
    public List<MaterialView> usableByCourse(long courseId) {
        return materials.findUsableByCourse(courseId).stream().map(MaterialService::toView).toList();
    }

    /**
     * B09 打通 B08 缺口：Python 分块后回调登记 ai_chunk（引用校验与 load_chunk 的真相源），
     * 返回自增块 ID（与入参顺序一致），Python 将其写入 Qdrant payload 供引用对应。
     */
    @Transactional
    public List<Long> replaceChunks(long materialId, List<ChunkMeta> chunks) {
        Material material = requireMaterial(materialId);
        return chunkIngest.replaceChunks(materialId, material.courseId(), chunks);
    }

    private Material requireMaterial(long id) {
        return materials.findById(id)
                .orElseThrow(() -> new com.campusoverflow.shared.domain.NotFoundException("AI-4006", "资料不存在"));
    }

    private void requireManageable(Actor actor, long courseId) {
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
                m.status().name(), m.uploaderId(), m.createdAt());
    }
}
