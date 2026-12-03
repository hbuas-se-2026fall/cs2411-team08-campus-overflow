package com.campusoverflow.discovery.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.campusoverflow.discovery.application.fake.DiscoveryFixtures;
import com.campusoverflow.discovery.application.fake.DiscoveryFixtures.InMemorySearchIndex;
import com.campusoverflow.discovery.application.fake.DiscoveryFixtures.StubIdentity;
import com.campusoverflow.discovery.application.fake.DiscoveryFixtures.StubSearchPort;
import com.campusoverflow.discovery.domain.recommendation.RecEvent;
import com.campusoverflow.discovery.domain.search.SearchHit;
import com.campusoverflow.discovery.domain.search.SearchIndex;
import com.campusoverflow.discovery.domain.search.SearchQuery;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.security.Actor;
import com.campusoverflow.shared.security.Role;
import java.util.List;
import org.junit.jupiter.api.Test;

class DiscoveryQueryServiceTest {

    private final StubSearchPort port = new StubSearchPort();
    private final InMemorySearchIndex index = new InMemorySearchIndex();
    private final StubIdentity identity = new StubIdentity();
    private final DiscoveryFixtures.InMemoryRecEvents recEvents = new DiscoveryFixtures.InMemoryRecEvents();
    private final DiscoveryQueryService service = new DiscoveryQueryService(port, index, identity, recEvents,
            DiscoveryFixtures.fixedClock());

    @Test
    void searchFillsAuthorProfile() {
        identity.user(2, "小红", Role.STUDENT);
        port.hit(new SearchHit(10, "标题", "摘要", List.of("数据结构"), 1L, 2, 5, 3, true, false,
                DiscoveryFixtures.NOW));

        SearchResultView view = service
                .search(new SearchQuery("数据结构", null, null, null, false, false, new PageRequest(1, 20)))
                .items().get(0);

        assertThat(view.author().displayName()).isEqualTo("小红");
        assertThat(view.accepted()).isTrue();
        assertThat(view.tags()).containsExactly("数据结构");
    }

    @Test
    void relatedRanksByJaccard() {
        InMemorySearchIndex.Doc own = new InMemorySearchIndex.Doc();
        own.tags = List.of("数据结构", "跳表", "红黑树");
        index.docs.put(10L, own);
        index.candidates = List.of(
                new SearchIndex.RelatedCandidate(1, "A", 1, 5, 99, 3, true),
                new SearchIndex.RelatedCandidate(2, "B", 2, 2, 0, 0, false),
                new SearchIndex.RelatedCandidate(3, "C", 2, 3, 5, 1, true));

        List<RelatedQuestionView> related = service.related(10, 2);

        assertThat(related).extracting(RelatedQuestionView::id).containsExactly(2L, 3L);
    }

    @Test
    void relatedReturnsEmptyWhenNoTags() {
        assertThat(service.related(99, 5)).isEmpty();
    }

    @Test
    void anonymousSearchResolvesPublicOnlyVisibility() {
        service.search(new SearchQuery("数据结构", null, null, null, false, false, new PageRequest(1, 20)), null);

        assertThat(port.lastVisibility.allows(3L)).isFalse();
        assertThat(port.lastVisibility.allows(null)).isTrue();
        assertThat(port.lastVisibility.actorId()).isNull();
    }

    @Test
    void memberSearchResolvesJoinedCoursesVisibility() {
        identity.member(2, 1L, 5L);
        Actor member = new Actor(2, "小红", Role.STUDENT);

        service.search(new SearchQuery("数据结构", null, null, null, false, false, new PageRequest(1, 20)), member);

        assertThat(port.lastVisibility.allows(1L)).isTrue();
        assertThat(port.lastVisibility.allows(5L)).isTrue();
        assertThat(port.lastVisibility.allows(3L)).isFalse();
        assertThat(port.lastVisibility.actorId()).isEqualTo(2L);
    }

    @Test
    void adminSearchIsUnrestricted() {
        Actor admin = new Actor(9, "管理员", Role.ADMIN);

        service.search(new SearchQuery("数据结构", null, null, null, false, false, new PageRequest(1, 20)), admin);

        assertThat(port.lastVisibility.unrestricted()).isTrue();
        assertThat(port.lastVisibility.allows(3L)).isTrue();
    }

    @Test
    void relatedRecordsExposureForEachCandidate() {
        InMemorySearchIndex.Doc own = new InMemorySearchIndex.Doc();
        own.tags = List.of("数据结构", "跳表");
        index.docs.put(10L, own);
        index.candidates = List.of(
                new SearchIndex.RelatedCandidate(1, "A", 1, 2, 0, 0, false),
                new SearchIndex.RelatedCandidate(2, "B", 1, 2, 0, 0, false));
        Actor viewer = new Actor(3, "小明", Role.STUDENT);

        service.related(10, 5, viewer);

        assertThat(recEvents.items).hasSize(2);
        assertThat(recEvents.items).allSatisfy(e -> {
            assertThat(e.questionId()).isEqualTo(10L);
            assertThat(e.kind()).isEqualTo(RecEvent.Kind.EXPOSED);
            assertThat(e.actorId()).isEqualTo(3L);
            assertThat(e.createdAt()).isEqualTo(DiscoveryFixtures.NOW);
        });
        assertThat(recEvents.items).extracting(RecEvent::sourceQuestionId).containsExactlyInAnyOrder(1L, 2L);
    }

    @Test
    void relatedWithoutActorRecordsAnonymousExposures() {
        InMemorySearchIndex.Doc own = new InMemorySearchIndex.Doc();
        own.tags = List.of("数据结构");
        index.docs.put(10L, own);
        index.candidates = List.of(new SearchIndex.RelatedCandidate(1, "A", 1, 2, 0, 0, false));

        service.related(10, 5);

        assertThat(recEvents.items).hasSize(1);
        assertThat(recEvents.items.get(0).actorId()).isNull();
    }
}
