import { Bell, BellOff, LogOut, Radio, Shield, User, Wifi, WifiOff } from 'lucide-react';
import { useAuth } from '../context/AuthContext';

export default function Header({
  wsStatus,
  lastSeq,
  notifSupported,
  notifEnabled,
  onToggleNotif,
  onOpenAuth,
  onForceReconnect,
}) {
  const { user, isAuthenticated, isAdmin, logout } = useAuth();

  const statusMeta = {
    live: { label: 'LIVE', cls: 'bg-emerald-500/15 text-emerald-300 border-emerald-500/40', Icon: Radio, dot: true },
    connecting: { label: 'CONNECTING', cls: 'bg-amber-500/15 text-amber-300 border-amber-500/40', Icon: Wifi, dot: false },
    reconnecting: { label: 'CATCHING UP', cls: 'bg-amber-500/15 text-amber-300 border-amber-500/40', Icon: Wifi, dot: false },
    offline: { label: 'OFFLINE', cls: 'bg-rose-500/15 text-rose-300 border-rose-500/40', Icon: WifiOff, dot: false },
  }[wsStatus] || { label: 'OFFLINE', cls: 'bg-slate-700 text-slate-300 border-slate-600', Icon: WifiOff, dot: false };

  return (
    <header className="sticky top-0 z-40 border-b border-slate-800/80 bg-[#0b1120]/90 backdrop-blur-md">
      <div className="mx-auto flex max-w-7xl items-center justify-between gap-2 px-3 py-2.5 sm:px-6">
        <div className="flex items-center gap-2.5 min-w-0">
          <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-gradient-to-br from-emerald-500 to-teal-700 shadow-lg shadow-emerald-950/50">
            <span className="text-base font-black tracking-tight text-slate-950">K</span>
          </div>
          <div className="min-w-0">
            <h1 className="truncate text-base font-extrabold tracking-tight text-white sm:text-lg">
              Krikbuzz <span className="text-emerald-400">Live</span>
            </h1>
            <p className="hidden text-[11px] text-slate-400 sm:block">
              Real-time AI cricket match centre
            </p>
          </div>
        </div>

        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={onForceReconnect}
            title={`WebSocket status (seq #${lastSeq}). Click to test reconnect replay.`}
            aria-label={`Connection status ${statusMeta.label}, sequence ${lastSeq}`}
            className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-[11px] font-semibold tracking-wide transition hover:opacity-90 ${statusMeta.cls}`}
          >
            {statusMeta.dot ? (
              <span className="live-dot h-2 w-2 rounded-full bg-emerald-400" aria-hidden="true" />
            ) : (
              <statusMeta.Icon className="h-3.5 w-3.5" aria-hidden="true" />
            )}
            <span>{statusMeta.label}</span>
            <span className="hidden tabular-nums opacity-75 md:inline">#{lastSeq}</span>
          </button>

          {notifSupported && (
            <button
              type="button"
              onClick={onToggleNotif}
              aria-pressed={notifEnabled}
              aria-label={notifEnabled ? 'Disable wicket alerts' : 'Enable wicket alerts'}
              title={notifEnabled ? 'Wicket alerts ON' : 'Enable wicket push alerts'}
              className={`inline-flex h-8 w-8 items-center justify-center rounded-lg border transition ${
                notifEnabled
                  ? 'border-amber-400/50 bg-amber-500/15 text-amber-300'
                  : 'border-slate-700 bg-slate-800/70 text-slate-400 hover:text-slate-200'
              }`}
            >
              {notifEnabled ? <Bell className="h-4 w-4" /> : <BellOff className="h-4 w-4" />}
            </button>
          )}

          {isAuthenticated ? (
            <div className="flex items-center gap-1.5">
              <span className="inline-flex items-center gap-1.5 rounded-lg border border-slate-700/80 bg-slate-800/70 px-2.5 py-1.5 text-xs font-medium text-slate-200">
                {isAdmin ? (
                  <Shield className="h-3.5 w-3.5 text-amber-400" aria-hidden="true" />
                ) : (
                  <User className="h-3.5 w-3.5 text-emerald-400" aria-hidden="true" />
                )}
                <span className="max-w-[90px] truncate">{user.name}</span>
              </span>
              <button
                type="button"
                onClick={logout}
                aria-label="Log out"
                title="Log out"
                className="inline-flex h-8 w-8 items-center justify-center rounded-lg border border-slate-700 bg-slate-800/70 text-slate-400 transition hover:border-rose-500/40 hover:text-rose-300"
              >
                <LogOut className="h-4 w-4" />
              </button>
            </div>
          ) : (
            <button
              type="button"
              onClick={onOpenAuth}
              className="rounded-lg bg-emerald-500 px-3 py-1.5 text-xs font-bold text-slate-950 transition hover:bg-emerald-400"
            >
              Sign in
            </button>
          )}
        </div>
      </div>
    </header>
  );
}
