package com.campusoverflow.ai.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.shared.domain.BusinessRuleException;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class ReportTest {

    private static final Instant NOW = Instant.parse("2026-12-09T00:00:00Z");

    @Test
    void openCreatesReportWithDefaults() {
        Report report = Report.open(0, 20, 10, ReportTargetType.ANSWER, 30, 100,
                ReportReasonType.WRONG, "答案有误", NOW);

        assertThat(report.courseId()).isEqualTo(20);
        assertThat(report.questionId()).isEqualTo(10);
        assertThat(report.targetType()).isEqualTo(ReportTargetType.ANSWER);
        assertThat(report.targetId()).isEqualTo(30);
        assertThat(report.reporterId()).isEqualTo(100);
        assertThat(report.reasonType()).isEqualTo(ReportReasonType.WRONG);
        assertThat(report.status()).isEqualTo(ReportStatus.OPEN);
        assertThat(report.mergedCount()).isEqualTo(1);
        assertThat(report.reviewTaskId()).isNull();
        assertThat(report.createdAt()).isEqualTo(NOW);
        assertThat(report.resolvedAt()).isNull();
    }

    @Test
    void mergeIncrementsCountAndRefreshesDetail() {
        Report report = Report.open(0, 20, 10, ReportTargetType.QUESTION, 10, 100,
                ReportReasonType.SPAM, "广告", NOW);

        report.merge("重复广告");
        report.merge(null);

        assertThat(report.mergedCount()).isEqualTo(3);
        assertThat(report.detail()).isEqualTo("重复广告");
        assertThat(report.status()).isEqualTo(ReportStatus.OPEN);
    }

    @Test
    void resolveAndDismissAreTerminalAndIdempotentlyRejected() {
        Report resolved = Report.open(1, 20, 10, ReportTargetType.ANSWER, 30, 100,
                ReportReasonType.WRONG, "错", NOW);
        resolved.resolve(NOW.plusSeconds(60));
        assertThat(resolved.status()).isEqualTo(ReportStatus.RESOLVED);
        assertThat(resolved.resolvedAt()).isEqualTo(NOW.plusSeconds(60));
        assertThat(ReportStatus.RESOLVED.isTerminal()).isTrue();
        assertThatThrownBy(() -> resolved.resolve(NOW.plusSeconds(120)))
                .isInstanceOf(BusinessRuleException.class);

        Report dismissed = Report.open(2, 20, 10, ReportTargetType.ANSWER, 30, 100,
                ReportReasonType.WRONG, "错", NOW);
        dismissed.dismiss(NOW.plusSeconds(60));
        assertThat(dismissed.status()).isEqualTo(ReportStatus.DISMISSED);
        assertThat(ReportStatus.DISMISSED.isTerminal()).isTrue();
        assertThat(ReportStatus.OPEN.isTerminal()).isFalse();
    }

    @Test
    void rejectsInvalidTargetAndTooLongDetail() {
        assertThatThrownBy(() -> Report.open(0, 20, 10, ReportTargetType.ANSWER, 0, 100,
                ReportReasonType.WRONG, "错", NOW))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> Report.open(0, 20, 10, ReportTargetType.ANSWER, 30, 100,
                ReportReasonType.WRONG, "x".repeat(2001), NOW))
                .isInstanceOf(BusinessRuleException.class);
    }
}
