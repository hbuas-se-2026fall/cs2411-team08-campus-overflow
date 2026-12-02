package com.campusoverflow.discovery.application;

import com.campusoverflow.discovery.domain.search.RelatedQuestionPolicy;
import com.campusoverflow.discovery.domain.search.SearchHit;
import com.campusoverflow.discovery.domain.search.SearchIndex;
import com.campusoverflow.discovery.domain.search.SearchPort;
import com.campusoverflow.discovery.domain.search.SearchQuery;
import com.campusoverflow.discovery.domain.search.SearchVisibility;
import com.campusoverflow.discovery.domain.recommendation.RecEvent;
import com.campusoverflow.discovery.domain.recommendation.RecEventRepository;
import com.campusoverflow.identity.api.IdentityApi;
import com.campusoverflow.identity.api.UserSummary;
import com.campusoverflow.shared.page.PageResult;
import com.campusoverflow.shared.security.Actor;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 用例：搜索与筛选（B07 起按课程可见范围过滤）、相关问题推荐（记录曝光明细）。 */
@Service
@Transactional(readOnly = true)
public class DiscoveryQueryService {

    private final SearchPort search;
    private final SearchIndex index;
    private final IdentityApi identity;
    private final RecEventRepository recEvents;
    private final Clock clock;

    @Autowired
    public DiscoveryQueryService(SearchPort search, SearchIndex index, IdentityApi identity,
                                 RecEventRepository recEvents, Clock clock) {
        this.search = search;
        this.index = index;
        this.identity = identity;
        this.recEvents = recEvents;
        this.clock = clock;
    }

    /** 兼容既有单元测试：默认公开范围。 */
    public DiscoveryQueryService(SearchPort search, SearchIndex index, IdentityApi identity) {
        this(search, index, identity, e -> { }, Clock.systemUTC());
    }

    /** 匿名搜索：仅公开内容。 */
    public PageResult<SearchResultView> search(SearchQuery query) {
        return search(query, null);
    }

    /** 登录搜索：公开内容 + 自己加入的课程内容；管理员不受限。 */
    public PageResult<SearchResultView> search(SearchQuery query, Actor actor) {
        SearchVisibility visibility = resolveVisibility(actor);
        PageResult<SearchHit> hits = search.search(query, visibility);
        Map<Long, UserSummary> users = identity.findUsers(hits.items().stream().map(SearchHit::authorId).toList());
        return hits.map(hit -> {
            UserSummary user = users.get(hit.authorId());
            SearchResultView.Author author = user == null
                    ? new SearchResultView.Author(hit.authorId(), "未知用户", "STUDENT", false)
                    : new SearchResultView.Author(user.id(), user.displayName(), user.role().name(), user.verified());
            return new SearchResultView(hit.questionId(), hit.title(), hit.snippet(), hit.tags(), hit.courseId(),
                    author, hit.score(), hit.answerCount(), hit.accepted(), hit.bountyOpen(), hit.createdAt());
        });
    }

    /** 相关问题（匿名）：不记录曝光明细。 */
    public List<RelatedQuestionView> related(long questionId, int limit) {
        return related(questionId, limit, null);
    }

    /** 相关问题：规则排序（标签 Jaccard），返回前为每个候选记录 EXPOSED 明细（B09 评估用）。 */
    public List<RelatedQuestionView> related(long questionId, int limit, Actor actor) {
        List<String> tags = index.findTags(questionId);
        if (tags.isEmpty()) {
            return List.of();
        }
        List<SearchIndex.RelatedCandidate> candidates = index.findCandidatesSharingTags(questionId, tags,
                Math.max(limit, 1) * 4);
        List<SearchIndex.RelatedCandidate> ranked = RelatedQuestionPolicy.rank(candidates, tags.size(), limit);
        Long actorId = actor == null ? null : actor.userId();
        ranked.forEach(c -> recEvents.append(RecEvent.exposed(questionId, c.questionId(), actorId, clock.instant())));
        return ranked.stream()
                .map(c -> new RelatedQuestionView(c.questionId(), c.title(), c.answerCount(), c.accepted(),
                        RelatedQuestionPolicy.jaccard(c.sharedTags(), tags.size(), c.tagCount())))
                .toList();
    }

    private SearchVisibility resolveVisibility(Actor actor) {
        if (actor == null) {
            return SearchVisibility.publicOnly();
        }
        if (actor.isAdmin()) {
            return SearchVisibility.unrestricted(actor.userId());
        }
        return SearchVisibility.of(actor.userId(), identity.joinedCourseIds(actor.userId()));
    }
}
