package com.campusoverflow.discovery.application.fake;

import com.campusoverflow.discovery.application.port.GapQueryPort;
import com.campusoverflow.discovery.domain.gap.FollowupStatus;
import com.campusoverflow.discovery.domain.gap.GapCandidate;
import com.campusoverflow.discovery.domain.gap.GapFollowup;
import com.campusoverflow.discovery.domain.gap.GapFollowupRepository;
import com.campusoverflow.discovery.application.fake.DiscoveryFixtures.StubIdentity;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 困惑点用例的手写测试替身。 */
public final class GapFixtures {

    public static final Instant NOW = Instant.parse("2026-12-09T08:00:00Z");

    private GapFixtures() {
    }

    public static GapCandidate candidate(long questionId, long courseId, int answerCount, boolean accepted, int score,
                                        Instant lastActivityAt, String... tags) {
        return new GapCandidate(questionId, courseId, "问题 " + questionId, answerCount, score, accepted,
                List.of(tags), lastActivityAt);
    }

    public static class InMemoryGapQuery implements GapQueryPort {
        public final List<GapCandidate> candidates = new ArrayList<>();
        public final Map<Long, Long> courseByQuestion = new HashMap<>();
        public Long queriedCourseId;
        public Instant queriedSince;

        public InMemoryGapQuery add(GapCandidate candidate) {
            candidates.add(candidate);
            courseByQuestion.put(candidate.questionId(), candidate.courseId());
            return this;
        }

        @Override
        public List<GapCandidate> loadCandidates(long courseId, Instant since) {
            queriedCourseId = courseId;
            queriedSince = since;
            return candidates.stream()
                    .filter(c -> c.courseId() != null && c.courseId() == courseId)
                    .filter(c -> !c.lastActivityAt().isBefore(since))
                    .toList();
        }

        @Override
        public boolean existsInCourse(long questionId, long courseId) {
            return Long.valueOf(courseId).equals(courseByQuestion.get(questionId));
        }
    }

    public static class InMemoryFollowups implements GapFollowupRepository {
        public final Map<Long, GapFollowup> store = new LinkedHashMap<>();

        @Override
        public Optional<GapFollowup> find(long questionId) {
            return Optional.ofNullable(store.get(questionId));
        }

        @Override
        public Map<Long, GapFollowup> findByQuestionIds(Collection<Long> questionIds) {
            Map<Long, GapFollowup> result = new LinkedHashMap<>();
            questionIds.forEach(id -> {
                GapFollowup mark = store.get(id);
                if (mark != null) {
                    result.put(id, mark);
                }
            });
            return result;
        }

        @Override
        public void save(GapFollowup followup) {
            store.put(followup.questionId(), followup);
        }

        @Override
        public void delete(long questionId) {
            store.remove(questionId);
        }

        public FollowupStatus statusOf(long questionId) {
            GapFollowup mark = store.get(questionId);
            return mark == null ? null : mark.status();
        }
    }

    /** 默认 StubIdentity 的 canManageCourse 恒为 false，这里按用户授权课程管理。 */
    public static class ManagingIdentity extends StubIdentity {
        private final List<Long> managers = new ArrayList<>();

        public ManagingIdentity manager(long userId) {
            managers.add(userId);
            return this;
        }

        @Override
        public boolean canManageCourse(long userId, Long courseId) {
            return managers.contains(userId);
        }
    }
}
