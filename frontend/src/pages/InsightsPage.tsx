import { useState, type ReactNode } from "react";
import { useQuery } from "@tanstack/react-query";
import { api } from "../api/client";
import type { Insights } from "../api/types";
import { Card, EmptyState, ErrorBanner, PageLoader, label } from "../components/ui";

const SERIES = [
  { key: "responseRate", name: "Response rate", color: "var(--series-1)" },
  { key: "callbackRate", name: "Callback rate", color: "var(--series-2)" },
] as const;

export function InsightsPage() {
  const insights = useQuery({ queryKey: ["insights"], queryFn: () => api<Insights>("/api/v1/insights") });

  if (insights.isPending) {
    return <PageLoader />;
  }
  if (insights.isError) {
    return <ErrorBanner error={insights.error} />;
  }
  const { summary, funnel, bySource, topSkills, byResumeVersion } = insights.data;

  return (
    <div className="viz-root space-y-6">
      <div>
        <h1 className="text-2xl font-semibold">Insights</h1>
        <p className="text-sm text-slate-500 dark:text-slate-400">
          A response = any reply (callback or rejection). A callback = reached assessment, interview or offer.
        </p>
      </div>

      <div className="grid grid-cols-2 gap-3 md:grid-cols-5">
        <StatTile label="Tracked" value={summary.totalApplications} />
        <StatTile label="Applied" value={summary.applied} />
        <StatTile label="Response rate" value={`${summary.responseRate}%`} detail={`${summary.responses} of ${summary.applied}`} />
        <StatTile label="Callback rate" value={`${summary.callbackRate}%`} detail={`${summary.callbacks} of ${summary.applied}`} />
        <StatTile label="Offers" value={summary.offers} />
      </div>

      {summary.totalApplications === 0 ? (
        <EmptyState title="Nothing to analyse yet">Track a few applications and move them through stages to see your funnel.</EmptyState>
      ) : (
        <div className="grid gap-6 lg:grid-cols-2">
          <Card title="Funnel">
            <p className="-mt-2 mb-4 text-xs text-slate-500">Applications that ever reached each step · % of the previous step</p>
            <BarList
              rows={funnel.map((f, i) => ({
                key: f.step,
                name: f.step,
                value: f.count,
                display: i === 0 ? `${f.count}` : `${f.count} · ${f.conversionFromPrevious}%`,
                tip: i === 0 ? `${f.count} tracked` : `${f.count} reached ${f.step.toLowerCase()} (${f.conversionFromPrevious}% of previous step)`,
              }))}
              max={funnel[0]?.count ?? 0}
            />
          </Card>

          <Card title="Rates by source">
            <SourceRates rows={bySource.filter((s) => s.applied > 0)} />
          </Card>

          <Card title="Most-demanded skills">
            {topSkills.length === 0 ? (
              <p className="text-sm text-slate-500">Import job descriptions to see which skills your targets ask for most.</p>
            ) : (
              <>
                <p className="-mt-2 mb-4 text-xs text-slate-500">Number of your job descriptions mentioning each skill</p>
                <BarList
                  rows={topSkills.map((s) => ({
                    key: s.skill,
                    name: s.skill,
                    value: s.jobDescriptions,
                    display: `${s.jobDescriptions}`,
                    tip: `${s.jobDescriptions} JD${s.jobDescriptions === 1 ? "" : "s"} · required in ${s.requiredIn}`,
                  }))}
                  max={Math.max(...topSkills.map((s) => s.jobDescriptions))}
                />
              </>
            )}
          </Card>

          <Card title="Callbacks per resume version">
            {byResumeVersion.length === 0 ? (
              <p className="text-sm text-slate-500">Link resume versions to applications to compare which one gets callbacks.</p>
            ) : (
              <table className="w-full text-sm">
                <thead>
                  <tr className="border-b border-slate-200 text-left text-xs text-slate-500 uppercase dark:border-slate-800">
                    <th className="py-2 pr-3 font-medium">Version</th>
                    <th className="py-2 pr-3 text-right font-medium">Applied</th>
                    <th className="py-2 pr-3 text-right font-medium">Callbacks</th>
                    <th className="py-2 text-right font-medium">Rate</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 tabular-nums dark:divide-slate-800">
                  {byResumeVersion.map((v) => (
                    <tr key={v.resumeVersionId}>
                      <td className="py-2 pr-3">
                        <span className="font-medium">{v.resumeName} v{v.versionNumber}</span>
                        <span className="block text-xs text-slate-500">{v.label}</span>
                      </td>
                      <td className="py-2 pr-3 text-right">{v.applied}</td>
                      <td className="py-2 pr-3 text-right">{v.callbacks}</td>
                      <td className="py-2 text-right">{v.callbackRate}%</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </Card>
        </div>
      )}
    </div>
  );
}

function StatTile({ label: name, value, detail }: { label: string; value: ReactNode; detail?: string }) {
  return (
    <div className="card p-4">
      <p className="text-xs text-slate-500 dark:text-slate-400">{name}</p>
      <p className="mt-1 text-2xl font-semibold">{value}</p>
      {detail && <p className="text-xs text-slate-500">{detail}</p>}
    </div>
  );
}

interface BarRow {
  key: string;
  name: string;
  value: number;
  display: string;
  tip: string;
}

/** Ranked horizontal bars, one hue: label left, bar from a shared baseline, value at the tip. */
function BarList({ rows, max }: { rows: BarRow[]; max: number }) {
  return (
    <ul className="space-y-2">
      {rows.map((row) => (
        <li key={row.key} className="grid grid-cols-[7.5rem_1fr] items-center gap-3 text-sm">
          <span className="truncate text-slate-600 dark:text-slate-300" title={row.name}>{row.name}</span>
          <Bar value={row.value} max={max} color="var(--series-1)" display={row.display} tip={row.tip} />
        </li>
      ))}
    </ul>
  );
}

/** One bar (<=24px thick, square at the baseline, 4px rounded data end) with its own hover/focus tooltip. */
function Bar({ value, max, color, display, tip, thickness = 18 }: { value: number; max: number; color: string; display: string; tip: string; thickness?: number }) {
  const [active, setActive] = useState(false);
  const width = max > 0 ? (value / max) * 100 : 0;
  return (
    <div
      tabIndex={0}
      aria-label={tip}
      onPointerEnter={() => setActive(true)}
      onPointerLeave={() => setActive(false)}
      onFocus={() => setActive(true)}
      onBlur={() => setActive(false)}
      className="relative flex items-center gap-2 py-0.5 outline-none"
    >
      <div className="flex-1">
        <div
          className="rounded-r transition-[filter]"
          style={{ width: `${width}%`, minWidth: value > 0 ? 3 : 0, height: thickness, background: color, filter: active ? "brightness(1.12)" : undefined }}
        />
      </div>
      <span className="w-20 shrink-0 text-xs text-slate-600 tabular-nums dark:text-slate-300">{display}</span>
      {active && (
        <div role="tooltip" className="pointer-events-none absolute -top-9 left-0 z-10 rounded-md border border-slate-200 bg-white px-2 py-1 text-xs shadow-md dark:border-slate-700 dark:bg-slate-800">
          {tip}
        </div>
      )}
    </div>
  );
}

function SourceRates({ rows }: { rows: Insights["bySource"] }) {
  const [asTable, setAsTable] = useState(false);
  if (rows.length === 0) {
    return <p className="text-sm text-slate-500">No applications past the wishlist yet.</p>;
  }
  return (
    <div>
      <div className="-mt-2 mb-4 flex flex-wrap items-center justify-between gap-3">
        <div className="flex gap-4 text-xs text-slate-600 dark:text-slate-300" aria-label="Legend">
          {SERIES.map((s) => (
            <span key={s.key} className="flex items-center gap-1.5">
              <span className="inline-block h-2.5 w-2.5 rounded-sm" style={{ background: s.color }} />
              {s.name}
            </span>
          ))}
        </div>
        <button onClick={() => setAsTable(!asTable)} className="text-xs text-brand-600 hover:underline">
          {asTable ? "Show chart" : "Show table"}
        </button>
      </div>
      {asTable ? (
        <table className="w-full text-sm">
          <thead>
            <tr className="border-b border-slate-200 text-left text-xs text-slate-500 uppercase dark:border-slate-800">
              <th className="py-2 pr-3 font-medium">Source</th>
              <th className="py-2 pr-3 text-right font-medium">Applied</th>
              <th className="py-2 pr-3 text-right font-medium">Responses</th>
              <th className="py-2 pr-3 text-right font-medium">Callbacks</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100 tabular-nums dark:divide-slate-800">
            {rows.map((r) => (
              <tr key={r.source}>
                <td className="py-2 pr-3">{label(r.source)}</td>
                <td className="py-2 pr-3 text-right">{r.applied}</td>
                <td className="py-2 pr-3 text-right">{r.responses} ({r.responseRate}%)</td>
                <td className="py-2 pr-3 text-right">{r.callbacks} ({r.callbackRate}%)</td>
              </tr>
            ))}
          </tbody>
        </table>
      ) : (
        <ul className="space-y-4">
          {rows.map((r) => (
            <li key={r.source} className="grid grid-cols-[7.5rem_1fr] items-start gap-3 text-sm">
              <span className="pt-0.5 text-slate-600 dark:text-slate-300">
                {label(r.source)}
                <span className="block text-xs text-slate-500">{r.applied} applied</span>
              </span>
              <div className="space-y-0.5">
                {SERIES.map((s) => (
                  <Bar
                    key={s.key}
                    value={r[s.key]}
                    max={100}
                    color={s.color}
                    thickness={12}
                    display={`${r[s.key]}%`}
                    tip={`${s.name}: ${r[s.key]}% (${s.key === "responseRate" ? r.responses : r.callbacks} of ${r.applied})`}
                  />
                ))}
              </div>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
