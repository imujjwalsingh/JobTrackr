package com.jobtrackr.insights.service;

import static com.jobtrackr.insights.repository.InsightsQueries.percent;

import com.jobtrackr.insights.repository.InsightsQueries;
import com.jobtrackr.insights.repository.InsightsQueries.FunnelRow;
import com.jobtrackr.insights.repository.InsightsQueries.SourceRow;
import com.jobtrackr.insights.web.dto.InsightsResponse;
import com.jobtrackr.insights.web.dto.InsightsResponse.FunnelStep;
import com.jobtrackr.insights.web.dto.InsightsResponse.SourceStats;
import com.jobtrackr.insights.web.dto.InsightsResponse.Summary;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InsightsService {

    private static final int TOP_SKILLS = 15;

    private final InsightsQueries queries;

    public InsightsService(InsightsQueries queries) {
        this.queries = queries;
    }

    /** Read-only transaction: all five queries see one consistent snapshot. */
    @Transactional(readOnly = true)
    public InsightsResponse dashboard(UUID userId) {
        Map<String, Long> byStage = queries.countByStage(userId);
        List<SourceRow> sources = queries.bySource(userId);
        FunnelRow funnel = queries.funnel(userId);

        long total = byStage.values().stream().mapToLong(Long::longValue).sum();
        long applied = sources.stream().mapToLong(SourceRow::applied).sum();
        long responses = sources.stream().mapToLong(SourceRow::responses).sum();
        long callbacks = sources.stream().mapToLong(SourceRow::callbacks).sum();
        Summary summary = new Summary(total, byStage, applied, responses, callbacks, funnel.offers(),
                percent(responses, applied), percent(callbacks, applied));

        List<SourceStats> bySource = sources.stream()
                .map(s -> new SourceStats(s.source(), s.applied(), s.responses(), s.callbacks(),
                        percent(s.responses(), s.applied()), percent(s.callbacks(), s.applied())))
                .toList();

        List<FunnelStep> steps = List.of(
                new FunnelStep("Tracked", funnel.total(), 100),
                new FunnelStep("Applied", funnel.applied(), percent(funnel.applied(), funnel.total())),
                new FunnelStep("Callback", funnel.callbacks(), percent(funnel.callbacks(), funnel.applied())),
                new FunnelStep("Interview", funnel.interviews(), percent(funnel.interviews(), funnel.callbacks())),
                new FunnelStep("Offer", funnel.offers(), percent(funnel.offers(), funnel.interviews())));

        return new InsightsResponse(summary, bySource, queries.byResumeVersion(userId),
                queries.topSkills(userId, TOP_SKILLS), steps);
    }
}
