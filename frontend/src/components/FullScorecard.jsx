import { useState } from 'react';

export default function FullScorecard({ scorecard }) {
  const inningsList = scorecard?.inningsScores || [];
  const [selectedIdx, setSelectedIdx] = useState(Math.max(0, inningsList.length - 1));
  const activeInn = inningsList[Math.min(selectedIdx, Math.max(0, inningsList.length - 1))];

  if (!activeInn) {
    return (
      <div className="rounded-2xl border border-dashed border-slate-700 bg-[#111a2e]/50 p-8 text-center text-sm text-slate-400">
        Scorecard will populate as soon as the first ball is bowled.
      </div>
    );
  }

  return (
    <section aria-label="Detailed scorecard" className="space-y-4">
      {inningsList.length > 1 && (
        <div className="flex gap-2">
          {inningsList.map((inn, i) => (
            <button
              key={inn.innings}
              type="button"
              onClick={() => setSelectedIdx(i)}
              className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition border ${
                selectedIdx === i
                  ? 'border-emerald-500/50 bg-emerald-500/15 text-emerald-300'
                  : 'border-slate-700 bg-slate-900/50 text-slate-400 hover:text-slate-200'
              }`}
            >
              {inn.battingTeam} · {inn.runs}/{inn.wickets}
            </button>
          ))}
        </div>
      )}

      {/* Batting Table */}
      <div className="overflow-hidden rounded-2xl border border-slate-800 bg-[#111a2e]">
        <div className="flex items-center justify-between border-b border-slate-800 px-4 py-2.5">
          <h3 className="text-xs font-bold uppercase tracking-wider text-slate-300">
            Batting — {activeInn.battingTeam}
          </h3>
          <span className="tabular-nums text-xs font-semibold text-emerald-300">
            {activeInn.runs}/{activeInn.wickets} ({activeInn.overs} ov)
          </span>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead className="border-b border-slate-800/80 bg-slate-900/50 text-[10px] uppercase tracking-wider text-slate-400">
              <tr>
                <th className="px-4 py-2">Batter</th>
                <th className="px-2 py-2 text-right">R</th>
                <th className="px-2 py-2 text-right">B</th>
                <th className="px-2 py-2 text-right">4s</th>
                <th className="px-2 py-2 text-right">6s</th>
                <th className="px-4 py-2 text-right">SR</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-800/60">
              {activeInn.batters.length === 0 ? (
                <tr>
                  <td colSpan={6} className="px-4 py-6 text-center text-slate-500">
                    No batters recorded yet.
                  </td>
                </tr>
              ) : (
                activeInn.batters.map((b) => (
                  <tr key={b.name} className="hover:bg-slate-800/30">
                    <td className="px-4 py-2.5">
                      <div className="font-semibold text-slate-100">
                        {b.name} {b.onStrike && !b.out && <span className="text-emerald-400">*</span>}
                      </div>
                      <div className={`text-[11px] ${b.out ? 'text-rose-300/80' : 'text-emerald-400/80'}`}>
                        {b.dismissal}
                      </div>
                    </td>
                    <td className="px-2 py-2.5 text-right font-bold tabular-nums text-white">{b.runs}</td>
                    <td className="px-2 py-2.5 text-right tabular-nums text-slate-300">{b.balls}</td>
                    <td className="px-2 py-2.5 text-right tabular-nums text-slate-300">{b.fours}</td>
                    <td className="px-2 py-2.5 text-right tabular-nums text-slate-300">{b.sixes}</td>
                    <td className="px-4 py-2.5 text-right tabular-nums text-slate-300">{b.strikeRate.toFixed(1)}</td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
        <div className="border-t border-slate-800/80 bg-slate-900/40 px-4 py-2 text-[11px] text-slate-400">
          Extras: <strong className="text-slate-200">{activeInn.extras.total}</strong> (wd {activeInn.extras.wides}, nb {activeInn.extras.noBalls}, b {activeInn.extras.byes}, lb {activeInn.extras.legByes})
        </div>
      </div>

      {/* Bowling Table */}
      <div className="overflow-hidden rounded-2xl border border-slate-800 bg-[#111a2e]">
        <div className="border-b border-slate-800 px-4 py-2.5">
          <h3 className="text-xs font-bold uppercase tracking-wider text-slate-300">
            Bowling — {activeInn.bowlingTeam}
          </h3>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead className="border-b border-slate-800/80 bg-slate-900/50 text-[10px] uppercase tracking-wider text-slate-400">
              <tr>
                <th className="px-4 py-2">Bowler</th>
                <th className="px-2 py-2 text-right">O</th>
                <th className="px-2 py-2 text-right">M</th>
                <th className="px-2 py-2 text-right">R</th>
                <th className="px-2 py-2 text-right">W</th>
                <th className="px-4 py-2 text-right">Econ</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-800/60">
              {activeInn.bowlers.map((bw) => (
                <tr key={bw.name} className="hover:bg-slate-800/30">
                  <td className="px-4 py-2.5 font-semibold text-sky-200">{bw.name}</td>
                  <td className="px-2 py-2.5 text-right tabular-nums text-slate-300">{bw.overs}</td>
                  <td className="px-2 py-2.5 text-right tabular-nums text-slate-400">{bw.maidens}</td>
                  <td className="px-2 py-2.5 text-right tabular-nums text-slate-300">{bw.runs}</td>
                  <td className="px-2 py-2.5 text-right font-bold tabular-nums text-emerald-300">{bw.wickets}</td>
                  <td className="px-4 py-2.5 text-right tabular-nums text-slate-300">{bw.economy.toFixed(2)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      {/* Over Breakdown */}
      {activeInn.overSummaries?.length > 0 && (
        <div className="rounded-2xl border border-slate-800 bg-[#111a2e] p-4">
          <h3 className="mb-2.5 text-xs font-bold uppercase tracking-wider text-slate-300">Overs Summary</h3>
          <div className="space-y-2">
            {activeInn.overSummaries.map((ov) => (
              <div key={`${ov.innings}-${ov.over}`} className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-slate-900/50 px-3 py-2 text-xs">
                <span className="font-bold text-slate-200 tabular-nums">Over {ov.over}</span>
                <div className="flex flex-wrap gap-1">
                  {ov.balls.map((b, i) => (
                    <span key={i} className="rounded bg-slate-800 px-1.5 py-0.5 text-[10px] font-bold text-slate-300 tabular-nums">
                      {b}
                    </span>
                  ))}
                </div>
                <span className="tabular-nums font-semibold text-emerald-300">
                  {ov.runs} runs · {ov.wickets}W
                </span>
              </div>
            ))}
          </div>
        </div>
      )}
    </section>
  );
}
