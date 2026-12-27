import { useEffect, useState } from 'react';
import { Lock, Target, Trophy } from 'lucide-react';
import { api } from '../api/api';
import { useAuth } from '../context/AuthContext';

const BUCKETS = [
  { id: '0-5', label: '0–5', sub: 'Tight over' },
  { id: '6-10', label: '6–10', sub: 'Balanced' },
  { id: '11+', label: '11+', sub: 'Big over' },
];

export default function PredictionPanel({ matchId, scorecard, myPredictions, onPredictionCreated, onOpenAuth }) {
  const { isAuthenticated } = useAuth();
  const [selectedBucket, setSelectedBucket] = useState('6-10');
  const [submitting, setSubmitting] = useState(false);
  const [feedback, setFeedback] = useState(null);

  const currentInnings = scorecard?.currentInnings || 1;
  const oversLimit = scorecard?.oversLimit || 5;
  const nextOpenOver = scorecard?.nextPredictableOver || 1;

  // Determine the next predictable (innings, over) target
  let targetInnings = currentInnings;
  let targetOver = nextOpenOver;
  let allOversClosed = false;

  if (nextOpenOver > oversLimit) {
    if (currentInnings === 1) {
      targetInnings = 2;
      targetOver = 1;
    } else {
      allOversClosed = true;
    }
  }

  useEffect(() => {
    setFeedback(null);
  }, [matchId, targetInnings, targetOver]);

  const existingForTarget = myPredictions.find(
    (p) => p.innings === targetInnings && p.over === targetOver
  );

  async function handleSubmit() {
    if (!isAuthenticated) {
      onOpenAuth();
      return;
    }
    setSubmitting(true);
    setFeedback(null);
    try {
      const res = await api.submitPrediction(matchId, {
        innings: targetInnings,
        over: targetOver,
        bucket: selectedBucket,
      });
      setFeedback({ type: 'ok', text: `Locked in "${selectedBucket}" for Inn ${targetInnings}, Over ${targetOver}!` });
      onPredictionCreated?.(res.prediction);
    } catch (err) {
      setFeedback({ type: 'err', text: err.message || 'Could not submit prediction' });
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="rounded-2xl border border-slate-800 bg-[#111a2e] p-4 space-y-3">
      <div className="flex items-center justify-between">
        <div className="flex items-center gap-2">
          <Target className="h-4 w-4 text-emerald-400" aria-hidden="true" />
          <h3 className="text-sm font-bold text-white">Predict Next Over</h3>
        </div>
        <span className="rounded-full border border-slate-700 bg-slate-900 px-2 py-0.5 text-[10px] font-semibold text-slate-300">
          +10 exact · +3 close
        </span>
      </div>

      {allOversClosed ? (
        <div className="rounded-xl border border-slate-700/70 bg-slate-900/50 p-4 text-center text-xs text-slate-400">
          <Lock className="mx-auto mb-1.5 h-4 w-4 text-slate-500" />
          All overs in this round have started. Next round opens shortly!
        </div>
      ) : (
        <>
          <div className="flex items-center justify-between rounded-xl border border-emerald-500/25 bg-emerald-950/20 px-3 py-2 text-xs">
            <span className="text-emerald-200 font-semibold">
              Innings {targetInnings} · Over {targetOver}
            </span>
            <span className="text-[11px] text-emerald-300/80">Locks when ball 1 bowls</span>
          </div>

          {existingForTarget ? (
            <div className="rounded-xl border border-sky-500/30 bg-sky-500/10 px-3 py-2.5 text-xs text-sky-200">
              Your pick is locked: <strong className="text-white">{existingForTarget.bucket}</strong> runs for Inn {targetInnings}, Over {targetOver}.
            </div>
          ) : (
            <>
              <div className="grid grid-cols-3 gap-2" role="radiogroup" aria-label="Predicted runs bucket">
                {BUCKETS.map((b) => (
                  <button
                    key={b.id}
                    type="button"
                    role="radio"
                    aria-checked={selectedBucket === b.id}
                    onClick={() => setSelectedBucket(b.id)}
                    className={`rounded-xl border px-2 py-2.5 text-center transition ${
                      selectedBucket === b.id
                        ? 'border-emerald-400 bg-emerald-500/20 text-white shadow-sm shadow-emerald-950'
                        : 'border-slate-700 bg-slate-900/60 text-slate-300 hover:border-slate-500'
                    }`}
                  >
                    <div className="text-base font-black tabular-nums">{b.label}</div>
                    <div className="text-[10px] text-slate-400">{b.sub}</div>
                  </button>
                ))}
              </div>

              <button
                type="button"
                disabled={submitting}
                onClick={handleSubmit}
                className="w-full rounded-xl bg-emerald-500 py-2 text-xs font-extrabold text-slate-950 transition hover:bg-emerald-400 disabled:opacity-50"
              >
                {!isAuthenticated
                  ? 'Sign in to predict'
                  : submitting
                    ? 'Locking in…'
                    : `Predict ${selectedBucket} runs`}
              </button>
            </>
          )}
        </>
      )}

      {feedback && (
        <div
          role={feedback.type === 'err' ? 'alert' : 'status'}
          className={`rounded-xl border px-3 py-2 text-xs ${
            feedback.type === 'err'
              ? 'border-rose-500/40 bg-rose-500/10 text-rose-200'
              : 'border-emerald-500/40 bg-emerald-500/10 text-emerald-200'
          }`}
        >
          {feedback.text}
        </div>
      )}

      {/* User's recent predictions */}
      {isAuthenticated && myPredictions.length > 0 && (
        <div className="border-t border-slate-800/80 pt-3">
          <div className="mb-2 flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-slate-400">
            <Trophy className="h-3 w-3 text-amber-400" aria-hidden="true" />
            Your Picks
          </div>
          <ul className="space-y-1.5 max-h-40 overflow-y-auto kb-scroll pr-1">
            {myPredictions.slice(0, 6).map((p) => (
              <li
                key={p.id}
                className="flex items-center justify-between rounded-lg bg-slate-900/60 px-2.5 py-1.5 text-[11px]"
              >
                <span className="text-slate-300 tabular-nums">
                  Inn {p.innings} · Ov {p.over}: <strong className="text-white">{p.bucket}</strong>
                </span>
                {p.scored ? (
                  <span
                    className={`rounded px-1.5 py-0.5 font-bold tabular-nums ${
                      p.pointsAwarded === 10
                        ? 'bg-emerald-500/20 text-emerald-300'
                        : p.pointsAwarded === 3
                          ? 'bg-amber-500/20 text-amber-300'
                          : 'bg-slate-800 text-slate-400'
                    }`}
                  >
                    +{p.pointsAwarded} ({p.actualRuns}r)
                  </span>
                ) : (
                  <span className="rounded bg-slate-800 px-1.5 py-0.5 text-slate-400">Pending</span>
                )}
              </li>
            ))}
          </ul>
        </div>
      )}
    </div>
  );
}
