package com.campusoverflow.ai.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.shared.domain.BusinessRuleException;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class AiDomainTest {

    private static final Instant NOW = Instant.parse("2026-12-02T00:00:00Z");

    private static Material material() {
        return Material.upload(1, 10, "数据结构讲义", "application/pdf", "/ai/materials/1", 100, NOW);
    }

    @Test
    void materialStartsUploadedAndRejectsBadInput() {
        assertThat(material().status()).isEqualTo(MaterialStatus.UPLOADED);
        assertThatThrownBy(() -> Material.upload(1, 10, "", "pdf", "/p", 100, NOW))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> Material.upload(1, 10, "t", "pdf", "", 100, NOW))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void materialHappyPathTransitions() {
        Material m = material();
        m.startProcessing();
        assertThat(m.status()).isEqualTo(MaterialStatus.PROCESSING);
        m.markReady();
        assertThat(m.status().isUsableAsSource()).isTrue();
        m.publish();
        assertThat(m.status()).isEqualTo(MaterialStatus.PUBLISHED);
    }

    @Test
    void materialFailedCanRetryButUsableCannotStart() {
        Material m = material();
        m.startProcessing();
        m.markFailed();
        assertThat(m.status()).isEqualTo(MaterialStatus.FAILED);
        m.startProcessing();
        assertThat(MaterialStatus.PROCESSING.canStartProcessing()).isFalse();
        assertThatThrownBy(m::startProcessing).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void materialIllegalTransitionsRejected() {
        Material m = material();
        assertThatThrownBy(m::markReady).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(m::publish).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(m::disable).isInstanceOf(BusinessRuleException.class);
        m.startProcessing();
        m.markReady();
        assertThatThrownBy(m::markReady).isInstanceOf(BusinessRuleException.class);
        m.disable();
        assertThat(m.status()).isEqualTo(MaterialStatus.DISABLED);
    }

    @Test
    void materialGettersAndReconstitute() {
        Material m = material();
        assertThat(m.id()).isEqualTo(1L);
        assertThat(m.courseId()).isEqualTo(10L);
        assertThat(m.title()).isEqualTo("数据结构讲义");
        assertThat(m.contentType()).isEqualTo("application/pdf");
        assertThat(m.storagePath()).isEqualTo("/ai/materials/1");
        assertThat(m.uploaderId()).isEqualTo(100L);
        assertThat(m.createdAt()).isEqualTo(NOW);
        Material r = Material.reconstitute(2, 20, "t", "md", "/p", 200, MaterialStatus.PUBLISHED, NOW);
        assertThat(r.status()).isEqualTo(MaterialStatus.PUBLISHED);
    }

    private static AiRun run() {
        return AiRun.enqueue(5, 10, 1, 20, 100, "cmd-1", NOW);
    }

    @Test
    void aiRunStartsQueuedAndRejectsBadKey() {
        assertThat(run().status()).isEqualTo(AiRunStatus.QUEUED);
        assertThatThrownBy(() -> AiRun.enqueue(5, 10, 1, 20, 100, "", NOW))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void aiRunHappyPathSucceed() {
        AiRun r = run();
        r.start();
        assertThat(r.status()).isEqualTo(AiRunStatus.RUNNING);
        r.succeed();
        assertThat(r.status()).isEqualTo(AiRunStatus.SUCCEEDED);
        assertThat(r.status().isTerminal()).isTrue();
    }

    @Test
    void aiRunInsufficientEvidenceAndFail() {
        AiRun a = run();
        a.start();
        a.insufficientEvidence();
        assertThat(a.status()).isEqualTo(AiRunStatus.INSUFFICIENT_EVIDENCE);
        AiRun b = run();
        b.start();
        b.fail();
        assertThat(b.status()).isEqualTo(AiRunStatus.FAILED);
    }

    @Test
    void aiRunTerminalTransitionsRejected() {
        AiRun r = run();
        assertThatThrownBy(r::succeed).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(r::insufficientEvidence).isInstanceOf(BusinessRuleException.class);
        r.start();
        assertThatThrownBy(r::start).isInstanceOf(BusinessRuleException.class);
        r.succeed();
        assertThatThrownBy(r::cancel).isInstanceOf(BusinessRuleException.class);
        AiRun c = run();
        c.cancel();
        assertThat(c.status()).isEqualTo(AiRunStatus.CANCELLED);
    }

    @Test
    void aiRunGettersAndReconstitute() {
        AiRun r = run();
        assertThat(r.id()).isEqualTo(5L);
        assertThat(r.questionId()).isEqualTo(10L);
        assertThat(r.questionVersion()).isEqualTo(1L);
        assertThat(r.courseId()).isEqualTo(20L);
        assertThat(r.requesterId()).isEqualTo(100L);
        assertThat(r.idempotencyKey()).isEqualTo("cmd-1");
        assertThat(r.createdAt()).isEqualTo(NOW);
        AiRun x = AiRun.reconstitute(6, 11, 2, 21, 101, AiRunStatus.RUNNING, "k", NOW);
        assertThat(x.status()).isEqualTo(AiRunStatus.RUNNING);
        assertThat(x.status().isTerminal()).isFalse();
    }

    @Test
    void statusTerminalFlags() {
        assertThat(AiRunStatus.QUEUED.canStart()).isTrue();
        assertThat(AiRunStatus.RUNNING.canStart()).isFalse();
        assertThat(AiRunStatus.CANCELLED.isTerminal()).isTrue();
        assertThat(MaterialStatus.UPLOADED.canStartProcessing()).isTrue();
        assertThat(MaterialStatus.READY.isUsableAsSource()).isTrue();
        assertThat(MaterialStatus.DISABLED.isUsableAsSource()).isFalse();
    }

    @Test
    void materialVersionAndSourcePolicy() {
        Material first = Material.upload(1, 10, "讲义", "md", "/p1", 100, 1, "h1", 0, NOW);
        assertThat(first.versionNo()).isEqualTo(1);
        assertThat(first.isUsable()).isFalse();

        Material second = first.newVersion(2, "/p2", "h2", NOW);
        assertThat(second.versionNo()).isEqualTo(2);
        assertThat(second.replacesId()).isEqualTo(1L);

        SourceUsagePolicy policy = new DefaultSourceUsagePolicy();
        assertThatThrownBy(() -> policy.assertAllowed(SourceUsagePolicy.Usage.NEW_ANSWER, first))
                .isInstanceOf(BusinessRuleException.class);

        first.startProcessing();
        first.markReady();
        assertThat(policy.getClass()).isNotNull();
        policy.assertAllowed(SourceUsagePolicy.Usage.NEW_ANSWER, first);

        first.disable(NOW);
        assertThat(first.validTo()).isEqualTo(NOW);
        assertThatThrownBy(() -> policy.assertAllowed(SourceUsagePolicy.Usage.NEW_ANSWER, first))
                .isInstanceOf(BusinessRuleException.class);
    }
}
