package com.campusoverflow.discovery.interfaces;

import com.campusoverflow.discovery.application.DiscoveryQueryService;
import com.campusoverflow.discovery.application.RecTrackingService;
import com.campusoverflow.discovery.application.RelatedQuestionView;
import com.campusoverflow.discovery.application.SearchResultView;
import com.campusoverflow.discovery.domain.search.SearchQuery;
import com.campusoverflow.discovery.domain.search.SearchSort;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import com.campusoverflow.shared.security.Actor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "发现 Discovery")
@RestController
@RequestMapping("/api/v1")
public class SearchController {

    private final DiscoveryQueryService discovery;
    private final RecTrackingService recTracking;

    public SearchController(DiscoveryQueryService discovery, RecTrackingService recTracking) {
        this.discovery = discovery;
        this.recTracking = recTracking;
    }

    /** 匿名只搜公开内容；登录后额外包含自己加入的课程；管理员不受限（B07）。 */
    @Operation(summary = "搜索与筛选问题（全文检索支持中文；sort: relevance/newest/active/hot；课程私有内容仅成员可见）")
    @GetMapping("/search/questions")
    public PageResult<SearchResultView> search(@Parameter(hidden = true) Optional<Actor> actor,
                                               @RequestParam(required = false) String q,
                                               @RequestParam(required = false) Long courseId,
                                               @RequestParam(required = false) String tag,
                                               @RequestParam(required = false) String sort,
                                               @RequestParam(defaultValue = "false") boolean unanswered,
                                               @RequestParam(defaultValue = "false") boolean bounty,
                                               @RequestParam(defaultValue = "1") int page,
                                               @RequestParam(defaultValue = "20") int size) {
        SearchSort s = sort == null || sort.isBlank() ? null : SearchSort.valueOf(sort.toUpperCase(Locale.ROOT));
        return discovery.search(new SearchQuery(q, courseId, tag, s, unanswered, bounty, new PageRequest(page, size)),
                actor.orElse(null));
    }

    @Operation(summary = "相关问题（标签 Jaccard 相似度；返回前记录曝光明细）")
    @GetMapping("/questions/{questionId}/related")
    public List<RelatedQuestionView> related(@Parameter(hidden = true) Optional<Actor> actor,
                                             @PathVariable long questionId,
                                             @RequestParam(defaultValue = "5") int limit) {
        return discovery.related(questionId, limit, actor.orElse(null));
    }

    /** 点击上报：匿名也可上报（actorId 落 NULL），供 B09 推荐 CTR 评估。 */
    @Operation(summary = "相关问题点击上报")
    @PostMapping("/questions/{questionId}/related/track")
    public Map<String, Boolean> track(@Parameter(hidden = true) Optional<Actor> actor,
                                      @PathVariable long questionId,
                                      @RequestBody TrackRequest body) {
        recTracking.trackClick(actor.orElse(null), questionId, body.sourceQuestionId());
        return Map.of("ok", true);
    }

    public record TrackRequest(long sourceQuestionId) {
    }
}
