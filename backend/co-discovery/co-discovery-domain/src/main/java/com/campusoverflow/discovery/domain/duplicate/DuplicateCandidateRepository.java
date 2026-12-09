package com.campusoverflow.discovery.domain.duplicate;

import java.util.Optional;

public interface DuplicateCandidateRepository {

    Optional<DuplicateCandidate> find(long courseId, long sourceQuestionId, long targetQuestionId);

    Optional<DuplicateCandidate> findById(long id);

    DuplicateCandidate save(DuplicateCandidate candidate);
}
