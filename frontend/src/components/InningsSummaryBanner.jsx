import { Sparkles } from 'lucide-react';

export default function InningsSummaryBanner({ summaries }) {
  if (!summaries || summaries.length === 0) return null;

  return (
    <section aria-label="AI Innings Summaries" className="space-y-2">
      {summaries.map((s) => (
        <div
          key={`${s.round}-${s.innings}`}
          className="rounded-2xl border border-violet-500/30 bg-gradient-to-r from-violet-950/35 via-[#111a2e] to-sky-950/25 p-4"
        >
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div className="flex items-center gap-2">
              <Sparkles className="h-4 w-4 text-violet-300" aria-hidden="true" />
              <h3 className="text-xs font-extrabold uppercase tracking-wider text-violet-200">
                Innings {s.innings} Summary · {s.battingTeam} {s.runs}/{s.wickets} ({s.overs} ov)
              </h3>
            </div>
            <span className="rounded-full border border-violet-400/30 bg-violet-500/15 px-2 py-0.5 text-[10px] font-semibold uppercase text-violet-200">
              {s.source === 'ai' ? 'AI Highlights' : 'Grounded Highlights'}
            </span>
          </div>
          <ul className="mt-2.5 space-y-1.5 text-xs text-slate-200">
            {(s.highlights || []).map((h, i) => (
              <li key={i} className="flex items-start gap-2">
                <span className="mt-1 h-1.5 w-1.5 shrink-0 rounded-full bg-violet-400" aria-hidden="true" />
                <span>{h}</span>
              </li>
            ))}
          </ul>
        </div>
      ))}
    </section>
  );
}
