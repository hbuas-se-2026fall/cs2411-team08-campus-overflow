package com.campusoverflow.discovery.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.campusoverflow.discovery.application.fake.DiscoveryFixtures;
import com.campusoverflow.discovery.application.fake.DiscoveryFixtures.InMemoryProcessed;
import com.campusoverflow.discovery.application.fake.DiscoveryFixtures.InMemorySearchIndex;
import com.campusoverflow.qa.api.event.AnswerSubmittedEvent;
import com.campusoverflow.qa.api.event.ContentDeletedEvent;
import com.campusoverflow.qa.api.event.ContentModerationAppliedEvent;
import com.campusoverflow.qa.api.event.QuestionMergedEvent;
import com.campusoverflow.qa.api.event.QuestionPostedEvent;
import com.campusoverflow.qa.api.event.VoteCastEvent;
import com.campusoverflow.reputation.api.event.BountyClosedEvent;
import com.campusoverflow.reputation.api.event.BountyOpenedEvent;
import java.util.List;
import org.junit.jupiter.api.Test;

class SearchIndexProjectorTest {

    private final InMemorySearchIndex index = new InMemorySearchIndex();
    private final InMemoryProcessed processed = new InMemoryProcessed();
    private final SearchIndexProjector projector = new SearchIndexProjector(index, processed);

    private QuestionPostedEvent posted() {
        return new QuestionPostedEvent("q1", DiscoveryFixtures.NOW, 10, 2, 1L, "标题", "正文", List.of("数据结构"));
    }

    @Test
    void questionPostedIndexesOnlyOnce() {
        projector.on(posted());
        projector.on(posted());

        assertThat(index.actions).containsExactly("insert:10");
    }

    @Test
    void answerSubmittedIncrementsCountOnce() {
        projector.on(posted());
        AnswerSubmittedEvent event = new AnswerSubmittedEvent("a1", DiscoveryFixtures.NOW, 50, 10, 3, 2, "标题");

        projector.on(event);
        projector.on(event);

        assertThat(index.docs.get(10L).answerCount).isEqualTo(1);
    }

    @Test
    void votingOnQuestionAdjustsScore() {
        projector.on(posted());
        projector.on(new VoteCastEvent("v1", DiscoveryFixtures.NOW, "QUESTION", 10, 2, 3, 10, 0, 1));

        assertThat(index.docs.get(10L).score).isEqualTo(1);
    }

    @Test
    void questionDeletionMarksDocDeleted() {
        projector.on(posted());
        projector.on(new ContentDeletedEvent("d1", DiscoveryFixtures.NOW, "QUESTION", 10, 10));

        assertThat(index.docs.get(10L).deleted).isTrue();
    }

    @Test
    void bountyLifecycleTogglesFlag() {
        projector.on(posted());
        projector.on(new BountyOpenedEvent("bo", DiscoveryFixtures.NOW, 1, 10, 9, 50,
                DiscoveryFixtures.NOW.plusSeconds(3600)));
        assertThat(index.docs.get(10L).bountyOpen).isTrue();

        projector.on(new BountyClosedEvent("bc", DiscoveryFixtures.NOW, 1, 10, 9, 50));
        assertThat(index.docs.get(10L).bountyOpen).isFalse();
    }

    @Test
    void moderationHideAndRestoreToggleQuestionSearchVisibility() {
        projector.on(posted());
        ContentModerationAppliedEvent hide = new ContentModerationAppliedEvent("mh1", DiscoveryFixtures.NOW,
                "QUESTION", 10, 10, 1, "HIDE", true, 3, 9);

        projector.on(hide);
        assertThat(index.docs.get(10L).moderationHidden).isTrue();
        assertThat(index.docs.get(10L).deleted).isFalse();

        projector.on(new ContentModerationAppliedEvent("mh2", DiscoveryFixtures.NOW,
                "QUESTION", 10, 10, 1, "RESTORE", false, 3, 9));
        assertThat(index.docs.get(10L).moderationHidden).isFalse();
    }

    @Test
    void answerModerationDoesNotDeleteQuestionDocument() {
        projector.on(posted());
        projector.on(new ContentModerationAppliedEvent("ma1", DiscoveryFixtures.NOW,
                "ANSWER", 50, 10, 2, "HIDE", true, 3, 9));

        assertThat(index.docs.get(10L).deleted).isFalse();
        assertThat(index.docs.get(10L).moderationHidden).isFalse();
        assertThat(index.actions).doesNotContain("deleted:10");
    }

    /** 投影里还没有该问题时，治理事件应被安全忽略（Outbox 至少一次投递允许事件先于建索引到达）。 */
    @Test
    void moderationOnMissingDocumentIsIgnored() {
        projector.on(new ContentModerationAppliedEvent("mm1", DiscoveryFixtures.NOW,
                "QUESTION", 999, 999, 1, "HIDE", true, 3, 9));

        assertThat(index.docs).doesNotContainKey(999L);
        assertThat(index.docs).isEmpty();
    }

    /** 同一治理结果事件重复投递只生效一次（ProcessedEventStore 去重）。 */
    @Test
    void duplicateModerationEventIsAppliedOnce() {
        projector.on(posted());
        ContentModerationAppliedEvent hide = new ContentModerationAppliedEvent("mm2", DiscoveryFixtures.NOW,
                "QUESTION", 10, 10, 1, "HIDE", true, 3, 9);

        projector.on(hide);
        projector.on(hide);

        assertThat(index.actions).filteredOn(action -> action.startsWith("moderationHidden")).hasSize(1);
        assertThat(index.docs.get(10L).moderationHidden).isTrue();
    }

    /** B13：源题合并后退出搜索，只删源题，目标题不受影响。 */
    @Test
    void questionMergedRemovesOnlySourceFromIndex() {
        projector.on(posted());

        projector.on(new QuestionMergedEvent("m1", DiscoveryFixtures.NOW, 10, 11, 2, 3, 9, 2, 1, 1, 1));

        assertThat(index.docs.get(10L).deleted).isTrue();
        assertThat(index.actions).contains("deleted:10");
        assertThat(index.actions).doesNotContain("deleted:11");
    }

    /** B13：合并事件重复投递不会重复删索引（投影虽幂等，仍应受去重保护）。 */
    @Test
    void questionMergedIsProcessedOnce() {
        projector.on(posted());
        QuestionMergedEvent merged = new QuestionMergedEvent("m2", DiscoveryFixtures.NOW, 10, 11, 2, 3, 9, 2, 1, 1, 1);

        projector.on(merged);
        projector.on(merged);

        assertThat(index.actions).filteredOn(action -> action.equals("deleted:10")).hasSize(1);
    }
}
