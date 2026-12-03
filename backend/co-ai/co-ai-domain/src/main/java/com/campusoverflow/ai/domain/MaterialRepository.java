package com.campusoverflow.ai.domain;

import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import java.util.Optional;

/** 资料持久化端口（领域层只认接口，JPA 实现在 infrastructure）。 */
public interface MaterialRepository {

    Material save(Material material);

    Optional<Material> findById(long id);

    /** 课程下的资料列表（按创建时间倒序）。 */
    PageResult<Material> findByCourse(long courseId, PageRequest page);

    /** 取某课程所有可作为证据来源（READY/PUBLISHED）的资料。 */
    java.util.List<Material> findUsableByCourse(long courseId);

    /** 幂等：同一课程下标题相同且未停用的版本视为重复上传。 */
    Optional<Material> findActiveByCourseAndTitle(long courseId, String title);
}
