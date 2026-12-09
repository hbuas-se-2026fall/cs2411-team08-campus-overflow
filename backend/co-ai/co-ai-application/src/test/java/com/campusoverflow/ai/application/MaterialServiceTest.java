package com.campusoverflow.ai.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.ai.domain.Material;
import com.campusoverflow.ai.domain.MaterialRepository;
import com.campusoverflow.ai.domain.MaterialStatus;
import com.campusoverflow.identity.api.IdentityApi;
import com.campusoverflow.shared.domain.ConflictException;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import com.campusoverflow.shared.security.Actor;
import com.campusoverflow.shared.security.Role;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class MaterialServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-02T00:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final Actor TEACHER = new Actor(1, "老师", Role.TEACHER);
    private static final Actor STUDENT = new Actor(2, "学生", Role.STUDENT);
    private static final Actor ADMIN = new Actor(9, "管理员", Role.ADMIN);

    private static class InMemoryMaterials implements MaterialRepository {
        final Map<Long, Material> db = new HashMap<>();
        long seq = 1;

        @Override
        public Material save(Material m) {
            Material stored = m.id() > 0 ? m : Material.reconstitute(
                    seq++, m.courseId(), m.title(), m.contentType(), m.storagePath(),
                    m.uploaderId(), m.versionNo(), m.sourceHash(), m.replacesId(),
                    m.status(), m.validFrom(), m.validTo(), m.createdAt());
            db.put(stored.id(), stored);
            return stored;
        }

        @Override public Optional<Material> findById(long id) { return Optional.ofNullable(db.get(id)); }

        @Override
        public PageResult<Material> findByCourse(long courseId, PageRequest page) {
            List<Material> items = db.values().stream().filter(m -> m.courseId() == courseId).toList();
            return new PageResult<>(items, items.size(), page.page(), page.size());
        }

        @Override
        public List<Material> findUsableByCourse(long courseId) {
            return db.values().stream().filter(m -> m.courseId() == courseId && m.status().isUsableAsSource()).toList();
        }

        @Override
        public Optional<Material> findActiveByCourseAndTitle(long courseId, String title) {
            return db.values().stream()
                    .filter(m -> m.courseId() == courseId && m.title().equals(title)
                            && m.status() != MaterialStatus.DISABLED)
                    .findFirst();
        }
    }

    private static class StubIdentity implements IdentityApi {
        boolean canManage = true;
        boolean member = true;

        @Override public Optional<com.campusoverflow.identity.api.UserSummary> findUser(long id) { return Optional.empty(); }
        @Override public Map<Long, com.campusoverflow.identity.api.UserSummary> findUsers(java.util.Collection<Long> ids) { return Map.of(); }
        @Override public Optional<com.campusoverflow.identity.api.UserSummary> findByDisplayName(String n) { return Optional.empty(); }
        @Override public Optional<com.campusoverflow.identity.api.CourseSummary> findCourse(long id) { return Optional.empty(); }
        @Override public boolean canManageCourse(long userId, Long courseId) { return canManage; }
        @Override public boolean isCourseMember(long userId, long courseId) { return member; }
        @Override public List<Long> joinedCourseIds(long userId) { return List.of(); }
    }

    @Test
    void teacherCanUploadAndListIsMemberScoped() {
        InMemoryMaterials repo = new InMemoryMaterials();
        StubIdentity identity = new StubIdentity();
        MaterialService service = new MaterialService(repo, identity, (m, c, chunks) -> List.of(), CLOCK);

        var view = service.upload(TEACHER, 10, "讲义", "application/pdf", "/ai/m/1");
        assertThat(view.status()).isEqualTo("UPLOADED");
        assertThat(view.uploaderId()).isEqualTo(1L);
        assertThat(service.list(STUDENT, 10, new PageRequest(1, 20)).items()).hasSize(1);
    }

    @Test
    void duplicateUploadRejected() {
        InMemoryMaterials repo = new InMemoryMaterials();
        MaterialService service = new MaterialService(repo, new StubIdentity(), (m, c, chunks) -> List.of(), CLOCK);
        service.upload(TEACHER, 10, "讲义", "pdf", "/ai/m/1");
        assertThatThrownBy(() -> service.upload(TEACHER, 10, "讲义", "pdf", "/ai/m/2"))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void nonManagerCannotUpload() {
        StubIdentity identity = new StubIdentity();
        identity.canManage = false;
        MaterialService service = new MaterialService(new InMemoryMaterials(), identity, (m, c, chunks) -> List.of(), CLOCK);
        assertThatThrownBy(() -> service.upload(STUDENT, 10, "讲义", "pdf", "/p"))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void nonMemberCannotList() {
        StubIdentity identity = new StubIdentity();
        identity.member = false;
        MaterialService service = new MaterialService(new InMemoryMaterials(), identity, (m, c, chunks) -> List.of(), CLOCK);
        assertThatThrownBy(() -> service.list(STUDENT, 10, new PageRequest(1, 20)))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void callbacksDriveStatusAndUsableSources() {
        InMemoryMaterials repo = new InMemoryMaterials();
        MaterialService service = new MaterialService(repo, new StubIdentity(), (m, c, chunks) -> List.of(), CLOCK);
        long id = service.upload(TEACHER, 10, "讲义", "pdf", "/p").id();

        service.markReady(id);
        assertThat(repo.findById(id).orElseThrow().status()).isEqualTo(MaterialStatus.READY);
        assertThat(service.usableByCourse(10)).hasSize(1);

        service.publish(TEACHER, id);
        assertThat(repo.findById(id).orElseThrow().status()).isEqualTo(MaterialStatus.PUBLISHED);

        service.disable(TEACHER, id);
        assertThat(repo.findById(id).orElseThrow().status()).isEqualTo(MaterialStatus.DISABLED);
        assertThat(service.usableByCourse(10)).isEmpty();
    }

    @Test
    void failedCallbackAllowsRetry() {
        InMemoryMaterials repo = new InMemoryMaterials();
        MaterialService service = new MaterialService(repo, new StubIdentity(), (m, c, chunks) -> List.of(), CLOCK);
        long id = service.upload(TEACHER, 10, "讲义", "pdf", "/p").id();
        service.markFailed(id);
        assertThat(repo.findById(id).orElseThrow().status()).isEqualTo(MaterialStatus.FAILED);
        service.markReady(id);
        assertThat(repo.findById(id).orElseThrow().status()).isEqualTo(MaterialStatus.READY);
    }

    @Test
    void unknownMaterialThrows() {
        MaterialService service = new MaterialService(new InMemoryMaterials(), new StubIdentity(), (m, c, chunks) -> List.of(), CLOCK);
        assertThatThrownBy(() -> service.get(ADMIN, 999)).isInstanceOf(
                com.campusoverflow.shared.domain.NotFoundException.class);
    }

    @Test
    void newVersionKeepsOldUsableUntilPublish() {
        InMemoryMaterials repo = new InMemoryMaterials();
        MaterialService service = new MaterialService(repo, new StubIdentity(), (m, c, chunks) -> List.of(), CLOCK);
        long oldId = service.upload(TEACHER, 10, "讲义", "pdf", "/p1", "h1").id();
        service.markReady(oldId);
        service.publish(TEACHER, oldId);

        var next = service.createVersion(TEACHER, oldId, "pdf", "/p2", "h2");
        assertThat(next.versionNo()).isEqualTo(2);
        assertThat(next.replacesId()).isEqualTo(oldId);
        assertThat(repo.findById(oldId).orElseThrow().validTo()).isNull();
        // 新版本尚在 UPLOADED，不作为证据；旧版本继续有效
        assertThat(service.usableByCourse(10)).hasSize(1);

        service.markReady(next.id());
        service.publish(TEACHER, next.id());
        assertThat(repo.findById(oldId).orElseThrow().validTo()).isEqualTo(NOW);
        assertThat(service.usableByCourse(10)).hasSize(1);
    }

    @Test
    void disableExpiresSource() {
        InMemoryMaterials repo = new InMemoryMaterials();
        MaterialService service = new MaterialService(repo, new StubIdentity(), (m, c, chunks) -> List.of(), CLOCK);
        long id = service.upload(TEACHER, 10, "讲义", "pdf", "/p").id();
        service.markReady(id);
        service.disable(TEACHER, id);
        assertThat(repo.findById(id).orElseThrow().validTo()).isEqualTo(NOW);
        assertThat(service.usableByCourse(10)).isEmpty();
    }
}
