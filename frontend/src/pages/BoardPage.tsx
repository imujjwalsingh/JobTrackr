import { useState, type DragEvent, type FormEvent } from "react";
import { Link } from "react-router";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, json } from "../api/client";
import { SOURCES, type Application, type BoardColumn, type FollowUp, type Source, type Stage } from "../api/types";
import { Badge, Button, EmptyState, ErrorBanner, Modal, PageLoader, STAGE_TONE, daysSince, label } from "../components/ui";

export function BoardPage() {
  const queryClient = useQueryClient();
  const board = useQuery({ queryKey: ["board"], queryFn: () => api<BoardColumn[]>("/api/v1/applications/board") });
  const followUps = useQuery({ queryKey: ["follow-ups"], queryFn: () => api<FollowUp[]>("/api/v1/follow-ups") });
  const [dragging, setDragging] = useState<Application | null>(null);
  const [showNew, setShowNew] = useState(false);

  // Optimistic move: the card jumps columns immediately and is rolled back if the API says no.
  const move = useMutation({
    mutationFn: ({ app, stage }: { app: Application; stage: Stage }) =>
      api<Application>(`/api/v1/applications/${app.id}/stage`, { method: "POST", body: json({ stage }) }),
    onMutate: async ({ app, stage }) => {
      await queryClient.cancelQueries({ queryKey: ["board"] });
      const previous = queryClient.getQueryData<BoardColumn[]>(["board"]);
      queryClient.setQueryData<BoardColumn[]>(["board"], (columns) =>
        columns?.map((col) => ({
          ...col,
          applications:
            col.stage === stage
              ? [{ ...app, stage, allowedNextStages: [] }, ...col.applications]
              : col.applications.filter((a) => a.id !== app.id),
        })),
      );
      return { previous };
    },
    onError: (_err, _vars, context) => queryClient.setQueryData(["board"], context?.previous),
    onSettled: () => {
      queryClient.invalidateQueries({ queryKey: ["board"] });
      queryClient.invalidateQueries({ queryKey: ["follow-ups"] });
      queryClient.invalidateQueries({ queryKey: ["insights"] });
    },
  });

  if (board.isPending) {
    return <PageLoader />;
  }
  if (board.isError) {
    return <ErrorBanner error={board.error} />;
  }

  const total = board.data.reduce((sum, col) => sum + col.applications.length, 0);

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-semibold">Applications</h1>
          <p className="text-sm text-slate-500 dark:text-slate-400">
            {total} tracked · drag a card to change its stage
          </p>
        </div>
        <Button onClick={() => setShowNew(true)}>+ New application</Button>
      </div>

      {total === 0 && (
        <EmptyState title="No applications yet">
          Add the companies you are targeting: start them in Wishlist, then drag them along as things happen.
        </EmptyState>
      )}
      {followUps.data && followUps.data.length > 0 && <FollowUpBanner items={followUps.data} />}
      <ErrorBanner error={move.error} />

      <div className="flex gap-3 overflow-x-auto pb-4">
        {board.data.map((column) => (
          <Column
            key={column.stage}
            column={column}
            dragging={dragging}
            onDrop={(app) => move.mutate({ app, stage: column.stage })}
            onDragStart={setDragging}
            onDragEnd={() => setDragging(null)}
          />
        ))}
      </div>

      {showNew && <NewApplicationModal onClose={() => setShowNew(false)} />}
    </div>
  );
}

function Column({
  column,
  dragging,
  onDrop,
  onDragStart,
  onDragEnd,
}: {
  column: BoardColumn;
  dragging: Application | null;
  onDrop: (app: Application) => void;
  onDragStart: (app: Application) => void;
  onDragEnd: () => void;
}) {
  const [over, setOver] = useState(false);
  const canDrop = dragging !== null && dragging.allowedNextStages.includes(column.stage);
  const dimmed = dragging !== null && !canDrop && dragging.stage !== column.stage;

  function handleDragOver(e: DragEvent) {
    if (canDrop) {
      e.preventDefault(); // allows the drop
      setOver(true);
    }
  }

  function handleDrop(e: DragEvent) {
    e.preventDefault();
    setOver(false);
    if (dragging && canDrop) {
      onDrop(dragging);
    }
  }

  return (
    <section
      aria-label={`${label(column.stage)} column`}
      onDragOver={handleDragOver}
      onDragLeave={() => setOver(false)}
      onDrop={handleDrop}
      className={`flex w-72 shrink-0 flex-col rounded-xl border p-2 transition ${
        over
          ? "border-brand-500 bg-brand-50 dark:bg-brand-600/10"
          : canDrop
            ? "border-dashed border-brand-300 bg-slate-100/60 dark:border-brand-700 dark:bg-slate-900/60"
            : "border-transparent bg-slate-100/60 dark:bg-slate-900/60"
      } ${dimmed ? "opacity-40" : ""}`}
    >
      <header className="flex items-center justify-between px-2 py-1.5">
        <Badge tone={STAGE_TONE[column.stage]}>{label(column.stage)}</Badge>
        <span className="text-xs font-medium text-slate-500">{column.applications.length}</span>
      </header>
      <div className="mt-1 flex min-h-24 flex-col gap-2">
        {column.applications.map((app) => (
          <Link
            key={app.id}
            to={`/applications/${app.id}`}
            draggable={app.allowedNextStages.length > 0}
            onDragStart={(e) => {
              e.dataTransfer.effectAllowed = "move";
              onDragStart(app);
            }}
            onDragEnd={onDragEnd}
            className="card block cursor-grab p-3 hover:border-brand-300 active:cursor-grabbing dark:hover:border-brand-700"
          >
            <p className="font-medium leading-tight">{app.company}</p>
            <p className="mt-0.5 text-sm text-slate-600 dark:text-slate-400">{app.role}</p>
            <div className="mt-2 flex items-center justify-between text-xs text-slate-500">
              <span>{label(app.source)}</span>
              <span title="Days in this stage">{daysSince(app.stageChangedAt)}d</span>
            </div>
          </Link>
        ))}
      </div>
    </section>
  );
}

function FollowUpBanner({ items }: { items: FollowUp[] }) {
  return (
    <div className="rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm dark:border-amber-900 dark:bg-amber-950/40">
      <p className="font-medium text-amber-900 dark:text-amber-200">
        {items.length} application{items.length > 1 ? "s" : ""} waiting a week or more: time for a follow-up?
      </p>
      <ul className="mt-2 flex flex-wrap gap-2">
        {items.map((f) => (
          <li key={f.applicationId}>
            <Link
              to={`/applications/${f.applicationId}`}
              className="inline-flex rounded-full bg-white px-3 py-1 text-amber-900 shadow-sm hover:underline dark:bg-amber-900/40 dark:text-amber-100"
            >
              {f.company} · {f.daysWaiting}d
            </Link>
          </li>
        ))}
      </ul>
    </div>
  );
}

function NewApplicationModal({ onClose }: { onClose: () => void }) {
  const queryClient = useQueryClient();
  const [form, setForm] = useState({ company: "", role: "", source: "LINKEDIN" as Source, stage: "WISHLIST" as Stage, jobUrl: "", location: "" });
  const create = useMutation({
    mutationFn: () =>
      api<Application>("/api/v1/applications", {
        method: "POST",
        body: json({ ...form, jobUrl: form.jobUrl || null, location: form.location || null }),
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["board"] });
      onClose();
    },
  });

  function submit(e: FormEvent) {
    e.preventDefault();
    create.mutate();
  }

  const set = (key: keyof typeof form) => (e: { target: { value: string } }) => setForm({ ...form, [key]: e.target.value });

  return (
    <Modal title="New application" onClose={onClose}>
      <form onSubmit={submit} className="space-y-4">
        <ErrorBanner error={create.error} />
        <div className="grid grid-cols-2 gap-3">
          <div>
            <label className="label" htmlFor="company">Company</label>
            <input id="company" className="input" value={form.company} onChange={set("company")} required autoFocus />
          </div>
          <div>
            <label className="label" htmlFor="role">Role</label>
            <input id="role" className="input" value={form.role} onChange={set("role")} required />
          </div>
          <div>
            <label className="label" htmlFor="source">Source</label>
            <select id="source" className="input" value={form.source} onChange={set("source")}>
              {SOURCES.map((s) => (
                <option key={s} value={s}>{label(s)}</option>
              ))}
            </select>
          </div>
          <div>
            <label className="label" htmlFor="stage">Stage</label>
            <select id="stage" className="input" value={form.stage} onChange={set("stage")}>
              <option value="WISHLIST">Wishlist</option>
              <option value="APPLIED">Applied</option>
            </select>
          </div>
        </div>
        <div>
          <label className="label" htmlFor="jobUrl">Job posting URL</label>
          <input id="jobUrl" type="url" className="input" value={form.jobUrl} onChange={set("jobUrl")} placeholder="https://..." />
        </div>
        <div>
          <label className="label" htmlFor="location">Location</label>
          <input id="location" className="input" value={form.location} onChange={set("location")} />
        </div>
        <div className="flex justify-end gap-2">
          <Button type="button" variant="secondary" onClick={onClose}>Cancel</Button>
          <Button type="submit" busy={create.isPending}>Create</Button>
        </div>
      </form>
    </Modal>
  );
}
