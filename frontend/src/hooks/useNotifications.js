import { useCallback, useState } from 'react';

const NOTIF_PREF_KEY = 'krikbuzz_wicket_alerts';

export function useNotifications() {
  const supported = typeof window !== 'undefined' && 'Notification' in window;
  const [enabled, setEnabled] = useState(() => {
    if (!supported) return false;
    try {
      return localStorage.getItem(NOTIF_PREF_KEY) === 'true' && Notification.permission === 'granted';
    } catch {
      return false;
    }
  });

  const toggle = useCallback(async () => {
    if (!supported) return false;
    if (enabled) {
      setEnabled(false);
      localStorage.setItem(NOTIF_PREF_KEY, 'false');
      return false;
    }
    let perm = Notification.permission;
    if (perm === 'default') {
      perm = await Notification.requestPermission();
    }
    const granted = perm === 'granted';
    setEnabled(granted);
    localStorage.setItem(NOTIF_PREF_KEY, granted ? 'true' : 'false');
    return granted;
  }, [enabled, supported]);

  const notifyWicket = useCallback(
    async (ball) => {
      if (!supported || !enabled || Notification.permission !== 'granted') return;
      const title = `WICKET! ${ball.battingTeam} ${ball.scoreText}`;
      const body = `${ball.batter} (${ball.wicketType || 'OUT'}) off ${ball.bowler} at ${ball.overLabel}`;
      try {
        if ('serviceWorker' in navigator) {
          const reg = await navigator.serviceWorker.getRegistration();
          if (reg) {
            await reg.showNotification(title, {
              body,
              icon: '/icon.svg',
              badge: '/icon.svg',
              tag: `wicket-${ball.matchId}-${ball.seq}`,
            });
            return;
          }
        }
        new Notification(title, { body, icon: '/icon.svg' });
      } catch {
        // ignore notification errors on restricted environments
      }
    },
    [enabled, supported]
  );

  return { supported, enabled, toggle, notifyWicket };
}
