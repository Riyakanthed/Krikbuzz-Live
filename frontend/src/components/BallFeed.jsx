import { Sparkles } from 'lucide-react';
import { badgeClasses } from '../utils/formatters';

export default function BallFeed({ balls, replayedCount }) {
  return (
    <section aria-label="Ball-by-ball commentary feed" className="space-y-2.5">
      {replayedCount > 0 && (
        <div className="flex items-center justify-between rounded-xl border border-sky-500/30 bg-sky-500/10 px-3 py-2 text-xs text-sky-200">
          <span>Caught up on <strong>{replayedCount}</strong> missed ball{replayedCount === 1 ? '' : 's'} in exact order.</span>
          <span className="text-[10px] uppercase tracking-wider text-sky-300">Replay verified</span>
        </div>
      )}

      {balls.length === 0 ? (
        <div className="rounded-2xl border border-dashed border-slate-700 bg-[#111a2e]/50 px-5 py-10 text-center">
          <p className="text-sm font-semibold text-slate-300">Waiting for the next delivery…</p>
          <p className="mt-1 text-xs text-slate-500">
            Balls stream live every 2.5 seconds with grounded AI commentary.
          </p>
        </div>
      ) : (
        <ul className="space-y-2" role="list">
          {balls.map((ball) => (
            <li
              key={`${ball.matchId}-${ball.seq}`}
              className={`ball-enter rounded-xl border p-3 transition ${
                ball.wicket
                  ? 'border-rose-500/40 bg-rose-950/20'
                  : ball.runsBat === 6
                    ? 'border-amber-500/30 bg-amber-950/15'
                    : ball.runsBat === 4
                      ? 'border-emerald-500/30 bg-emerald-950/15'
                      : 'border-slate-800/90 bg-[#111a2e]'
              }`}
            >
              <div className="flex items-start gap-3">
                <div className="flex flex-col items-center gap-1 shrink-0 pt-0.5">
                  <span className={`inline-flex h-8 min-w-[32px] items-center justify-center rounded-full border px-1.5 text-xs font-extrabold tabular-nums ${badgeClasses(ball.eventBadge)}`}>
                    {ball.eventBadge}
                  </span>
                  <span className="tabular-nums text-[10px] font-semibold text-slate-400">
                    {ball.overLabel}
                  </span>
                </div>

                <div className="min-w-0 flex-1">
                  <div className="flex flex-wrap items-center justify-between gap-2 text-[11px]">
                    <span className="font-semibold text-slate-300">
                      {ball.bowler} <span className="text-slate-500">to</span> {ball.batter}
                    </span>
                    <div className="flex items-center gap-1.5">
                      {ball.replayed && (
                        <span className="rounded bg-sky-500/15 px-1.5 py-0.5 text-[10px] font-medium text-sky-300">
                          replayed
                        </span>
                      )}
                      {ball.commentarySource === 'ai' && (
                        <span className="inline-flex items-center gap-0.5 rounded bg-violet-500/15 px-1.5 py-0.5 text-[10px] font-semibold text-violet-300">
                          <Sparkles className="h-2.5 w-2.5" aria-hidden="true" />
                          AI
                        </span>
                      )}
                      <span className="tabular-nums font-bold text-slate-200">{ball.scoreText}</span>
                      <span className="tabular-nums text-[10px] text-slate-500">#{ball.seq}</span>
                    </div>
                  </div>
                  <p className="mt-1 text-sm leading-relaxed text-slate-100">
                    {ball.commentary}
                  </p>
                </div>
              </div>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
