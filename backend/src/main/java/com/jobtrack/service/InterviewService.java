package com.jobtrack.service;

import com.jobtrack.dto.InterviewRequest;
import com.jobtrack.dto.InterviewResponse;
import com.jobtrack.dto.UpcomingInterviewResponse;
import com.jobtrack.entity.Interview;
import com.jobtrack.exception.NotFoundException;
import com.jobtrack.repository.InterviewRepository;
import com.jobtrack.application.service.ApplicationAccess;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Interviews have no owner column; ownership is proven through the parent application, checked on every call. */
@Service
public class InterviewService {

    private final InterviewRepository interviews;
    private final ApplicationAccess applications;

    public InterviewService(InterviewRepository interviews, ApplicationAccess applications) {
        this.interviews = interviews;
        this.applications = applications;
    }

    @Transactional(readOnly = true)
    public List<InterviewResponse> list(Long userId, Long applicationId) {
        requireOwnedApplication(userId, applicationId);
        return interviews.findByApplicationIdOrderByScheduledAtAsc(applicationId).stream()
                .map(InterviewResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<UpcomingInterviewResponse> upcoming(Long userId) {
        return interviews.findUpcomingForUser(userId, java.time.Instant.now(), PageRequest.of(0, 8));
    }

    @Transactional(readOnly = true)
    public InterviewResponse get(Long userId, Long applicationId, Long id) {
        requireOwnedApplication(userId, applicationId);
        return InterviewResponse.from(find(applicationId, id));
    }

    @Transactional
    public InterviewResponse create(Long userId, Long applicationId, InterviewRequest request) {
        requireOwnedApplication(userId, applicationId);
        Interview interview = new Interview(applicationId);
        apply(interview, request);
        return InterviewResponse.from(interviews.save(interview));
    }

    @Transactional
    public InterviewResponse update(Long userId, Long applicationId, Long id, InterviewRequest request) {
        requireOwnedApplication(userId, applicationId);
        Interview interview = find(applicationId, id);
        apply(interview, request);
        return InterviewResponse.from(interviews.save(interview));
    }

    @Transactional
    public void delete(Long userId, Long applicationId, Long id) {
        requireOwnedApplication(userId, applicationId);
        interviews.delete(find(applicationId, id));
    }

    private void requireOwnedApplication(Long userId, Long applicationId) {
        applications.requireOwnedActiveApplication(userId, applicationId);
    }

    /** Looked up by (id, applicationId) so an interview id from a different application is also a 404. */
    private Interview find(Long applicationId, Long id) {
        return interviews.findByIdAndApplicationId(id, applicationId)
                .orElseThrow(() -> new NotFoundException("Interview not found"));
    }

    private void apply(Interview target, InterviewRequest r) {
        target.setType(r.type());
        target.setScheduledAt(r.scheduledAt());
        target.setNotes(r.notes() == null || r.notes().isBlank() ? null : r.notes().trim());
        target.setOutcome(r.outcome() == null || r.outcome().isBlank() ? null : r.outcome().trim());
    }
}
