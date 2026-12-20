package com.jobtrack.application.service;

import com.jobtrack.application.dto.ApplicationRequest;
import com.jobtrack.application.dto.ApplicationResponse;
import com.jobtrack.application.dto.PageResponse;
import com.jobtrack.application.dto.StatsResponse;
import com.jobtrack.application.dto.StatusHistoryResponse;
import com.jobtrack.application.entity.ApplicationSource;
import com.jobtrack.application.entity.ApplicationStatus;
import com.jobtrack.application.entity.ApplicationStatusHistory;
import com.jobtrack.application.entity.ApplicationTag;
import com.jobtrack.application.entity.JobApplication;
import com.jobtrack.application.repository.ApplicationStatusHistoryRepository;
import com.jobtrack.application.repository.ApplicationTagRepository;
import com.jobtrack.application.repository.JobApplicationRepository;
import com.jobtrack.analytics.service.AnalyticsCache;
import com.jobtrack.exception.BadRequestException;
import com.jobtrack.exception.NotFoundException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Owns application workflows and applies the caller's user id in every application-data query. */
@Service
public class ApplicationService implements ApplicationAccess {

    static final Set<String> SORTABLE_FIELDS = Set.of(
            "company", "roleTitle", "status", "appliedDate", "nextFollowUpDate", "createdAt", "updatedAt", "salaryMin");
    private static final int MAX_PAGE_SIZE = 100;
    private static final char LIKE_ESCAPE = '!';
    private static final int EXPORT_PAGE_SIZE = 100;

    private final JobApplicationRepository applications;
    private final ApplicationStatusHistoryRepository history;
    private final ApplicationTagRepository tags;
    private final AnalyticsCache analyticsCache;
    private com.jobtrack.notification.email.MailQueueService mailQueue;

    public ApplicationService(JobApplicationRepository applications,
                              ApplicationStatusHistoryRepository history,
                              ApplicationTagRepository tags,
                              AnalyticsCache analyticsCache) {
        this.applications = applications;
        this.history = history;
        this.tags = tags;
        this.analyticsCache = analyticsCache;
    }

    @org.springframework.beans.factory.annotation.Autowired
    void setMailQueue(com.jobtrack.notification.email.MailQueueService mailQueue) { this.mailQueue = mailQueue; }

    @Transactional(readOnly = true)
    public PageResponse<ApplicationResponse> list(Long userId, ApplicationStatus status, String query,
                                                  int page, int size, String sort, boolean archived) {
        if (page < 0) throw new BadRequestException("page must be 0 or greater", "page");
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException("size must be between 1 and " + MAX_PAGE_SIZE, "size");
        }

        Specification<JobApplication> spec = (root, q, cb) -> cb.equal(root.get("userId"), userId);
        spec = spec.and((root, q, cb) -> archived
                ? cb.isNotNull(root.get("archivedAt")) : cb.isNull(root.get("archivedAt")));
        if (status != null) spec = spec.and((root, q, cb) -> cb.equal(root.get("status"), status));
        if (query != null && !query.isBlank()) {
            String pattern = "%" + escapeLike(query.trim().toLowerCase(Locale.ROOT)) + "%";
            spec = spec.and((root, q, cb) -> cb.or(
                    cb.like(cb.lower(root.get("company")), pattern, LIKE_ESCAPE),
                    cb.like(cb.lower(root.get("roleTitle")), pattern, LIKE_ESCAPE)));
        }

        Page<JobApplication> result = applications.findAll(spec, PageRequest.of(page, size, parseSort(sort)));
        Map<Long, List<String>> tagsByApplication = loadTags(userId, result.getContent());
        return PageResponse.from(result.map(app -> response(app, tagsByApplication)));
    }

    @Transactional(readOnly = true)
    public ApplicationResponse get(Long userId, Long id) {
        JobApplication application = findOwnedActive(userId, id);
        return response(application, loadTags(userId, List.of(application)));
    }

    @Transactional
    public ApplicationResponse create(Long userId, ApplicationRequest request) {
        JobApplication application = new JobApplication(userId);
        apply(application, request, true);
        JobApplication saved = applications.save(application);
        replaceTags(userId, saved.getId(), request.tags());
        recordStatusChange(userId, saved, null, saved.getStatus());
        queueActivity(userId, saved, "Application added to your JobTrack pipeline", "application-created:" + saved.getId());
        evictAnalyticsAfterCommit(userId);
        return response(saved, loadTags(userId, List.of(saved)));
    }

    @Transactional
    public ApplicationResponse update(Long userId, Long id, ApplicationRequest request) {
        JobApplication application = findOwnedActive(userId, id);
        ApplicationStatus previousStatus = application.getStatus();
        apply(application, request, false);
        JobApplication saved = applications.save(application);
        if (request.tags() != null) replaceTags(userId, id, request.tags());
        recordStatusChange(userId, saved, previousStatus, saved.getStatus());
        if (previousStatus != saved.getStatus()) queueActivity(userId, saved, "Application stage changed to " + saved.getStatus().name(),
                "application-status:" + id + ":" + previousStatus + ":" + saved.getStatus() + ":" + Instant.now().toEpochMilli());
        evictAnalyticsAfterCommit(userId);
        return response(saved, loadTags(userId, List.of(saved)));
    }

    @Transactional
    public ApplicationResponse changeStatus(Long userId, Long id, ApplicationStatus status) {
        JobApplication application = findOwnedActive(userId, id);
        ApplicationStatus previousStatus = application.getStatus();
        application.setStatus(status);
        JobApplication saved = applications.save(application);
        recordStatusChange(userId, saved, previousStatus, status);
        if (previousStatus != status) queueActivity(userId, saved, "Application stage changed to " + status.name(),
                "application-status:" + id + ":" + previousStatus + ":" + status + ":" + Instant.now().toEpochMilli());
        evictAnalyticsAfterCommit(userId);
        return response(saved, loadTags(userId, List.of(saved)));
    }

    @Transactional
    public void archive(Long userId, Long id) {
        JobApplication application = findOwnedActive(userId, id);
        application.archive(Instant.now());
        applications.save(application);
        evictAnalyticsAfterCommit(userId);
    }

    @Transactional
    public ApplicationResponse restore(Long userId, Long id) {
        JobApplication application = applications.findByIdAndUserIdAndArchivedAtIsNotNull(id, userId)
                .orElseThrow(() -> new NotFoundException("Archived application not found"));
        application.archive(null);
        JobApplication restored = applications.save(application);
        evictAnalyticsAfterCommit(userId);
        return response(restored, loadTags(userId, List.of(restored)));
    }

    @Transactional(readOnly = true)
    public List<StatusHistoryResponse> history(Long userId, Long id) {
        applications.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new NotFoundException("Application not found"));
        return history.findByUserIdAndApplicationIdOrderByChangedAtAscIdAsc(userId, id)
                .stream().map(StatusHistoryResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public StatsResponse stats(Long userId) {
        Map<ApplicationStatus, Long> byStatus = new EnumMap<>(ApplicationStatus.class);
        for (ApplicationStatus status : ApplicationStatus.values()) byStatus.put(status, 0L);
        long total = 0;
        for (JobApplicationRepository.StatusCount row : applications.countByStatusForUser(userId)) {
            byStatus.put(row.getStatus(), row.getTotal());
            total += row.getTotal();
        }
        return new StatsResponse(total, byStatus);
    }

    @Transactional(readOnly = true)
    public String exportCsv(Long userId, boolean archived) {
        StringBuilder csv = new StringBuilder("company,roleTitle,status,source,jobUrl,location,salaryMin,salaryMax,appliedDate,nextFollowUpDate,tags,notes,createdAt,updatedAt,archivedAt\r\n");
        Specification<JobApplication> spec = (root, q, cb) -> cb.equal(root.get("userId"), userId);
        spec = spec.and((root, q, cb) -> archived
                ? cb.isNotNull(root.get("archivedAt")) : cb.isNull(root.get("archivedAt")));

        for (int pageNumber = 0; ; pageNumber++) {
            Page<JobApplication> page = applications.findAll(spec, PageRequest.of(pageNumber, EXPORT_PAGE_SIZE,
                    Sort.by(Sort.Direction.ASC, "id")));
            Map<Long, List<String>> tagsByApplication = loadTags(userId, page.getContent());
            for (JobApplication app : page.getContent()) {
                List<String> values = List.of(
                        cell(app.getCompany()), cell(app.getRoleTitle()), cell(app.getStatus().name()),
                        cell(app.getSource().name()), cell(app.getJobUrl()), cell(app.getLocation()),
                        cell(app.getSalaryMin()), cell(app.getSalaryMax()), cell(app.getAppliedDate()),
                        cell(app.getNextFollowUpDate()), cell(String.join(";", tagsByApplication.getOrDefault(app.getId(), List.of()))),
                        cell(app.getNotes()), cell(app.getCreatedAt()), cell(app.getUpdatedAt()), cell(app.getArchivedAt()));
                csv.append(String.join(",", values)).append("\r\n");
            }
            if (!page.hasNext()) break;
        }
        return csv.toString();
    }

    @Override
    @Transactional(readOnly = true)
    public void requireOwnedActiveApplication(Long userId, Long applicationId) {
        findOwnedActive(userId, applicationId);
    }

    @Override
    @Transactional
    public ApplicationResponse createDiscoveredApplication(Long userId, String company, String roleTitle,
                                                            String jobUrl, String location,
                                                            Integer salaryMin, Integer salaryMax) {
        return create(userId, new ApplicationRequest(company, roleTitle, ApplicationStatus.WISHLIST,
                jobUrl, location, salaryMin, salaryMax, null, null, null, List.of("discovered"),
                ApplicationSource.DISCOVERED));
    }

    private JobApplication findOwnedActive(Long userId, Long id) {
        return applications.findByIdAndUserIdAndArchivedAtIsNull(id, userId)
                .orElseThrow(() -> new NotFoundException("Application not found"));
    }

    private void apply(JobApplication target, ApplicationRequest request, boolean creating) {
        if (request.salaryMin() != null && request.salaryMax() != null
                && request.salaryMin() > request.salaryMax()) {
            throw new BadRequestException("salaryMax must be greater than or equal to salaryMin", "salaryMax");
        }
        if (request.appliedDate() != null && request.nextFollowUpDate() != null
                && request.nextFollowUpDate().isBefore(request.appliedDate())) {
            throw new BadRequestException("nextFollowUpDate must be on or after appliedDate", "nextFollowUpDate");
        }
        target.setCompany(request.company().trim());
        target.setRoleTitle(request.roleTitle().trim());
        target.setStatus(request.status());
        target.setJobUrl(blankToNull(request.jobUrl()));
        target.setLocation(blankToNull(request.location()));
        target.setSalaryMin(request.salaryMin());
        target.setSalaryMax(request.salaryMax());
        target.setAppliedDate(request.appliedDate());
        target.setNextFollowUpDate(request.nextFollowUpDate());
        target.setNotes(blankToNull(request.notes()));
        if (request.source() != null) target.setSource(request.source());
        else if (creating) target.setSource(ApplicationSource.MANUAL);
    }

    private void recordStatusChange(Long userId, JobApplication application, ApplicationStatus previous,
                                    ApplicationStatus next) {
        if (previous == next) return;
        history.save(new ApplicationStatusHistory(userId, application.getId(), previous, next, Instant.now()));
    }

    private void queueActivity(Long userId, JobApplication app, String action, String key) {
        if (mailQueue != null) mailQueue.enqueue(userId, "APPLICATION_ACTIVITY", "JobTrack application update",
                action + ": " + app.getRoleTitle() + " at " + app.getCompany(), key);
    }

    private void replaceTags(Long userId, Long applicationId, Collection<String> rawTags) {
        tags.deleteForApplication(userId, applicationId);
        if (rawTags == null || rawTags.isEmpty()) return;
        Map<String, String> unique = new LinkedHashMap<>();
        for (String rawTag : rawTags) {
            if (rawTag == null || rawTag.isBlank()) continue;
            String tag = rawTag.trim();
            unique.putIfAbsent(tag.toLowerCase(Locale.ROOT), tag);
        }
        List<ApplicationTag> rows = unique.values().stream()
                .map(tag -> new ApplicationTag(userId, applicationId, tag)).toList();
        tags.saveAll(rows);
    }

    private Map<Long, List<String>> loadTags(Long userId, Collection<JobApplication> page) {
        if (page.isEmpty()) return Map.of();
        List<Long> ids = page.stream().map(JobApplication::getId).toList();
        Map<Long, List<String>> result = new LinkedHashMap<>();
        for (ApplicationTag tag : tags.findForApplications(userId, ids)) {
            result.computeIfAbsent(tag.getApplicationId(), ignored -> new ArrayList<>()).add(tag.getTag());
        }
        result.replaceAll((id, values) -> values.stream().sorted(String.CASE_INSENSITIVE_ORDER).toList());
        return result;
    }

    private ApplicationResponse response(JobApplication app, Map<Long, List<String>> tagsByApplication) {
        return ApplicationResponse.from(app, tagsByApplication.getOrDefault(app.getId(), List.of()));
    }

    private String cell(Object value) {
        String raw = value == null ? "" : value.toString();
        String first = raw.stripLeading();
        if (!first.isEmpty() && "=+-@".indexOf(first.charAt(0)) >= 0) raw = "'" + raw;
        return "\"" + raw.replace("\"", "\"\"") + "\"";
    }

    private void evictAnalyticsAfterCommit(Long userId) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) { analyticsCache.evict(userId); return; }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() { analyticsCache.evict(userId); }
        });
    }

    /** "field" or "field,asc|desc". Only whitelisted fields are accepted; id is appended for stable paging. */
    private Sort parseSort(String sort) {
        String[] parts = (sort == null || sort.isBlank() ? "createdAt,desc" : sort).split(",");
        String field = parts[0].trim();
        if (!SORTABLE_FIELDS.contains(field)) {
            throw new BadRequestException("Cannot sort by '" + field + "'. Allowed: "
                    + String.join(", ", new TreeSet<>(SORTABLE_FIELDS)), "sort");
        }
        Sort.Direction direction = Sort.Direction.ASC;
        if (parts.length > 1) {
            String dir = parts[1].trim().toLowerCase(Locale.ROOT);
            if (dir.equals("desc")) direction = Sort.Direction.DESC;
            else if (!dir.equals("asc")) {
                throw new BadRequestException("Sort direction must be 'asc' or 'desc'", "sort");
            }
        }
        return Sort.by(direction, field).and(Sort.by(Sort.Direction.DESC, "id"));
    }

    private static String escapeLike(String raw) {
        return raw.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
