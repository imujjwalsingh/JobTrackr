package com.jobtrackr.matcher.service;

import com.jobtrackr.common.error.ConflictException;
import com.jobtrackr.common.error.NotFoundException;
import com.jobtrackr.common.events.EntityEvent;
import com.jobtrackr.common.events.EventPublisher;
import com.jobtrackr.common.events.Topics;
import com.jobtrackr.jd.service.JobDescriptionService;
import com.jobtrackr.jd.service.JobDescriptionView;
import com.jobtrackr.matcher.domain.MatchReport;
import com.jobtrackr.matcher.domain.MatchStatus;
import com.jobtrackr.matcher.domain.RewriteSuggestion;
import com.jobtrackr.matcher.domain.SuggestionStatus;
import com.jobtrackr.matcher.repository.MatchReportRepository;
import com.jobtrackr.matcher.repository.RewriteSuggestionRepository;
import com.jobtrackr.matcher.scoring.MatchResult.MatchDetails;
import com.jobtrackr.matcher.web.dto.CreateMatchRequest;
import com.jobtrackr.matcher.web.dto.MatchReportResponse;
import com.jobtrackr.matcher.web.dto.MatchReportSummary;
import com.jobtrackr.matcher.web.dto.SuggestionResponse;
import com.jobtrackr.resume.service.ResumeService;
import com.jobtrackr.resume.service.ResumeVersionView;
import com.jobtrackr.resume.web.dto.ResumeVersionSummary;
import com.jobtrackr.tracker.service.JobApplicationService;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@Transactional
public class MatchService {

    private final MatchReportRepository reports;
    private final RewriteSuggestionRepository suggestions;
    private final JobDescriptionService jobDescriptions;
    private final ResumeService resumes;
    private final JobApplicationService applications;
    private final EventPublisher events;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public MatchService(MatchReportRepository reports, RewriteSuggestionRepository suggestions,
            JobDescriptionService jobDescriptions, ResumeService resumes, JobApplicationService applications,
            EventPublisher events, JsonMapper jsonMapper, Clock clock) {
        this.reports = reports;
        this.suggestions = suggestions;
        this.jobDescriptions = jobDescriptions;
        this.resumes = resumes;
        this.applications = applications;
        this.events = events;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    /** Validates inputs are ready and owned, then hands the work to the async worker via the outbox. */
    public MatchReportResponse requestMatch(UUID userId, CreateMatchRequest request) {
        JobDescriptionView jd = jobDescriptions.getView(userId, request.jobDescriptionId());
        if (!jd.ready()) {
            throw new ConflictException("JD_NOT_READY", "The job description is still being analysed (or failed)");
        }
        ResumeVersionView version = resumes.getVersionView(userId, request.resumeVersionId());
        if (!version.ready()) {
            throw new ConflictException("RESUME_NOT_READY", "The resume version is still being processed (or failed)");
        }
        if (request.applicationId() != null) {
            applications.getSnapshot(userId, request.applicationId());
        }
        MatchReport report = reports.save(new MatchReport(userId, request.jobDescriptionId(),
                request.resumeVersionId(), request.applicationId()));
        events.publish(Topics.MATCH_REQUESTED, report.getId().toString(), new EntityEvent(report.getId(), userId));
        return toResponse(report);
    }

    @Transactional(readOnly = true)
    public MatchReportResponse get(UUID userId, UUID reportId) {
        return toResponse(load(userId, reportId));
    }

    @Transactional(readOnly = true)
    public List<MatchReportSummary> list(UUID userId, UUID applicationId) {
        List<MatchReport> found = applicationId == null
                ? reports.findAllByUserIdOrderByCreatedAtDesc(userId)
                : reports.findAllByUserIdAndApplicationIdOrderByCreatedAtDesc(userId, applicationId);
        return found.stream().map(MatchReportSummary::from).toList();
    }

    public SuggestionResponse decide(UUID userId, UUID reportId, UUID suggestionId, SuggestionStatus decision) {
        MatchReport report = load(userId, reportId);
        if (report.getTailoredVersionId() != null) {
            throw new ConflictException("REPORT_FINALIZED", "A tailored version was already created from this report");
        }
        RewriteSuggestion suggestion = suggestions.findByIdAndMatchReportId(suggestionId, reportId)
                .orElseThrow(() -> new NotFoundException("Suggestion", suggestionId));
        suggestion.decide(decision, clock.instant());
        return SuggestionResponse.from(suggestion);
    }

    /**
     * Applies every ACCEPTED suggestion to the report's resume version, producing a new child version, and
     * links it to the application if the report has one. One local transaction spans three modules: a
     * benefit of the modular monolith (as microservices this would need a saga).
     */
    public ResumeVersionSummary createTailoredVersion(UUID userId, UUID reportId) {
        MatchReport report = load(userId, reportId);
        if (report.getStatus() != MatchStatus.DONE) {
            throw new ConflictException("REPORT_NOT_DONE", "The match report is not finished yet");
        }
        if (report.getTailoredVersionId() != null) {
            throw new ConflictException("REPORT_FINALIZED", "A tailored version was already created from this report");
        }
        Map<UUID, String> accepted = new LinkedHashMap<>();
        suggestions.findAllByMatchReportIdOrderByCreatedAt(reportId).stream()
                .filter(s -> s.getStatus() == SuggestionStatus.ACCEPTED)
                .forEach(s -> accepted.put(s.getChunkId(), s.getSuggestedText()));
        if (accepted.isEmpty()) {
            throw new ConflictException("NO_ACCEPTED_SUGGESTIONS", "Accept at least one suggestion first");
        }
        JobDescriptionView jd = jobDescriptions.getView(userId, report.getJobDescriptionId());
        ResumeVersionSummary created = resumes.createDerivedVersion(userId, report.getResumeVersionId(), accepted,
                tailoredLabel(jd));
        report.recordTailoredVersion(created.id());
        if (report.getApplicationId() != null) {
            applications.linkResumeVersion(userId, report.getApplicationId(), created.id());
        }
        return created;
    }

    private static String tailoredLabel(JobDescriptionView jd) {
        String role = jd.roleTitle() == null ? "role" : jd.roleTitle();
        return jd.company() == null ? "Tailored: " + role : "Tailored: " + role + " @ " + jd.company();
    }

    private MatchReport load(UUID userId, UUID reportId) {
        return reports.findByIdAndUserId(reportId, userId)
                .orElseThrow(() -> new NotFoundException("Match report", reportId));
    }

    private MatchReportResponse toResponse(MatchReport report) {
        MatchDetails details = report.getDetailsJson() == null ? null
                : jsonMapper.readValue(report.getDetailsJson(), MatchDetails.class);
        List<SuggestionResponse> list = report.getId() == null ? List.of()
                : suggestions.findAllByMatchReportIdOrderByCreatedAt(report.getId()).stream()
                        .map(SuggestionResponse::from)
                        .toList();
        return MatchReportResponse.from(report, details, list);
    }
}
