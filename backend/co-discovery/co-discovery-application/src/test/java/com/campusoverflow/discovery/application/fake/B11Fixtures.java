package com.campusoverflow.discovery.application.fake;

import com.campusoverflow.discovery.application.DuplicateCandidateView;
import com.campusoverflow.discovery.application.port.DuplicateQueryPort;
import com.campusoverflow.discovery.application.port.DuplicateQueryPort.ProjectedQuestion;
import com.campusoverflow.discovery.domain.duplicate.DuplicateCandidate;
import com.campusoverflow.discovery.domain.duplicate.DuplicateCandidateRepository;
import com.campusoverflow.discovery.domain.duplicate.DuplicateStatus;
import com.campusoverflow.discovery.domain.duplicate.QuestionProfile;
import com.campusoverflow.discovery.domain.weekly.WeeklyReport;
import com.campusoverflow.discovery.domain.weekly.WeeklyReportRepository;
import com.campusoverflow.qa.api.MergeQuestionsApi;
import com.campusoverflow.qa.api.MergeQuestionsApi.MergeQuestionsCommand;
import com.campusoverflow.qa.api.MergeQuestionsApi.MergeResult;
import com.campusoverflow.qa.api.QaActivityApi;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** B11-2 / B11-3 用例的手写测试替身。 */
public final class B11Fixtures {

    public static final Instant NOW = Instant.parse("2026-12-09T08:00:00Z");

    private B11Fixtures() {
    }

    /** 内存周报仓储：模拟 (course, week) 唯一 + 不覆盖已存在快照。 */
    public static class InMemoryWeeklyReports implements WeeklyReportRepository {
        public final Map<String, WeeklyReport> store = new LinkedHashMap<>();
        public int writes;

        @Override
        public Optional<WeeklyReport> find(long courseId, LocalDate weekStart) {
            return Optional.ofNullable(store.get(key(courseId, weekStart)));
        }

        @Override
        public WeeklyReport saveIfAbsent(WeeklyReport report) {
            String key = key(report.courseId(), report.window().start());
            WeeklyReport existing = store.get(key);
            if (existing != null) {
                return existing;
            }
            writes++;
            WeeklyReport saved = report.assignId(store.size() + 1L);
            store.put(key, saved);
            return saved;
        }

        private static String key(long courseId, LocalDate weekStart) {
            return courseId + "@" + weekStart;
        }
    }

    /** 桩：记录调用并按预设返回问答活动。 */
    public static class StubActivity implements QaActivityApi {
        public final List<String> calls = new ArrayList<>();
        public CourseActivity next = new CourseActivity(0, 0, 0, 0, List.of());

        public StubActivity returning(long newQuestions, long newAnswers, long acceptedAnswers,
                                      long unresolved, TagCount... tags) {
            this.next = new CourseActivity(newQuestions, newAnswers, acceptedAnswers, unresolved, List.of(tags));
            return this;
        }

        @Override
        public CourseActivity activity(long courseId, Instant from, Instant to) {
            calls.add(courseId + "@" + from + ".." + to);
            return next;
        }
    }

    public static QaActivityApi.TagCount tag(String tag, long count) {
        return new QaActivityApi.TagCount(tag, count);
    }

    /** 内存重复候选仓储：按 ID 递增，模拟 (course, pair) 查询。 */
    public static class InMemoryDuplicates implements DuplicateCandidateRepository {
        public final Map<Long, DuplicateCandidate> store = new LinkedHashMap<>();
        private long sequence;

        @Override
        public Optional<DuplicateCandidate> find(long courseId, long sourceQuestionId, long targetQuestionId) {
            return store.values().stream()
                    .filter(item -> item.courseId() == courseId)
                    .filter(item -> item.sourceQuestionId() == sourceQuestionId)
                    .filter(item -> item.targetQuestionId() == targetQuestionId)
                    .findFirst();
        }

        @Override
        public Optional<DuplicateCandidate> findById(long id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public DuplicateCandidate save(DuplicateCandidate candidate) {
            DuplicateCandidate saved = candidate.id() == null ? candidate.assignId(++sequence) : candidate;
            store.put(saved.id(), saved);
            return saved;
        }

        /** 模拟条件更新：只有 PENDING 才会被改成 MERGED，返回受影响行数。 */
        @Override
        public int markMerged(long candidateId, long operatorId, Instant now) {
            DuplicateCandidate candidate = store.get(candidateId);
            if (candidate == null || !candidate.pending()) {
                return 0;
            }
            store.put(candidateId, candidate.markMerged(operatorId, now));
            return 1;
        }

        public DuplicateStatus statusOf(long id) {
            DuplicateCandidate candidate = store.get(id);
            return candidate == null ? null : candidate.status();
        }
    }

    /** 桩：候选扫描输入与列表输出。 */
    public static class StubDuplicateQuery implements DuplicateQueryPort {
        public final List<QuestionProfile> profiles = new ArrayList<>();
        public final List<DuplicateCandidateView> views = new ArrayList<>();
        public final Map<Long, ProjectedQuestion> projected = new LinkedHashMap<>();
        public Instant queriedSince;
        public DuplicateStatus lastStatus;
        public int lastLimit;

        public StubDuplicateQuery profile(long questionId, String title, String... tags) {
            profiles.add(new QuestionProfile(questionId, title, List.of(tags), 0, false, NOW));
            return this;
        }

        public StubDuplicateQuery view(DuplicateCandidateView view) {
            views.add(view);
            return this;
        }

        /** 投影里登记一个问题；不登记即视为「不存在或不可见」。 */
        public StubDuplicateQuery projected(long questionId, Long courseId, boolean bountyOpen) {
            projected.put(questionId, new ProjectedQuestion(courseId, bountyOpen));
            return this;
        }

        @Override
        public Optional<ProjectedQuestion> findProjected(long questionId) {
            return Optional.ofNullable(projected.get(questionId));
        }

        @Override
        public List<QuestionProfile> loadProfiles(long courseId, Instant since) {
            queriedSince = since;
            return profiles.stream().filter(profile -> !profile.lastActivityAt().isBefore(since)).toList();
        }

        @Override
        public List<DuplicateCandidateView> loadCandidates(long courseId, DuplicateStatus status, int limit) {
            lastStatus = status;
            lastLimit = limit;
            return views.stream().filter(view -> view.status().equals(status.name())).limit(limit).toList();
        }
    }

    /** 桩：记录合并调用并按预设返回；未预设时回显命令行参数并给一组固定统计。 */
    public static class StubMergeApi implements MergeQuestionsApi {
        public final List<MergeQuestionsCommand> calls = new ArrayList<>();
        public MergeResult next;
        public RuntimeException failure;

        public StubMergeApi returning(MergeResult result) {
            this.next = result;
            return this;
        }

        public StubMergeApi failing(RuntimeException error) {
            this.failure = error;
            return this;
        }

        @Override
        public MergeResult merge(MergeQuestionsCommand command) {
            calls.add(command);
            if (failure != null) {
                throw failure;
            }
            if (next != null) {
                return next;
            }
            return new MergeResult(command.sourceQuestionId(), command.targetQuestionId(),
                    2, 3, 1, 1, false);
        }
    }
}
