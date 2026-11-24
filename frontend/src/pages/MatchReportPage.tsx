import { useState } from "react";
import { Link, useParams } from "react-router";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, download, json } from "../api/client";
import type { MatchReport, RequirementStatus, ResumeVersionSummary, Suggestion } from "../api/types";
import { Badge, Button, Card, ErrorBanner, PageLoader, formatDate, label } from "../components/ui";

const STATUS_TONE: Record<RequirementStatus, "green" | "amber" | "sky" | "rose"> = {
  MATCHED: "green",
  UNDERSOLD: "amber",
  WEAK: "sky",
  MISSING: "rose",
};

export function MatchReportPage() {
  const { id } = useParams<{ id: string }>();
  const report = useQuery({
    queryKey: ["match-report", id],
    queryFn: () => api<MatchReport>(`/api/v1/match-reports/${id}`),
    refetchInterval: (q) => (q.state.data && ["PENDING", "PROCESSING"].includes(q.state.data.status) ? 1500 : false),
  });

  if (report.isPending) {
    return <PageLoader />;
  }
  if (report.isError) {
    return <ErrorBanner error={report.error} />;
  }
  const r = report.data;
  const back = r.applicationId ? `/applications/${r.applicationId}` : "/";

  if (r.status === "PENDING" || r.status === "PROCESSING") {
    return (
      <div className="py-24 text-center">
        <span className="mx-auto mb-4 block h-3 w-3 animate-pulse rounded-full bg-brand-500" />
        <p className="font-medium">Matching your resume against the job description…</p>
        <p className="text-sm text-slate-500">Embedding search, scoring and rewrite suggestions usually take a few seconds.</p>
      </div>
    );
  }
  if (r.status === "FAILED") {
    return (
      <div className="space-y-4">
        <Link to={back} className="text-sm text-slate-500 hover:underline">← Back</Link>
        <ErrorBanner error={new Error(r.failureReason ?? "The match failed")} />
      </div>
    );
  }

  return (
    <div className="space-y-6">
      <div>
        <Link to={back} className="text-sm text-slate-500 hover:underline">← Back to application</Link>
        <h1 className="mt-1 text-2xl font-semibold">Match report</h1>
        <p className="text-sm text-slate-500">{formatDate(r.completedAt)}</p>
      </div>

      <div className="grid gap-6 md:grid-cols-3">
        <Card className="flex flex-col items-center justify-center">
          <ScoreRing score={r.overallScore ?? 0} />
          <p className="mt-2 text-sm text-slate-500">Overall match</p>
        </Card>
        <Card title="Breakdown" className="md:col-span-2">
          <div className="space-y-3">
            <ScoreBar name="Skills" hint="required skills covered (undersold counts partly)" value={r.breakdown.skills} />
            <ScoreBar name="Experience" hint="how closely bullets match the responsibilities" value={r.breakdown.experience} />
            <ScoreBar name="Keywords" hint="JD skill names present anywhere (what an ATS checks)" value={r.breakdown.keywords} />
          </div>
          <div className="mt-5 grid gap-4 sm:grid-cols-2">
            <ChipList title="Missing skills" items={r.missingSkills} tone="rose" empty="None. Every listed skill appears in your resume." />
            <ChipList title="Undersold skills" items={r.undersoldSkills} tone="amber" empty="None. Your listed skills show up in bullets." />
          </div>
        </Card>
      </div>

      <Suggestions report={r} />

      <Card title="Requirement by requirement">
        <div className="overflow-x-auto">
          <table className="w-full text-sm">
            <thead>
              <tr className="border-b border-slate-200 text-left text-xs text-slate-500 uppercase dark:border-slate-800">
                <th className="py-2 pr-3 font-medium">Status</th>
                <th className="py-2 pr-3 font-medium">Requirement</th>
                <th className="py-2 pr-3 text-right font-medium">Similarity</th>
                <th className="py-2 font-medium">Best evidence in your resume</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {r.requirements.map((q) => (
                <tr key={q.requirementId} className="align-top">
                  <td className="py-2 pr-3"><Badge tone={STATUS_TONE[q.status]}>{label(q.status)}</Badge></td>
                  <td className="py-2 pr-3">
                    {q.text}
                    {!q.required && <span className="ml-1 text-xs text-slate-500">(nice to have)</span>}
                  </td>
                  <td className="py-2 pr-3 text-right font-mono tabular-nums">{Math.round(q.similarity * 100)}%</td>
                  <td className="py-2 text-slate-600 dark:text-slate-400">
                    {q.evidenceText ?? "—"}
                    {q.keywordMatch && <span className="ml-1 text-xs text-emerald-600">(keyword)</span>}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </Card>
    </div>
  );
}

function Suggestions({ report }: { report: MatchReport }) {
  const queryClient = useQueryClient();
  const [created, setCreated] = useState<ResumeVersionSummary | null>(null);
  const [downloadError, setDownloadError] = useState<unknown>(null);
  const reviewable = report.suggestions.filter((s) => s.status !== "BLOCKED");
  const blocked = report.suggestions.filter((s) => s.status === "BLOCKED");
  const accepted = reviewable.filter((s) => s.status === "ACCEPTED").length;
  const finalized = report.tailoredVersionId !== null;

  const decide = useMutation({
    mutationFn: ({ suggestion, decision }: { suggestion: Suggestion; decision: "ACCEPTED" | "REJECTED" }) =>
      api<Suggestion>(`/api/v1/match-reports/${report.id}/suggestions/${suggestion.id}`, { method: "PATCH", body: json({ decision }) }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["match-report", report.id] }),
  });
  const tailor = useMutation({
    mutationFn: () => api<ResumeVersionSummary>(`/api/v1/match-reports/${report.id}/tailored-version`, { method: "POST" }),
    onSuccess: (version) => {
      setCreated(version);
      queryClient.invalidateQueries({ queryKey: ["match-report", report.id] });
      queryClient.invalidateQueries({ queryKey: ["resumes"] });
      if (report.applicationId) {
        queryClient.invalidateQueries({ queryKey: ["application", report.applicationId] });
      }
    },
  });
  const tailoredId = created?.id ?? report.tailoredVersionId;

  return (
    <Card
      title="Bullet rewrite suggestions"
      actions={
        !finalized && reviewable.length > 0 ? (
          <Button disabled={accepted === 0} busy={tailor.isPending} onClick={() => tailor.mutate()}>
            Create tailored resume ({accepted})
          </Button>
        ) : undefined
      }
    >
      <ErrorBanner error={decide.error ?? tailor.error ?? downloadError} />
      {report.rewriteNote && <p className="text-sm text-slate-500">{report.rewriteNote}</p>}
      {tailoredId && (
        <div className="mb-4 flex flex-wrap items-center gap-3 rounded-lg bg-emerald-50 p-3 text-sm text-emerald-900 dark:bg-emerald-950/40 dark:text-emerald-200">
          <span>
            Tailored version created{created ? ` (v${created.versionNumber})` : ""}
            {report.applicationId ? " and linked to this application." : "."}
          </span>
          <Button variant="secondary" onClick={() => download(`/api/v1/resume-versions/${tailoredId}/export`, "tailored-resume.tex").catch(setDownloadError)}>
            Download .tex
          </Button>
        </div>
      )}
      <ul className="space-y-4">
        {reviewable.map((s) => (
          <li key={s.id} className="rounded-lg border border-slate-200 p-4 dark:border-slate-800">
            <div className="grid gap-3 md:grid-cols-2">
              <div>
                <p className="label">Current</p>
                <p className="text-sm text-slate-600 dark:text-slate-400">{s.originalText}</p>
              </div>
              <div>
                <p className="label">Suggested</p>
                <p className="text-sm font-medium">{s.suggestedText}</p>
              </div>
            </div>
            {s.reason && <p className="mt-2 text-xs text-slate-500">{s.reason}</p>}
            <div className="mt-3 flex items-center gap-2">
              {!finalized ? (
                <>
                  <Button
                    variant={s.status === "ACCEPTED" ? "primary" : "secondary"}
                    onClick={() => decide.mutate({ suggestion: s, decision: "ACCEPTED" })}
                  >
                    {s.status === "ACCEPTED" ? "✓ Accepted" : "Accept"}
                  </Button>
                  <Button
                    variant={s.status === "REJECTED" ? "danger" : "ghost"}
                    onClick={() => decide.mutate({ suggestion: s, decision: "REJECTED" })}
                  >
                    {s.status === "REJECTED" ? "Rejected" : "Reject"}
                  </Button>
                </>
              ) : (
                <Badge tone={s.status === "ACCEPTED" ? "green" : "slate"}>{label(s.status)}</Badge>
              )}
            </div>
          </li>
        ))}
      </ul>
      {blocked.length > 0 && (
        <details className="mt-4">
          <summary className="cursor-pointer text-sm text-slate-500">
            {blocked.length} suggestion{blocked.length > 1 ? "s" : ""} blocked by the hallucination guard
          </summary>
          <ul className="mt-2 space-y-2">
            {blocked.map((s) => (
              <li key={s.id} className="rounded-lg bg-rose-50 p-3 text-sm dark:bg-rose-950/30">
                <p className="line-through decoration-rose-400">{s.suggestedText}</p>
                <p className="mt-1 text-xs text-rose-700 dark:text-rose-300">{s.guardReason}</p>
              </li>
            ))}
          </ul>
        </details>
      )}
    </Card>
  );
}

function ScoreRing({ score }: { score: number }) {
  const radius = 52;
  const circumference = 2 * Math.PI * radius;
  const color = score >= 75 ? "text-emerald-500" : score >= 50 ? "text-amber-500" : "text-rose-500";
  return (
    <svg viewBox="0 0 120 120" className="h-36 w-36" role="img" aria-label={`Overall match ${score} out of 100`}>
      <circle cx="60" cy="60" r={radius} className="fill-none stroke-slate-200 dark:stroke-slate-800" strokeWidth="10" />
      <circle
        cx="60"
        cy="60"
        r={radius}
        className={`fill-none stroke-current ${color}`}
        strokeWidth="10"
        strokeLinecap="round"
        strokeDasharray={circumference}
        strokeDashoffset={circumference * (1 - score / 100)}
        transform="rotate(-90 60 60)"
      />
      <text x="60" y="68" textAnchor="middle" className="fill-current text-3xl font-semibold">{score}</text>
    </svg>
  );
}

function ScoreBar({ name, hint, value }: { name: string; hint: string; value: number | null }) {
  const v = value ?? 0;
  return (
    <div>
      <div className="flex justify-between text-sm">
        <span className="font-medium">{name} <span className="text-xs font-normal text-slate-500">· {hint}</span></span>
        <span className="font-mono tabular-nums">{v}</span>
      </div>
      <div className="mt-1 h-2 rounded-full bg-slate-100 dark:bg-slate-800">
        <div className="h-2 rounded-full bg-brand-500" style={{ width: `${v}%` }} />
      </div>
    </div>
  );
}

function ChipList({ title, items, tone, empty }: { title: string; items: string[]; tone: "rose" | "amber"; empty: string }) {
  return (
    <div>
      <p className="label">{title}</p>
      {items.length === 0 ? (
        <p className="text-sm text-slate-500">{empty}</p>
      ) : (
        <div className="flex flex-wrap gap-1.5">{items.map((s) => <Badge key={s} tone={tone}>{s}</Badge>)}</div>
      )}
    </div>
  );
}
