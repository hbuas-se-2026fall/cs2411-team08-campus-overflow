package com.campusoverflow.ai.interfaces;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.campusoverflow.ai.application.AiRunService;
import com.campusoverflow.ai.application.AiRunView;
import com.campusoverflow.ai.application.ChunkView;
import com.campusoverflow.ai.application.CourseChunkReader;
import com.campusoverflow.ai.application.MaterialService;
import com.campusoverflow.ai.application.SubmitDraftCommand;
import com.campusoverflow.ai.domain.CourseChunkLookup;
import com.campusoverflow.qa.api.AnswerRef;
import com.campusoverflow.qa.api.QaQueryApi;
import com.campusoverflow.shared.domain.BusinessRuleException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AiToolsTest {

    private static final long RUN = 5L;
    private static final long ACTOR = 100L;
    private static final long COURSE = 20L;

    private AiRunService runs;
    private MaterialService materials;
    private CourseChunkReader chunks;
    private CourseChunkLookup lookup;
    private QaQueryApi qa;
    private AiTools tools;

    @BeforeEach
    void setUp() {
        runs = mock(AiRunService.class);
        materials = mock(MaterialService.class);
        chunks = mock(CourseChunkReader.class);
        lookup = mock(CourseChunkLookup.class);
        qa = mock(QaQueryApi.class);
        tools = new AiTools(runs, materials, chunks, lookup, qa);
        lenient().when(runs.assertToolAccess(RUN, ACTOR)).thenReturn(
                new AiRunView(RUN, 10L, 1L, COURSE, ACTOR, "RUNNING", "10:1:100", Instant.now()));
    }

    @Test
    void loadChunkRejectsChunkOutsideCourse() {
        when(lookup.allBelongToCourse(List.of(99L), COURSE)).thenReturn(false);
        assertThatThrownBy(() -> tools.loadChunk(99L, RUN, ACTOR))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void loadChunkReturnsContentForOwnedChunk() {
        when(lookup.allBelongToCourse(List.of(3L), COURSE)).thenReturn(true);
        when(chunks.findById(3L)).thenReturn(Optional.of(
                new ChunkView(3L, 1L, COURSE, "块内容", "第一章", 1, 0, 10)));
        ChunkView view = tools.loadChunk(3L, RUN, ACTOR);
        assertThat(view.content()).isEqualTo("块内容");
    }

    @Test
    void findEndorsedAnswersRejectsMismatchedQuestion() {
        assertThatThrownBy(() -> tools.findEndorsedAnswers(999L, RUN, ACTOR))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void findEndorsedAnswersDelegatesForMatchingQuestion() {
        when(qa.findEndorsedAnswers(10L)).thenReturn(List.of(
                new AnswerRef(7L, 10L, "认证答案正文", 5, 1L, false)));
        List<AnswerRef> refs = tools.findEndorsedAnswers(10L, RUN, ACTOR);
        assertThat(refs).hasSize(1);
        assertThat(refs.get(0).endorserId()).isEqualTo(1L);
    }

    @Test
    void submitDraftDelegatesToService() {
        tools.submitAnswerDraft(RUN, ACTOR, "答案[1]", List.of(1L), List.of(1L), true);
        verify(runs).submitDraft(new SubmitDraftCommand(RUN, ACTOR, "答案[1]", List.of(1L), List.of(1L), true));
    }
}
