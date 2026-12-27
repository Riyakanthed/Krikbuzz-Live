import { useRef, useState } from 'react';
import { Mic, MicOff, ShieldAlert, ShieldCheck, Sparkles, Volume2 } from 'lucide-react';
import { api } from '../api/api';

const QUICK_QUESTIONS = [
  'Who is the top scorer?',
  'What is the current run rate?',
  'Who has the most wickets?',
  'How many sixes and fours?',
];

export default function AskMatch({ matchId }) {
  const [question, setQuestion] = useState('');
  const [loading, setLoading] = useState(false);
  const [history, setHistory] = useState([]);
  const [error, setError] = useState('');
  const [listening, setListening] = useState(false);
  const recognitionRef = useRef(null);

  const SpeechRec =
    typeof window !== 'undefined' ? window.SpeechRecognition || window.webkitSpeechRecognition : null;

  async function submitQuestion(rawQ) {
    const q = (rawQ ?? question).trim();
    if (!q) return;
    setLoading(true);
    setError('');
    try {
      const res = await api.askMatch(matchId, q);
      setHistory((prev) => [{ question: q, ...res, id: Date.now() }, ...prev].slice(0, 8));
      setQuestion('');
    } catch (err) {
      setError(err.message || 'Could not query match AI');
    } finally {
      setLoading(false);
    }
  }

  function handleVoiceToggle() {
    if (!SpeechRec) {
      setError('Voice input is not supported in this browser. Try Chrome or Edge.');
      return;
    }
    if (listening) {
      recognitionRef.current?.stop();
      setListening(false);
      return;
    }
    const rec = new SpeechRec();
    rec.lang = 'en-IN';
    rec.interimResults = false;
    rec.maxAlternatives = 1;
    rec.onresult = (event) => {
      const transcript = event.results[0][0].transcript;
      setQuestion(transcript);
      setListening(false);
      submitQuestion(transcript);
    };
    rec.onerror = () => {
      setListening(false);
    };
    rec.onend = () => {
      setListening(false);
    };
    recognitionRef.current = rec;
    setListening(true);
    rec.start();
  }

  function speak(text) {
    if (typeof window === 'undefined' || !('speechSynthesis' in window)) return;
    window.speechSynthesis.cancel();
    const utter = new SpeechSynthesisUtterance(text);
    utter.rate = 1.05;
    window.speechSynthesis.speak(utter);
  }

  return (
    <div className="rounded-2xl border border-slate-800 bg-[#111a2e] p-4 space-y-3">
      <div className="flex items-center justify-between">
        <div className="flex items-center gap-2">
          <Sparkles className="h-4 w-4 text-sky-400" aria-hidden="true" />
          <h3 className="text-sm font-bold text-white">Ask the Match</h3>
        </div>
        <span className="text-[10px] font-semibold text-sky-300">Data-grounded AI</span>
      </div>

      <form
        onSubmit={(e) => {
          e.preventDefault();
          submitQuestion();
        }}
        className="flex gap-2"
      >
        <input
          type="text"
          value={question}
          onChange={(e) => setQuestion(e.target.value)}
          placeholder="Ask any stat from this match…"
          aria-label="Ask a question about the match"
          className="min-w-0 flex-1 rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-white placeholder-slate-500 focus:border-sky-500 focus:outline-none"
        />
        <button
          type="button"
          onClick={handleVoiceToggle}
          title={listening ? 'Stop listening' : 'Ask with your voice'}
          aria-label={listening ? 'Stop voice recording' : 'Start voice question'}
          className={`inline-flex shrink-0 items-center justify-center rounded-xl border px-2.5 py-2 transition ${
            listening
              ? 'border-rose-400 bg-rose-500/20 text-rose-300 animate-pulse'
              : 'border-slate-700 bg-slate-900 text-slate-300 hover:border-sky-500/50 hover:text-sky-300'
          }`}
        >
          {listening ? <MicOff className="h-4 w-4" /> : <Mic className="h-4 w-4" />}
        </button>
        <button
          type="submit"
          disabled={loading}
          className="shrink-0 rounded-xl bg-sky-500 px-3.5 py-2 text-xs font-bold text-slate-950 transition hover:bg-sky-400 disabled:opacity-50"
        >
          {loading ? '…' : 'Ask'}
        </button>
      </form>

      <div className="flex flex-wrap gap-1.5">
        {QUICK_QUESTIONS.map((q) => (
          <button
            key={q}
            type="button"
            onClick={() => submitQuestion(q)}
            disabled={loading}
            className="rounded-full border border-slate-700/80 bg-slate-900/70 px-2.5 py-1 text-[10px] font-medium text-slate-300 transition hover:border-sky-500/40 hover:text-sky-200"
          >
            {q}
          </button>
        ))}
      </div>

      {error && (
        <div role="alert" className="rounded-xl border border-rose-500/40 bg-rose-500/10 px-3 py-2 text-xs text-rose-200">
          {error}
        </div>
      )}

      {history.length > 0 && (
        <div className="space-y-2 max-h-60 overflow-y-auto kb-scroll pr-1">
          {history.map((item) => (
            <div
              key={item.id}
              className="rounded-xl border border-slate-800 bg-slate-900/60 p-3 text-xs space-y-1.5"
            >
              <div className="flex items-start justify-between gap-2">
                <span className="font-semibold text-slate-300">Q: {item.question}</span>
                {'speechSynthesis' in window && (
                  <button
                    type="button"
                    onClick={() => speak(item.answer)}
                    aria-label="Read answer aloud"
                    className="shrink-0 text-slate-500 hover:text-sky-300"
                  >
                    <Volume2 className="h-3.5 w-3.5" />
                  </button>
                )}
              </div>
              <p className="leading-relaxed text-white">{item.answer}</p>
              <div className="flex items-center gap-1.5 text-[10px]">
                {item.grounded ? (
                  <span className="inline-flex items-center gap-1 rounded bg-emerald-500/15 px-1.5 py-0.5 font-semibold text-emerald-300">
                    <ShieldCheck className="h-3 w-3" aria-hidden="true" />
                    Grounded · {item.source}
                  </span>
                ) : (
                  <span className="inline-flex items-center gap-1 rounded bg-amber-500/15 px-1.5 py-0.5 font-semibold text-amber-300">
                    <ShieldAlert className="h-3 w-3" aria-hidden="true" />
                    Guardrail refusal
                  </span>
                )}
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
