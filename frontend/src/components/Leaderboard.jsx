import { Trophy } from 'lucide-react';
import { useAuth } from '../context/AuthContext';

export default function Leaderboard({ entries }) {
  const { user } = useAuth();

  return (
    <div className="rounded-2xl border border-slate-800 bg-[#111a2e] p-4">
      <div className="mb-3 flex items-center justify-between">
        <div className="flex items-center gap-2">
          <Trophy className="h-4 w-4 text-amber-400" aria-hidden="true" />
          <h3 className="text-sm font-bold text-white">Live Leaderboard</h3>
        </div>
        <span className="text-[11px] text-slate-500">{entries.length} ranked</span>
      </div>

      {entries.length === 0 ? (
        <p className="rounded-xl border border-dashed border-slate-700/80 py-6 text-center text-xs text-slate-400">
          No scored predictions yet. Be the first to top the board!
        </p>
      ) : (
        <ul className="space-y-1.5">
          {entries.slice(0, 10).map((e) => {
            const isMe = user && user.id === e.userId;
            return (
              <li
                key={e.userId}
                className={`flex items-center justify-between rounded-xl px-3 py-2 text-xs border ${
                  isMe
                    ? 'border-emerald-500/40 bg-emerald-500/10'
                    : 'border-slate-800/80 bg-slate-900/50'
                }`}
              >
                <div className="flex items-center gap-2.5 min-w-0">
                  <span
                    className={`inline-flex h-6 w-6 shrink-0 items-center justify-center rounded-full text-[11px] font-black tabular-nums ${
                      e.rank === 1
                        ? 'bg-amber-400 text-slate-950'
                        : e.rank === 2
                          ? 'bg-slate-300 text-slate-950'
                          : e.rank === 3
                            ? 'bg-amber-700 text-white'
                            : 'bg-slate-800 text-slate-300'
                    }`}
                  >
                    {e.rank}
                  </span>
                  <div className="min-w-0">
                    <div className="truncate font-semibold text-white">
                      {e.name} {isMe && <span className="text-[10px] text-emerald-300">(you)</span>}
                    </div>
                    <div className="text-[10px] text-slate-400 tabular-nums">
                      {e.exactHits} exact · {e.closeHits} close · {e.totalPredictions} picks
                    </div>
                  </div>
                </div>
                <span className="ml-2 shrink-0 tabular-nums text-sm font-extrabold text-emerald-300">
                  {e.points} pts
                </span>
              </li>
            );
          })}
        </ul>
      )}
    </div>
  );
}
