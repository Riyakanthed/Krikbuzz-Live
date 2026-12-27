import { useState } from 'react';
import { Pause, Play, RotateCcw, Shield, StepForward } from 'lucide-react';
import { api } from '../api/api';
import { useAuth } from '../context/AuthContext';

export default function AdminPanel({ matchId, autoSimulate, onRefresh }) {
  const { isAdmin } = useAuth();
  const [busy, setBusy] = useState('');
  const [note, setNote] = useState('');

  if (!isAdmin) return null;

  async function runAction(action) {
    setBusy(action);
    setNote('');
    try {
      const res = await api.simulate(matchId, action);
      setNote(`Action "${action}" succeeded${res.ball ? ` (seq #${res.ball.seq})` : ''}.`);
      onRefresh?.();
    } catch (err) {
      setNote(err.message || 'Action failed');
    } finally {
      setBusy('');
    }
  }

  return (
    <div className="rounded-2xl border border-amber-500/35 bg-amber-950/15 p-4 space-y-2.5">
      <div className="flex items-center justify-between">
        <div className="flex items-center gap-2 text-amber-300">
          <Shield className="h-4 w-4" aria-hidden="true" />
          <h3 className="text-xs font-extrabold uppercase tracking-wider">Admin Simulator Controls</h3>
        </div>
        <span className="text-[10px] text-amber-200/80">
          Auto-sim: {autoSimulate ? 'ON' : 'PAUSED'}
        </span>
      </div>
      <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
        <button
          type="button"
          disabled={Boolean(busy)}
          onClick={() => runAction('step')}
          className="inline-flex items-center justify-center gap-1 rounded-lg bg-amber-400 px-2 py-1.5 text-xs font-bold text-slate-950 hover:bg-amber-300 disabled:opacity-50"
        >
          <StepForward className="h-3.5 w-3.5" /> Bowl 1
        </button>
        <button
          type="button"
          disabled={Boolean(busy)}
          onClick={() => runAction('start')}
          className="inline-flex items-center justify-center gap-1 rounded-lg border border-emerald-500/40 bg-emerald-500/15 px-2 py-1.5 text-xs font-semibold text-emerald-300 hover:bg-emerald-500/25 disabled:opacity-50"
        >
          <Play className="h-3.5 w-3.5" /> Start
        </button>
        <button
          type="button"
          disabled={Boolean(busy)}
          onClick={() => runAction('stop')}
          className="inline-flex items-center justify-center gap-1 rounded-lg border border-slate-600 bg-slate-800 px-2 py-1.5 text-xs font-semibold text-slate-200 hover:bg-slate-700 disabled:opacity-50"
        >
          <Pause className="h-3.5 w-3.5" /> Pause
        </button>
        <button
          type="button"
          disabled={Boolean(busy)}
          onClick={() => runAction('reset')}
          className="inline-flex items-center justify-center gap-1 rounded-lg border border-rose-500/40 bg-rose-500/15 px-2 py-1.5 text-xs font-semibold text-rose-300 hover:bg-rose-500/25 disabled:opacity-50"
        >
          <RotateCcw className="h-3.5 w-3.5" /> Reset
        </button>
      </div>
      {note && <p className="text-[11px] text-amber-200/90">{note}</p>}
    </div>
  );
}
