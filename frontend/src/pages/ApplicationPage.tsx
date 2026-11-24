import { useEffect, useState, type FormEvent } from "react";
import { Link, useNavigate, useParams } from "react-router";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ApiError, api, json } from "../api/client";
import {
  SOURCES,
  type Application,
  type ApplicationInput,
  type JobDescription,
  type MatchReport,
  type MatchReportSummary,
  type Resume,
  type Source,
  type Stage,
  type StageHistoryEntry,
} from "../api/types";
import { Badge, Button, Card, ErrorBanner, PageLoader, StageBadge, formatDate, label } from "../components/ui";

function toInput(app: Application): ApplicationInput {
  return {
    company: app.company,
    role: app.role,
    jobUrl: app.jobUrl,
    location: app.location,
    source: app.source,
    salaryMin: app.salaryMin,
    salaryMax: app.salaryMax,
    salaryCurrency: app.salaryCurrency,
    referralContact: app.referralContact,
    appliedOn: app.appliedOn,
    notes: app.notes,
    jobDescriptionId: app.jobDescriptionId,
    resumeVersionId: app.resumeVersionId,
    version: app.version,
  };
}

export function ApplicationPage() {
  const { id } = useParams<{ id: string }>();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const appQuery = useQuery({ queryKey: ["application", id], queryFn: () => api<Application>(`/api/v1/applications/${id}`) });
  const history = useQuery({
    queryKey: ["application", id, "history"],
    queryFn: () => api<StageHistoryEntry[]>(`/api/v1/applications/${id}/history`),
  });

  const refresh = (updated?: Application) => {
    if (updated) {
      queryClient.setQueryData(["application", id], updated);
    }
    queryClient.invalidateQueries({ queryKey: ["application", id] });
    queryClient.invalidateQueries({ queryKey: ["board"] });
  };

  const update = useMutation({
    mutationFn: (input: ApplicationInput) => api<Application>(`/api/v1/applications/${id}`, { method: "PUT", body: json(input) }),
    onSuccess: refresh,
  });
  const move = useMutation({
    mutationFn: (stage: Stage) => api<Application>(`/api/v1/applications/${id}/stage`, { method: "POST", body: json({ stage }) }),
    onSuccess: refresh,
  });
  const remove = useMutation({
    mutationFn: () => api<void>(`/api/v1/applications/${id}`, { method: "DELETE" }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["board"] });
      navigate("/");
    },
  });

  if (appQuery.isPending) {
    return <PageLoader />;
  }
  if (appQuery.isError) {
    return <ErrorBanner error={appQuery.error} />;
  }
  const app = appQuery.data;
  const link = (changes: Partial<ApplicationInput>) => update.mutate({ ...toInput(app), ...changes });

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <Link to="/" className="text-sm text-slate-500 hover:underline">← Board</Link>
          <h1 className="mt-1 text-2xl font-semibold">{app.company}</h1>
          <p className="text-slate-600 dark:text-slate-400">{app.role}</p>
          <div className="mt-2 flex items-center gap-2">
            <StageBadge stage={app.stage} />
            <span className="text-xs text-slate-500">since {formatDate(app.stageChangedAt)}</span>
          </div>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          {app.allowedNextStages.map((stage) => (
            <Button key={stage} variant="secondary" busy={move.isPending && move.variables === stage} onClick={() => move.mutate(stage)}>
              → {label(stage)}
            </Button>
          ))}
          <Button
            variant="ghost"
            onClick={() => window.confirm(`Delete the ${app.company} application?`) && remove.mutate()}
            busy={remove.isPending}
          >
            Delete
          </Button>
        </div>
      </div>
      <ErrorBanner error={move.error ?? remove.error} />

      <div className="grid gap-6 lg:grid-cols-5">
        <div className="space-y-6 lg:col-span-3">
          <DetailsForm app={app} saving={update.isPending} error={update.error} onSave={(input) => update.mutate(input)} />
          <Card title="Timeline">
            <ol className="relative space-y-4 border-l border-slate-200 pl-5 dark:border-slate-800">
              {history.data?.map((h) => (
                <li key={h.id}>
                  <span className="absolute -left-1.5 mt-1.5 h-3 w-3 rounded-full border-2 border-white bg-brand-500 dark:border-slate-900" />
                  <div className="flex flex-wrap items-center gap-2 text-sm">
                    {h.fromStage && <><StageBadge stage={h.fromStage} /><span className="text-slate-400">→</span></>}
                    <StageBadge stage={h.toStage} />
                    <span className="text-xs text-slate-500">{new Date(h.changedAt).toLocaleString()}</span>
                  </div>
                  {h.note && <p className="mt-1 text-sm text-slate-600 dark:text-slate-400">{h.note}</p>}
                </li>
              ))}
            </ol>
          </Card>
        </div>
        <div className="space-y-6 lg:col-span-2">
          <JobDescriptionCard app={app} onLinked={(jdId) => link({ jobDescriptionId: jdId })} />
          <MatchCard app={app} onResumeVersion={(versionId) => link({ resumeVersionId: versionId })} />
        </div>
      </div>
    </div>
  );
}

function DetailsForm({ app, saving, error, onSave }: { app: Application; saving: boolean; error: unknown; onSave: (input: ApplicationInput) => void }) {
  const [form, setForm] = useState(() => toInput(app));
  useEffect(() => setForm(toInput(app)), [app]);
  const conflict = error instanceof ApiError && error.status === 409;

  const text = (key: keyof ApplicationInput) => ({
    value: (form[key] as string | null | undefined) ?? "",
    onChange: (e: { target: { value: string } }) => setForm({ ...form, [key]: e.target.value || null }),
  });
  const number = (key: "salaryMin" | "salaryMax") => ({
    value: form[key] ?? "",
    onChange: (e: { target: { value: string } }) => setForm({ ...form, [key]: e.target.value === "" ? null : Number(e.target.value) }),
  });

  function submit(e: FormEvent) {
    e.preventDefault();
    onSave({ ...form, salaryCurrency: form.salaryCurrency ? form.salaryCurrency.toUpperCase() : null });
  }

  return (
    <Card title="Details">
      <form onSubmit={submit} className="space-y-4">
        {conflict ? (
          <ErrorBanner error={new Error("Someone (maybe you, in another tab) changed this application. Reload the page and re-apply your edits.")} />
        ) : (
          <ErrorBanner error={error} />
        )}
        <div className="grid gap-3 sm:grid-cols-2">
          <div><label className="label">Company</label><input className="input" required {...text("company")} /></div>
          <div><label className="label">Role</label><input className="input" required {...text("role")} /></div>
          <div>
            <label className="label">Source</label>
            <select className="input" value={form.source} onChange={(e) => setForm({ ...form, source: e.target.value as Source })}>
              {SOURCES.map((s) => <option key={s} value={s}>{label(s)}</option>)}
            </select>
          </div>
          <div><label className="label">Applied on</label><input type="date" className="input" {...text("appliedOn")} /></div>
          <div><label className="label">Location</label><input className="input" {...text("location")} /></div>
          <div><label className="label">Referral contact</label><input className="input" {...text("referralContact")} /></div>
          <div className="sm:col-span-2"><label className="label">Job URL</label><input type="url" className="input" {...text("jobUrl")} /></div>
          <div className="grid grid-cols-3 gap-2 sm:col-span-2">
            <div><label className="label">Salary min</label><input type="number" min={0} className="input" {...number("salaryMin")} /></div>
            <div><label className="label">Salary max</label><input type="number" min={0} className="input" {...number("salaryMax")} /></div>
            <div><label className="label">Currency</label><input className="input" maxLength={3} placeholder="INR" {...text("salaryCurrency")} /></div>
          </div>
          <div className="sm:col-span-2"><label className="label">Notes</label><textarea rows={4} className="input" {...text("notes")} /></div>
        </div>
        <div className="flex justify-end">
          <Button type="submit" busy={saving}>Save changes</Button>
        </div>
      </form>
    </Card>
  );
}

function JobDescriptionCard({ app, onLinked }: { app: Application; onLinked: (jobDescriptionId: string) => void }) {
  const queryClient = useQueryClient();
  const [replacing, setReplacing] = useState(false);
  const jd = useQuery({
    queryKey: ["jd", app.jobDescriptionId],
    queryFn: () => api<JobDescription>(`/api/v1/job-descriptions/${app.jobDescriptionId}`),
    enabled: !!app.jobDescriptionId,
    refetchInterval: (q) => (q.state.data && ["PENDING", "PROCESSING"].includes(q.state.data.status) ? 1500 : false),
  });
  const retry = useMutation({
    mutationFn: () => api<JobDescription>(`/api/v1/job-descriptions/${app.jobDescriptionId}/retry`, { method: "POST" }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["jd", app.jobDescriptionId] }),
  });

  if (!app.jobDescriptionId || replacing) {
    return (
      <Card title="Job description">
        <ImportJdForm
          onImported={(id) => {
            setReplacing(false);
            onLinked(id);
          }}
        />
      </Card>
    );
  }
  const data = jd.data;
  const required = data?.requirements.filter((r) => r.category === "SKILL" && r.priority === "REQUIRED") ?? [];
  const nice = data?.requirements.filter((r) => r.category === "SKILL" && r.priority === "NICE_TO_HAVE") ?? [];
  const responsibilities = data?.requirements.filter((r) => r.category === "RESPONSIBILITY") ?? [];

  return (
    <Card title="Job description" actions={<Button variant="ghost" onClick={() => setReplacing(true)}>Replace</Button>}>
      {jd.isPending && <PageLoader />}
      <ErrorBanner error={jd.error ?? retry.error} />
      {data && (data.status === "PENDING" || data.status === "PROCESSING") && (
        <p className="flex items-center gap-2 text-sm text-slate-500"><span className="h-2 w-2 animate-pulse rounded-full bg-brand-500" />Analysing the job description…</p>
      )}
      {data?.status === "FAILED" && (
        <div className="space-y-3">
          <ErrorBanner error={new Error(data.failureReason ?? "Import failed")} />
          <Button variant="secondary" busy={retry.isPending} onClick={() => retry.mutate()}>Retry</Button>
        </div>
      )}
      {data?.status === "READY" && (
        <div className="space-y-4 text-sm">
          <div className="text-slate-600 dark:text-slate-400">
            <p className="font-medium text-slate-900 dark:text-slate-100">{data.roleTitle ?? "Untitled role"}</p>
            <p>
              {[data.company, data.location, data.minYearsExperience != null ? `${data.minYearsExperience}+ yrs` : null].filter(Boolean).join(" · ") || "—"}
            </p>
            <p className="mt-1 text-xs">Extracted by {data.extractedBy}</p>
          </div>
          <SkillChips title="Required skills" skills={required.map((r) => r.text)} tone="brand" />
          <SkillChips title="Nice to have" skills={nice.map((r) => r.text)} tone="slate" />
          {responsibilities.length > 0 && (
            <details>
              <summary className="cursor-pointer text-xs font-medium tracking-wide text-slate-500 uppercase">
                Responsibilities ({responsibilities.length})
              </summary>
              <ul className="mt-2 list-disc space-y-1 pl-5 text-slate-700 dark:text-slate-300">
                {responsibilities.map((r) => <li key={r.id}>{r.text}</li>)}
              </ul>
            </details>
          )}
        </div>
      )}
    </Card>
  );
}

function SkillChips({ title, skills, tone }: { title: string; skills: string[]; tone: "brand" | "slate" }) {
  if (skills.length === 0) {
    return null;
  }
  return (
    <div>
      <p className="label">{title}</p>
      <div className="flex flex-wrap gap-1.5">{skills.map((s) => <Badge key={s} tone={tone}>{s}</Badge>)}</div>
    </div>
  );
}

function ImportJdForm({ onImported }: { onImported: (id: string) => void }) {
  const [mode, setMode] = useState<"text" | "url">("text");
  const [value, setValue] = useState("");
  const importJd = useMutation({
    mutationFn: () =>
      api<JobDescription>("/api/v1/job-descriptions", { method: "POST", body: json(mode === "text" ? { text: value } : { url: value }) }),
    onSuccess: (jd) => onImported(jd.id),
  });

  return (
    <form
      className="space-y-3"
      onSubmit={(e) => {
        e.preventDefault();
        importJd.mutate();
      }}
    >
      <p className="text-sm text-slate-500 dark:text-slate-400">
        Paste the job description (most reliable) or a link. Skills and responsibilities are extracted automatically.
      </p>
      <div className="inline-flex rounded-lg border border-slate-200 p-0.5 text-sm dark:border-slate-700">
        {(["text", "url"] as const).map((m) => (
          <button
            key={m}
            type="button"
            onClick={() => setMode(m)}
            className={`rounded-md px-3 py-1 ${mode === m ? "bg-brand-600 text-white" : "text-slate-600 dark:text-slate-300"}`}
          >
            {m === "text" ? "Paste text" : "URL"}
          </button>
        ))}
      </div>
      <ErrorBanner error={importJd.error} />
      {mode === "text" ? (
        <textarea className="input" rows={8} value={value} onChange={(e) => setValue(e.target.value)} placeholder="Paste the full job description…" required />
      ) : (
        <input className="input" type="url" value={value} onChange={(e) => setValue(e.target.value)} placeholder="https://careers.example.com/jobs/123" required />
      )}
      <Button type="submit" busy={importJd.isPending}>Import</Button>
    </form>
  );
}

function MatchCard({ app, onResumeVersion }: { app: Application; onResumeVersion: (versionId: string | null) => void }) {
  const navigate = useNavigate();
  const resumes = useQuery({ queryKey: ["resumes"], queryFn: () => api<Resume[]>("/api/v1/resumes") });
  const jd = useQuery({
    queryKey: ["jd", app.jobDescriptionId],
    queryFn: () => api<JobDescription>(`/api/v1/job-descriptions/${app.jobDescriptionId}`),
    enabled: !!app.jobDescriptionId,
  });
  const reports = useQuery({
    queryKey: ["match-reports", app.id],
    queryFn: () => api<MatchReportSummary[]>(`/api/v1/match-reports?applicationId=${app.id}`),
  });
  const analyse = useMutation({
    mutationFn: () =>
      api<MatchReport>("/api/v1/match-reports", {
        method: "POST",
        body: json({ jobDescriptionId: app.jobDescriptionId, resumeVersionId: app.resumeVersionId, applicationId: app.id }),
      }),
    onSuccess: (report) => navigate(`/match-reports/${report.id}`),
  });

  const versions = resumes.data?.flatMap((r) => r.versions.map((v) => ({ ...v, resumeName: r.name }))) ?? [];
  const selected = versions.find((v) => v.id === app.resumeVersionId);
  const ready = jd.data?.status === "READY" && selected?.status === "READY";

  return (
    <Card title="Resume match">
      <div className="space-y-4 text-sm">
        <div>
          <label className="label" htmlFor="resume-version">Resume version used</label>
          {versions.length === 0 ? (
            <p className="text-slate-500">
              No resumes yet. <Link to="/resumes" className="text-brand-600 hover:underline">Upload a LaTeX resume</Link>.
            </p>
          ) : (
            <select
              id="resume-version"
              className="input"
              value={app.resumeVersionId ?? ""}
              onChange={(e) => onResumeVersion(e.target.value || null)}
            >
              <option value="">— none —</option>
              {versions.map((v) => (
                <option key={v.id} value={v.id}>
                  {v.resumeName} · v{v.versionNumber} ({v.label}){v.status !== "READY" ? ` · ${label(v.status)}` : ""}
                </option>
              ))}
            </select>
          )}
        </div>
        <ErrorBanner error={analyse.error} />
        <Button className="w-full" disabled={!ready} busy={analyse.isPending} onClick={() => analyse.mutate()}>
          Analyse match
        </Button>
        {!ready && (
          <p className="text-xs text-slate-500">Needs an analysed job description and a processed resume version.</p>
        )}
        {reports.data && reports.data.length > 0 && (
          <div>
            <p className="label">Previous reports</p>
            <ul className="divide-y divide-slate-100 dark:divide-slate-800">
              {reports.data.map((r) => (
                <li key={r.id}>
                  <Link to={`/match-reports/${r.id}`} className="flex items-center justify-between py-2 hover:underline">
                    <span>{formatDate(r.createdAt)}</span>
                    <span className="font-medium">{r.overallScore != null ? `${r.overallScore}/100` : label(r.status)}</span>
                  </Link>
                </li>
              ))}
            </ul>
          </div>
        )}
      </div>
    </Card>
  );
}
