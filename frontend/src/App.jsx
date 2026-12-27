import { useCallback, useEffect, useState } from 'react';
import { BarChart3, MessageSquare, Radio, Sparkles, Target } from 'lucide-react';
import { api, cacheMatchSnapshot, loadCachedMatchSnapshot } from './api/api';
import { AuthProvider, useAuth } from './context/AuthContext';
import { useMatchSocket } from './hooks/useMatchSocket';
import { useNotifications } from './hooks/useNotifications';
import Header from './components/Header';
import Scoreboard from './components/Scoreboard';
import BallFeed from './components/BallFeed';
import FullScorecard from './components/FullScorecard';
import InningsSummaryBanner from './components/InningsSummaryBanner';
import PredictionPanel from './components/PredictionPanel';
import Leaderboard from './components/Leaderboard';
import FanChat from './components/FanChat';
import AskMatch from './components/AskMatch';
import AdminPanel from './components/AdminPanel';
import AuthModal from './components/AuthModal';

const MOBILE_TABS = [
  { id: 'feed', label: 'Live Feed', Icon: Radio },
  { id: 'scorecard', label: 'Scorecard', Icon: BarChart3 },
  { id: 'predict', label: 'Predict', Icon: Target },
  { id: 'chat', label: 'Chat', Icon: MessageSquare },
  { id: 'ask', label: 'Ask AI', Icon: Sparkles },
];

function MatchCentre() {
  const { isAuthenticated } = useAuth();
  const notif = useNotifications();

  const [matches, setMatches] = useState([]);
  const [matchId, setMatchId] = useState('demo');
  const [match, setMatch] = useState(null);
  const [scorecard, setScorecard] = useState(null);
  const [balls, setBalls] = useState([]);
  const [summaries, setSummaries] = useState([]);
  const [leaderboard, setLeaderboard] = useState([]);
  const [myPredictions, setMyPredictions] = useState([]);
  const [chatMessages, setChatMessages] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [isOfflineCache, setIsOfflineCache] = useState(false);
  const [activeTab, setActiveTab] = useState('feed');
  const [desktopLeftTab, setDesktopLeftTab] = useState('feed');
  const [authOpen, setAuthOpen] = useState(false);
  const [initialSeq, setInitialSeq] = useState(0);

  const loadMatches = useCallback(async () => {
    try {
      const res = await api.listMatches();
      if (res?.matches?.length) {
        setMatches(res.matches);
      }
    } catch {
      // keep existing matches when offline
    }
  }, []);

  const loadMatchData = useCallback(async (id) => {
    setLoading(true);
    setError('');
    try {
      const [detail, ballsRes, lbRes, chatRes] = await Promise.all([
        api.getMatch(id),
        api.getBallsSince(id, 0),
        api.getLeaderboard(id),
        api.getChat(id, 50),
      ]);

      const fetchedBalls = ballsRes.balls || [];
      const currentRoundBalls = fetchedBalls
        .filter((b) => b.round === detail.match.currentRound)
        .slice(-60)
        .reverse();
      const maxSeq = fetchedBalls.reduce((acc, b) => Math.max(acc, b.seq || 0), detail.match.lastSeq || 0);

      setMatch(detail.match);
      setScorecard(detail.scorecard);
      setSummaries(detail.summaries || []);
      setBalls(currentRoundBalls);
      setLeaderboard(lbRes.leaderboard || []);
      setChatMessages(chatRes.messages || []);
      setInitialSeq(maxSeq);
      setIsOfflineCache(false);

      cacheMatchSnapshot(id, {
        match: detail.match,
        scorecard: detail.scorecard,
        summaries: detail.summaries || [],
        balls: currentRoundBalls.slice(0, 30),
        lastSeq: maxSeq,
      });
    } catch (err) {
      const cached = loadCachedMatchSnapshot(id);
      if (cached) {
        setMatch(cached.match);
        setScorecard(cached.scorecard);
        setSummaries(cached.summaries || []);
        setBalls(cached.balls || []);
        setInitialSeq(cached.lastSeq || 0);
        setIsOfflineCache(true);
      } else {
        setError(err.message || 'Unable to connect to Krikbuzz Live server.');
      }
    } finally {
      setLoading(false);
    }
  }, []);

  const loadMyPredictions = useCallback(async (id) => {
    if (!isAuthenticated) {
      setMyPredictions([]);
      return;
    }
    try {
      const res = await api.getMyPredictions(id);
      setMyPredictions(res.predictions || []);
    } catch {
      // ignore if offline
    }
  }, [isAuthenticated]);

  useEffect(() => {
    loadMatches();
  }, [loadMatches]);

  useEffect(() => {
    loadMatchData(matchId);
  }, [matchId, loadMatchData]);

  useEffect(() => {
    loadMyPredictions(matchId);
  }, [matchId, loadMyPredictions]);

  const handleWsEvent = useCallback(
    (msg) => {
      if (msg.type === 'ball') {
        setIsOfflineCache(false);
        setBalls((prev) => {
          if (prev.some((b) => b.seq === msg.seq)) return prev;
          return [msg, ...prev].slice(0, 60);
        });
        if (msg.scorecard) {
          setScorecard(msg.scorecard);
          setMatch((prev) => (prev ? { ...prev, status: msg.scorecard.status, lastSeq: msg.seq, currentInnings: msg.scorecard.currentInnings, currentRound: msg.scorecard.round } : prev));
          cacheMatchSnapshot(matchId, {
            match,
            scorecard: msg.scorecard,
            summaries,
            balls: [msg, ...balls].slice(0, 30),
            lastSeq: msg.seq,
          });
        }
        if (msg.wicket && !msg.replayed) {
          notif.notifyWicket(msg);
        }
      } else if (msg.type === 'ball_commentary') {
        setBalls((prev) =>
          prev.map((b) =>
            b.seq === msg.seq
              ? { ...b, commentary: msg.commentary, commentarySource: msg.source }
              : b
          )
        );
      } else if (msg.type === 'chat' && msg.message) {
        setChatMessages((prev) => {
          if (prev.some((m) => m.id === msg.message.id)) return prev;
          return [...prev, msg.message].slice(-100);
        });
      } else if (msg.type === 'leaderboard_update') {
        if (Array.isArray(msg.leaderboard)) {
          setLeaderboard(msg.leaderboard);
        }
        loadMyPredictions(matchId);
      } else if (msg.type === 'innings_summary' && msg.summary) {
        setSummaries((prev) => {
          const exists = prev.some((s) => s.innings === msg.summary.innings && s.round === msg.summary.round);
          return exists ? prev : [...prev, msg.summary];
        });
      } else if (msg.type === 'match_round') {
        setSummaries([]);
        setBalls([]);
        loadMatchData(matchId);
        loadMyPredictions(matchId);
      }
    },
    [matchId, match, summaries, balls, notif, loadMatchData, loadMyPredictions]
  );

  const { status: wsStatus, lastSeq, replayedCount, forceReconnect } = useMatchSocket({
    matchId,
    initialSeq,
    onEvent: handleWsEvent,
  });

  return (
    <div className="min-h-screen bg-[#0b1120] text-slate-100">
      <Header
        wsStatus={wsStatus}
        lastSeq={lastSeq}
        notifSupported={notif.supported}
        notifEnabled={notif.enabled}
        onToggleNotif={notif.toggle}
        onOpenAuth={() => setAuthOpen(true)}
        onForceReconnect={forceReconnect}
      />

      <main className="mx-auto max-w-7xl px-3 py-4 sm:px-6 space-y-4">
        {/* Match Selector */}
        {matches.length > 0 && (
          <nav aria-label="Matches" className="flex gap-2 overflow-x-auto pb-1 kb-scroll">
            {matches.map((m) => (
              <button
                key={m.id}
                type="button"
                onClick={() => setMatchId(m.id)}
                className={`shrink-0 rounded-xl border px-3.5 py-2 text-left text-xs transition ${
                  matchId === m.id
                    ? 'border-emerald-500/60 bg-emerald-500/15 text-white'
                    : 'border-slate-800 bg-[#111a2e] text-slate-400 hover:border-slate-600 hover:text-slate-200'
                }`}
              >
                <div className="flex items-center gap-2 font-bold">
                  <span>{m.teamAShort || m.teamA} vs {m.teamBShort || m.teamB}</span>
                  <span className={`rounded px-1.5 py-0.2 text-[9px] uppercase ${m.status === 'LIVE' ? 'bg-rose-500/20 text-rose-300' : 'bg-slate-800 text-slate-400'}`}>
                    {m.status}
                  </span>
                </div>
                <div className="mt-0.5 tabular-nums text-[11px] text-slate-400">
                  {m.scorecard?.currentInningsScore
                    ? `${m.scorecard.currentInningsScore.runs}/${m.scorecard.currentInningsScore.wickets} (${m.scorecard.currentInningsScore.overs})`
                    : m.series}
                </div>
              </button>
            ))}
          </nav>
        )}

        {error && (
          <div role="alert" className="rounded-2xl border border-rose-500/40 bg-rose-500/10 p-4 text-sm text-rose-200 flex items-center justify-between gap-3">
            <span>{error}</span>
            <button
              type="button"
              onClick={() => loadMatchData(matchId)}
              className="shrink-0 rounded-lg bg-rose-500 px-3 py-1.5 text-xs font-bold text-white hover:bg-rose-400"
            >
              Retry
            </button>
          </div>
        )}

        {/* Admin Simulator Controls (visible only to admin role) */}
        <AdminPanel
          matchId={matchId}
          autoSimulate={match?.autoSimulate}
          onRefresh={() => {
            loadMatches();
            loadMatchData(matchId);
          }}
        />

        {/* Hero Scoreboard */}
        <Scoreboard match={match} scorecard={scorecard} isOfflineCache={isOfflineCache} />

        {/* G2: Innings Summaries */}
        <InningsSummaryBanner summaries={summaries} />

        {/* Mobile Tab Switcher */}
        <div className="flex gap-1 overflow-x-auto rounded-xl border border-slate-800 bg-[#111a2e] p-1 lg:hidden kb-scroll" role="tablist">
          {MOBILE_TABS.map(({ id, label, Icon }) => (
            <button
              key={id}
              type="button"
              role="tab"
              aria-selected={activeTab === id}
              onClick={() => setActiveTab(id)}
              className={`flex shrink-0 items-center gap-1.5 rounded-lg px-3 py-2 text-xs font-semibold transition ${
                activeTab === id
                  ? 'bg-emerald-500 text-slate-950'
                  : 'text-slate-400 hover:text-white'
              }`}
            >
              <Icon className="h-3.5 w-3.5" aria-hidden="true" />
              {label}
            </button>
          ))}
        </div>

        {/* Desktop 2-Column Layout / Mobile Active Tab */}
        <div className="grid grid-cols-1 gap-4 lg:grid-cols-12">
          {/* Left column: Ball feed & Full Scorecard */}
          <div className="space-y-4 lg:col-span-7">
            <div className="hidden lg:flex gap-2">
              <button
                type="button"
                onClick={() => setDesktopLeftTab('feed')}
                className={`inline-flex items-center gap-1.5 rounded-xl border px-3.5 py-2 text-xs font-bold transition ${
                  desktopLeftTab === 'feed'
                    ? 'border-emerald-500/50 bg-emerald-500/15 text-emerald-300'
                    : 'border-slate-800 bg-[#111a2e] text-slate-400 hover:text-white'
                }`}
              >
                <Radio className="h-3.5 w-3.5" /> Ball-by-Ball Feed
              </button>
              <button
                type="button"
                onClick={() => setDesktopLeftTab('scorecard')}
                className={`inline-flex items-center gap-1.5 rounded-xl border px-3.5 py-2 text-xs font-bold transition ${
                  desktopLeftTab === 'scorecard'
                    ? 'border-emerald-500/50 bg-emerald-500/15 text-emerald-300'
                    : 'border-slate-800 bg-[#111a2e] text-slate-400 hover:text-white'
                }`}
              >
                <BarChart3 className="h-3.5 w-3.5" /> Full Scorecard
              </button>
            </div>

            {loading ? (
              <div className="space-y-2.5 animate-pulse">
                {[1, 2, 3, 4].map((i) => (
                  <div key={i} className="h-20 rounded-xl bg-[#111a2e] border border-slate-800" />
                ))}
              </div>
            ) : (
              <>
                <div className={`${activeTab === 'feed' ? 'block' : 'hidden'} ${desktopLeftTab === 'feed' ? 'lg:block' : 'lg:hidden'}`}>
                  <BallFeed balls={balls} replayedCount={replayedCount} />
                </div>
                <div className={`${activeTab === 'scorecard' ? 'block' : 'hidden'} ${desktopLeftTab === 'scorecard' ? 'lg:block' : 'lg:hidden'}`}>
                  <FullScorecard scorecard={scorecard} />
                </div>
              </>
            )}
          </div>

          {/* Right column: Ask AI, Predictions + Leaderboard, Fan Chat */}
          <div className="space-y-4 lg:col-span-5">
            <div className={`${activeTab === 'ask' ? 'block' : 'hidden'} lg:block`}>
              <AskMatch matchId={matchId} />
            </div>

            <div className={`space-y-4 ${activeTab === 'predict' ? 'block' : 'hidden'} lg:block`}>
              <PredictionPanel
                matchId={matchId}
                scorecard={scorecard}
                myPredictions={myPredictions}
                onPredictionCreated={(p) => setMyPredictions((prev) => [p, ...prev])}
                onOpenAuth={() => setAuthOpen(true)}
              />
              <Leaderboard entries={leaderboard} />
            </div>

            <div className={`${activeTab === 'chat' ? 'block' : 'hidden'} lg:block`}>
              <FanChat
                matchId={matchId}
                messages={chatMessages}
                onOpenAuth={() => setAuthOpen(true)}
              />
            </div>
          </div>
        </div>
      </main>

      <footer className="mt-8 border-t border-slate-800/70 py-4 text-center text-[11px] text-slate-500">
        Krikbuzz Live · React + Spring Boot + MongoDB + Native WebSockets · Grounded AI Commentary &amp; Q&amp;A
      </footer>

      <AuthModal open={authOpen} onClose={() => setAuthOpen(false)} />
    </div>
  );
}

export default function App() {
  return (
    <AuthProvider>
      <MatchCentre />
    </AuthProvider>
  );
}
