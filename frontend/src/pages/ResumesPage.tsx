import { useState, type FormEvent } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, download } from "../api/client";
import type { Resume, ResumeVersion, ResumeVersionSummary } from "../api/types";
import { Badge, Button, Card, EmptyState, ErrorBanner, PageLoader, formatDate, label } from "../components/ui";

export function ResumesPage() {
  const resumes = useQuery({
    queryKey: ["resumes"],
    queryFn: () => api<Resume[]>("/api/v1/resumes"),
    refetchInterval: (q) => (q.state.data?.some((r) => r.versions.some((v) => v.status === "PROCESSING")) ? 2000 : false),
  });

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold">Resumes</h1>
        <p className="text-sm text-slate-500 dark:text-slate-400">
          Upload your LaTeX source. Every tailored version is kept, so you always know what each company received.
        </p>
      </div>
      <UploadCard />
      {resumes.isPending && <PageLoader />}
      <ErrorBanner error={resumes.error} />
      {resumes.data?.length === 0 && (
        <EmptyState title="No resumes yet">
          Try the <a href="/sample-resume.tex" download className="text-brand-600 hover:underline">sample resume</a> to see how it works.
        </EmptyState>
      )}
      {resumes.data?.map((resume) => <ResumeCard key={resume.id} resume={resume} />)}
    </div>
  );
}

function UploadCard() {
  const queryClient = useQueryClient();
  const [file, setFile] = useState<File | null>(null);
  const [name, setName] = useState("");
  const upload = useMutation({
    mutationFn: () => {
      const form = new FormData();
      form.append("file", file!);
      if (name.trim()) {
        form.append("name", name.trim());
      }
      return api<Resume>("/api/v1/resumes", { method: "POST", body: form });
    },
    onSuccess: () => {
      setFile(null);
      setName("");
      queryClient.invalidateQueries({ queryKey: ["resumes"] });
    },
  });

  function submit(e: FormEvent) {
    e.preventDefault();
    upload.mutate();
  }

  return (
    <Card title="Upload a resume">
      <form onSubmit={submit} className="flex flex-wrap items-end gap-3">
        <div className="min-w-60 flex-1">
          <label className="label" htmlFor="tex">LaTeX file (.tex)</label>
          <input
            id="tex"
            type="file"
            accept=".tex"
            className="input file:mr-3 file:rounded-md file:border-0 file:bg-brand-50 file:px-3 file:py-1 file:text-brand-700"
            onChange={(e) => setFile(e.target.files?.[0] ?? null)}
            required
          />
        </div>
        <div className="min-w-48 flex-1">
          <label className="label" htmlFor="resume-name">Name (optional)</label>
          <input id="resume-name" className="input" value={name} onChange={(e) => setName(e.target.value)} placeholder="Backend resume" />
        </div>
        <Button type="submit" busy={upload.isPending} disabled={!file}>Upload</Button>
      </form>
      <div className="mt-3"><ErrorBanner error={upload.error} /></div>
      <p className="mt-3 text-xs text-slate-500">
        Supports plain <code>\item</code> lists and <code>\resumeItem{"{…}"}</code>-style templates.{" "}
        <a href="/sample-resume.tex" download className="text-brand-600 hover:underline">Download a sample</a>.
      </p>
    </Card>
  );
}

function ResumeCard({ resume }: { resume: Resume }) {
  const queryClient = useQueryClient();
  const [open, setOpen] = useState<string | null>(null);
  const remove = useMutation({
    mutationFn: () => api<void>(`/api/v1/resumes/${resume.id}`, { method: "DELETE" }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["resumes"] }),
  });

  return (
    <Card
      title={resume.name}
      actions={
        <Button variant="ghost" busy={remove.isPending} onClick={() => window.confirm(`Delete "${resume.name}" and all its versions?`) && remove.mutate()}>
          Delete
        </Button>
      }
    >
      <ErrorBanner error={remove.error} />
      <ul className="divide-y divide-slate-100 dark:divide-slate-800">
        {resume.versions.map((v) => (
          <li key={v.id} className="py-3">
            <VersionRow version={v} expanded={open === v.id} onToggle={() => setOpen(open === v.id ? null : v.id)} />
            {open === v.id && <ChunkList versionId={v.id} />}
          </li>
        ))}
      </ul>
    </Card>
  );
}

function VersionRow({ version, expanded, onToggle }: { version: ResumeVersionSummary; expanded: boolean; onToggle: () => void }) {
  const [error, setError] = useState<unknown>(null);
  const tone = version.status === "READY" ? "green" : version.status === "FAILED" ? "rose" : "amber";
  return (
    <div className="flex flex-wrap items-center gap-3 text-sm">
      <span className="font-mono font-medium">v{version.versionNumber}</span>
      <span className="flex-1">{version.label}</span>
      <Badge tone={tone}>{label(version.status)}</Badge>
      <span className="text-xs text-slate-500">{formatDate(version.createdAt)}</span>
      <Button variant="ghost" onClick={onToggle}>{expanded ? "Hide" : "Chunks"}</Button>
      <Button
        variant="secondary"
        onClick={() => download(`/api/v1/resume-versions/${version.id}/export`, `resume-v${version.versionNumber}.tex`).catch(setError)}
      >
        .tex
      </Button>
      {error != null && <div className="w-full"><ErrorBanner error={error} /></div>}
    </div>
  );
}

const KIND_TONE = { BULLET: "brand", SKILLS: "violet", ENTRY: "slate", TEXT: "sky" } as const;

function ChunkList({ versionId }: { versionId: string }) {
  const version = useQuery({ queryKey: ["resume-version", versionId], queryFn: () => api<ResumeVersion>(`/api/v1/resume-versions/${versionId}`) });
  if (version.isPending) {
    return <PageLoader />;
  }
  if (version.isError) {
    return <ErrorBanner error={version.error} />;
  }
  return (
    <ul className="mt-3 space-y-1.5 rounded-lg bg-slate-50 p-3 text-sm dark:bg-slate-950">
      {version.data.chunks.map((c) => (
        <li key={c.id} className="flex gap-2">
          <span className="w-24 shrink-0 text-xs text-slate-500">{label(c.section)}</span>
          <Badge tone={KIND_TONE[c.kind]}>{label(c.kind)}</Badge>
          <span className="flex-1">{c.text}</span>
        </li>
      ))}
    </ul>
  );
}
