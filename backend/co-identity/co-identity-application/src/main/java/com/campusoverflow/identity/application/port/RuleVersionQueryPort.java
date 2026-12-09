package com.campusoverflow.identity.application.port;

import com.campusoverflow.identity.application.governance.RuleVersionEntry;
import java.util.List;

/**
 * 治理规则版本读端。
 *
 * <p>规则阈值本身随代码发布（枚举/常量），版本行只做「发布快照」的记录，因此这里是纯读端口，
 * 没有任何写方法——新版本由发布时的迁移脚本追加，避免接口改库、代码却没变造成的漂移。
 */
public interface RuleVersionQueryPort {

    /** 全部版本，按 rule_key 升序、effective_from 降序（同一生效时间再按 id 降序）。 */
    List<RuleVersionEntry> findAllOrdered();
}
