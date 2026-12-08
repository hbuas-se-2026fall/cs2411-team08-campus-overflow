package com.campusoverflow.ai.infrastructure.persistence;

import com.campusoverflow.ai.domain.Material;
import com.campusoverflow.ai.domain.MaterialRepository;
import com.campusoverflow.ai.domain.MaterialStatus;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/** MaterialRepository 的 JPA 实现。 */
@Repository
public class MaterialRepositoryAdapter implements MaterialRepository {

    private final MaterialJpaRepository jpa;

    public MaterialRepositoryAdapter(MaterialJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Material save(Material material) {
        MaterialJpaEntity saved = jpa.saveAndFlush(MaterialJpaEntity.from(material));
        return Material.reconstitute(saved.getId(), saved.getCourseId(), saved.getTitle(),
                saved.getContentType(), saved.getStoragePath(), saved.getUploaderId(),
                saved.getVersionNo(), saved.getSourceHash(), saved.getReplacesId(),
                MaterialStatus.valueOf(saved.getStatus()), saved.getValidFrom(), saved.getValidTo(),
                saved.getCreatedAt());
    }

    @Override
    public Optional<Material> findById(long id) {
        return jpa.findById(id).map(MaterialJpaEntity::toDomain);
    }

    @Override
    public PageResult<Material> findByCourse(long courseId, PageRequest page) {
        var pageable = org.springframework.data.domain.PageRequest.of(page.page() - 1, page.size());
        List<Material> items = jpa.findByCourseIdOrderByIdDesc(courseId, pageable).stream()
                .map(MaterialJpaEntity::toDomain).toList();
        return new PageResult<>(items, jpa.countByCourseId(courseId), page.page(), page.size());
    }

    @Override
    public List<Material> findUsableByCourse(long courseId) {
        return jpa.findUsable(courseId, List.of(MaterialStatus.READY.name(), MaterialStatus.PUBLISHED.name()))
                .stream().map(MaterialJpaEntity::toDomain).toList();
    }

    @Override
    public Optional<Material> findActiveByCourseAndTitle(long courseId, String title) {
        return jpa.findActiveByTitle(courseId, title).stream()
                .findFirst().map(MaterialJpaEntity::toDomain);
    }
}
