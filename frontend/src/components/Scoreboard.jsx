import { Activity, MapPin, Trophy } from 'lucide-react';
import { badgeClasses, shortTeam } from '../utils/formatters';

export default function Scoreboard({ match, scorecard, isOfflineCache }) {
  if (!match || !scorecard) {
    return (
      <div className="rounded-2xl border border-slate-800 bg-[#111a2e] p-5 animate-pulse">
        <div className="h-4 w-40 rounded bg-slate-800 mb-4" />
        <div className="h-12 w-56 rounded bg-slate-800 mb-3" />
        <div className="h-4 w-full rounded bg-slate-800" />
      </div>
    );
  }

  const inn = scorecard.currentInningsScore;
  const inn1 = scorecard.inningsScores?.[0];
  const strikerStat = inn?.batters?.find((b) => b.name === scorecard.activeStriker);
  const nonStrikerStat = inn?.batters?.find((b) => b.name === scorecard.activeNonStriker);
  const bowlerStat = inn?.bowlers?.find((b) => b.name === scorecard.activeBowler);

  return (
    <section
      aria-label="Live scoreboard"
      aria-live="polite"
      className="relative overflow-hidden rounded-2xl border border-slate-700/70 bg-gradient-to-br from-[#132038] via-[#111a2e] to-[#0f172a] p-4 shadow-xl shadow-black/30 sm:p-5"
    >
      <div className="pointer-events-none absolute -right-20 -top-20 h-56 w-56 rounded-full bg-emerald-500/10 blur-3xl" aria-hidden="true" />

      {/* Match Header */}
      <div className="relative flex flex-wrap items-center justify-between gap-2 text-xs text-slate-400">
        <div className="flex flex-wrap items-center gap-2">
          <span className="inline-flex items-center gap-1 rounded-full bg-rose-500/15 px-2 py-0.5 text-[10px] font-bold uppercase tracking-wider text-rose-300 border border-rose-500/30">
            <span className="live-dot h-1.5 w-1.5 rounded-full bg-rose-400" aria-hidden="true" />
            {scorecard.status}
          </span>
          <span className="font-medium text-slate-300">{match.series}</span>
          <span className="hidden items-center gap-1 sm:inline-flex">
            <MapPin className="h-3 w-3" aria-hidden="true" />
            {match.venue}
          </span>
        </div>
        <span className="tabular-nums text-[11px] text-slate-500">
          Round #{scorecard.round} · {scorecard.oversLimit} overs/inn
        </span>
      </div>

      {isOfflineCache && (
        <div className="mt-2.5 rounded-lg border border-amber-500/40 bg-amber-500/10 px-3 py-1.5 text-xs text-amber-200">
          Showing cached offline scorecard. Will catch up automatically when back online.
        </div>
      )}

      {/* Primary Score Row */}
      <div className="relative mt-4 flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <div className="flex items-center gap-2.5">
            <span className="inline-flex h-8 w-8 items-center justify-center rounded-lg bg-emerald-500/20 text-xs font-black text-emerald-300 border border-emerald-500/30">
              {shortTeam(inn?.battingTeam)}
            </span>
            <span className="text-sm font-semibold text-slate-200">
              {inn?.battingTeam}
              <span className="ml-2 text-xs font-normal text-slate-400">
                Innings {scorecard.currentInnings} of 2
              </span>
            </span>
          </div>

          <div className="mt-1.5 flex items-baseline gap-3">
            <span className="tabular-nums text-4xl font-black tracking-tight text-white sm:text-5xl">
              {inn?.runs ?? 0}/{inn?.wickets ?? 0}
            </span>
            <span className="tabular-nums text-lg font-semibold text-slate-300">
              ({inn?.overs ?? '0.0'} ov)
            </span>
          </div>
        </div>

        <div className="flex flex-wrap gap-2 sm:justify-end">
          <div className="rounded-xl border border-slate-700/70 bg-slate-900/60 px-3 py-2 text-center min-w-[76px]">
            <div className="text-[10px] font-semibold uppercase tracking-wider text-slate-400">CRR</div>
            <div className="tabular-nums text-base font-extrabold text-emerald-300">
              {(inn?.runRate ?? 0).toFixed(2)}
            </div>
          </div>

          {scorecard.target != null && (
            <>
              <div className="rounded-xl border border-slate-700/70 bg-slate-900/60 px-3 py-2 text-center min-w-[76px]">
                <div className="text-[10px] font-semibold uppercase tracking-wider text-slate-400">Target</div>
                <div className="tabular-nums text-base font-extrabold text-white">{scorecard.target}</div>
              </div>
              <div className="rounded-xl border border-amber-500/30 bg-amber-500/10 px-3 py-2 text-center min-w-[76px]">
                <div className="text-[10px] font-semibold uppercase tracking-wider text-amber-300/80">RRR</div>
                <div className="tabular-nums text-base font-extrabold text-amber-300">
                  {(scorecard.requiredRunRate ?? 0).toFixed(2)}
                </div>
              </div>
            </>
          )}
        </div>
      </div>

      {/* Chase equation / Previous result / 1st innings note */}
      <div className="relative mt-3 flex flex-wrap items-center gap-x-4 gap-y-1 text-xs">
        {scorecard.target != null ? (
          <p className="font-semibold text-amber-300">
            {inn?.battingTeam} need <span className="tabular-nums">{scorecard.runsNeeded}</span> runs in{' '}
            <span className="tabular-nums">{scorecard.ballsRemaining}</span> balls
            {inn1 && (
              <span className="ml-2 font-normal text-slate-400">
                ({shortTeam(inn1.battingTeam)}: {inn1.runs}/{inn1.wickets} in {inn1.overs})
              </span>
            )}
          </p>
        ) : (
          <p className="text-slate-300 inline-flex items-center gap-1.5">
            <Activity className="h-3.5 w-3.5 text-emerald-400" aria-hidden="true" />
            {inn?.battingTeam} batting first vs {inn?.bowlingTeam}
          </p>
        )}

        {scorecard.result && (
          <span className="inline-flex items-center gap-1 rounded-full bg-emerald-500/15 border border-emerald-500/30 px-2.5 py-0.5 text-[11px] font-semibold text-emerald-300">
            <Trophy className="h-3 w-3" aria-hidden="true" />
            Last result: {scorecard.result}
          </span>
        )}
      </div>

      {/* At the crease strip */}
      <div className="relative mt-4 grid grid-cols-1 gap-2 border-t border-slate-800/80 pt-3 sm:grid-cols-3">
        <div className="flex items-center justify-between rounded-lg bg-slate-900/50 px-3 py-2 text-xs">
          <span className="truncate font-semibold text-white">
            {scorecard.activeStriker || '—'} <span className="text-emerald-400">*</span>
          </span>
          <span className="ml-2 shrink-0 tabular-nums text-slate-300">
            {strikerStat ? `${strikerStat.runs} (${strikerStat.balls})` : '0 (0)'}
          </span>
        </div>
        <div className="flex items-center justify-between rounded-lg bg-slate-900/50 px-3 py-2 text-xs">
          <span className="truncate text-slate-300">{scorecard.activeNonStriker || '—'}</span>
          <span className="ml-2 shrink-0 tabular-nums text-slate-400">
            {nonStrikerStat ? `${nonStrikerStat.runs} (${nonStrikerStat.balls})` : '0 (0)'}
          </span>
        </div>
        <div className="flex items-center justify-between rounded-lg bg-slate-900/50 px-3 py-2 text-xs">
          <span className="truncate text-sky-300">{scorecard.activeBowler || '—'}</span>
          <span className="ml-2 shrink-0 tabular-nums text-slate-300">
            {bowlerStat ? `${bowlerStat.wickets}-${bowlerStat.runs} (${bowlerStat.overs})` : '0-0 (0.0)'}
          </span>
        </div>
      </div>

      {/* Recent Balls Ribbon */}
      {scorecard.recentBalls?.length > 0 && (
        <div className="relative mt-3 flex items-center gap-2 overflow-x-auto pb-1 kb-scroll">
          <span className="shrink-0 text-[10px] font-bold uppercase tracking-wider text-slate-500">
            Recent
          </span>
          {scorecard.recentBalls.map((badge, idx) => (
            <span
              key={`${idx}-${badge}`}
              className={`inline-flex h-7 min-w-[28px] shrink-0 items-center justify-center rounded-full border px-1.5 text-[11px] font-bold tabular-nums ${badgeClasses(badge)}`}
            >
              {badge}
            </span>
          ))}
        </div>
      )}
    </section>
  );
}
