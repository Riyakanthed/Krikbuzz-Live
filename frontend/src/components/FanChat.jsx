import { useEffect, useRef, useState } from 'react';
import { MessageSquare, Send, ShieldCheck } from 'lucide-react';
import { api } from '../api/api';
import { useAuth } from '../context/AuthContext';
import { formatTime } from '../utils/formatters';

export default function FanChat({ matchId, messages, onOpenAuth }) {
  const { isAuthenticated } = useAuth();
  const [text, setText] = useState('');
  const [sending, setSending] = useState(false);
  const [error, setError] = useState('');
  const bottomRef = useRef(null);

  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
  }, [messages.length]);

  async function handleSend(e) {
    e.preventDefault();
    if (!isAuthenticated) {
      onOpenAuth();
      return;
    }
    const trimmed = text.trim();
    if (!trimmed) return;
    setSending(true);
    setError('');
    try {
      await api.postChat(matchId, trimmed);
      setText('');
    } catch (err) {
      if (err.status === 422) {
        setError(`Blocked by AI moderation: ${err.message}`);
      } else if (err.status === 429) {
        setError('Slow down! Limit is 5 messages per 10 seconds.');
      } else {
        setError(err.message || 'Could not send message');
      }
    } finally {
      setSending(false);
    }
  }

  return (
    <div className="flex h-[400px] flex-col rounded-2xl border border-slate-800 bg-[#111a2e]">
      <div className="flex items-center justify-between border-b border-slate-800 px-4 py-2.5">
        <div className="flex items-center gap-2">
          <MessageSquare className="h-4 w-4 text-emerald-400" aria-hidden="true" />
          <h3 className="text-sm font-bold text-white">Fan Chat</h3>
        </div>
        <span className="inline-flex items-center gap-1 text-[10px] font-semibold text-sky-300">
          <ShieldCheck className="h-3.5 w-3.5" aria-hidden="true" />
          AI Moderated · 5/10s
        </span>
      </div>

      <div className="flex-1 space-y-2 overflow-y-auto px-3 py-3 kb-scroll" aria-live="polite">
        {messages.length === 0 ? (
          <p className="py-12 text-center text-xs text-slate-500">
            No fan messages yet. Say hello or cheer a boundary!
          </p>
        ) : (
          messages.map((m) => (
            <div key={m.id} className="rounded-xl bg-slate-900/60 px-3 py-2 text-xs border border-slate-800/70">
              <div className="flex items-center justify-between gap-2">
                <span className={`font-bold ${m.userRole === 'admin' ? 'text-amber-300' : 'text-emerald-300'}`}>
                  {m.userName}
                  {m.userRole === 'admin' && (
                    <span className="ml-1 rounded bg-amber-500/20 px-1 py-0.2 text-[9px] uppercase text-amber-300">
                      admin
                    </span>
                  )}
                </span>
                <span className="text-[10px] tabular-nums text-slate-500">{formatTime(m.createdAt)}</span>
              </div>
              <p className="mt-0.5 break-words text-slate-200">{m.text}</p>
            </div>
          ))
        )}
        <div ref={bottomRef} />
      </div>

      <form onSubmit={handleSend} className="border-t border-slate-800 p-3 space-y-2">
        {error && (
          <div role="alert" className="rounded-lg border border-rose-500/40 bg-rose-500/10 px-2.5 py-1.5 text-[11px] text-rose-200">
            {error}
          </div>
        )}
        <div className="flex gap-2">
          <input
            type="text"
            value={text}
            onChange={(e) => setText(e.target.value)}
            maxLength={500}
            aria-label="Chat message"
            placeholder={isAuthenticated ? 'Cheer your team…' : 'Sign in to join fan chat'}
            className="min-w-0 flex-1 rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-white placeholder-slate-500 focus:border-emerald-500 focus:outline-none"
          />
          <button
            type="submit"
            disabled={sending}
            aria-label="Send chat message"
            className="inline-flex shrink-0 items-center justify-center rounded-xl bg-emerald-500 px-3.5 py-2 text-xs font-bold text-slate-950 transition hover:bg-emerald-400 disabled:opacity-50"
          >
            <Send className="h-4 w-4" />
          </button>
        </div>
      </form>
    </div>
  );
}
