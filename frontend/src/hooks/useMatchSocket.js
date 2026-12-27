import { useEffect, useRef, useState } from 'react';
import { getWsBaseUrl } from '../api/api';

/**
 * Manages the native WebSocket connection at /ws?matchId=<id>&since=<seq>
 * - Tracks `lastSeq` across reconnects so every missed ball is replayed in order BEFORE live ones.
 * - Uses exponential backoff on disconnect and immediately reconnects when browser fires `online`.
 */
export function useMatchSocket({ matchId, initialSeq = 0, onEvent }) {
  const [status, setStatus] = useState('connecting'); // connecting | live | reconnecting | offline
  const [lastSeq, setLastSeq] = useState(initialSeq);
  const [replayedCount, setReplayedCount] = useState(0);

  const lastSeqRef = useRef(initialSeq);
  const onEventRef = useRef(onEvent);
  const wsRef = useRef(null);
  const reconnectTimerRef = useRef(null);
  const attemptRef = useRef(0);
  const mountedRef = useRef(true);

  useEffect(() => {
    onEventRef.current = onEvent;
  }, [onEvent]);

  useEffect(() => {
    if (initialSeq > lastSeqRef.current) {
      lastSeqRef.current = initialSeq;
      setLastSeq(initialSeq);
    }
  }, [initialSeq]);

  useEffect(() => {
    mountedRef.current = true;
    lastSeqRef.current = initialSeq;
    setLastSeq(initialSeq);
    setReplayedCount(0);
    attemptRef.current = 0;

    function clearTimer() {
      if (reconnectTimerRef.current) {
        clearTimeout(reconnectTimerRef.current);
        reconnectTimerRef.current = null;
      }
    }

    function connect() {
      if (!mountedRef.current || !matchId) return;
      if (!navigator.onLine) {
        setStatus('offline');
        return;
      }

      clearTimer();
      setStatus(attemptRef.current === 0 ? 'connecting' : 'reconnecting');

      const wsUrl = `${getWsBaseUrl()}?matchId=${encodeURIComponent(matchId)}&since=${lastSeqRef.current}`;
      let socket;
      try {
        socket = new WebSocket(wsUrl);
      } catch {
        scheduleReconnect();
        return;
      }
      wsRef.current = socket;

      socket.onopen = () => {
        if (!mountedRef.current) {
          socket.close();
          return;
        }
        attemptRef.current = 0;
        setStatus('live');
      };

      socket.onmessage = (event) => {
        let msg;
        try {
          msg = JSON.parse(event.data);
        } catch {
          return;
        }

        if (msg.type === 'ball' && typeof msg.seq === 'number') {
          if (msg.seq <= lastSeqRef.current) {
            return; // client-side dedup safety belt
          }
          lastSeqRef.current = msg.seq;
          setLastSeq(msg.seq);
        } else if (msg.type === 'connected' && typeof msg.replayedCount === 'number') {
          setReplayedCount(msg.replayedCount);
        }

        onEventRef.current?.(msg);
      };

      socket.onclose = () => {
        if (!mountedRef.current) return;
        scheduleReconnect();
      };

      socket.onerror = () => {
        socket.close();
      };
    }

    function scheduleReconnect() {
      if (!mountedRef.current) return;
      if (!navigator.onLine) {
        setStatus('offline');
        return;
      }
      setStatus('reconnecting');
      const delay = Math.min(1000 * Math.pow(1.6, attemptRef.current), 8000);
      attemptRef.current += 1;
      reconnectTimerRef.current = setTimeout(connect, delay);
    }

    const handleOnline = () => {
      attemptRef.current = 0;
      connect();
    };
    const handleOffline = () => {
      clearTimer();
      setStatus('offline');
      wsRef.current?.close();
    };

    window.addEventListener('online', handleOnline);
    window.addEventListener('offline', handleOffline);

    const heartbeat = setInterval(() => {
      if (wsRef.current && wsRef.current.readyState === WebSocket.OPEN) {
        wsRef.current.send('ping');
      }
    }, 25000);

    connect();

    return () => {
      mountedRef.current = false;
      clearTimer();
      clearInterval(heartbeat);
      window.removeEventListener('online', handleOnline);
      window.removeEventListener('offline', handleOffline);
      if (wsRef.current) {
        wsRef.current.onclose = null;
        wsRef.current.close();
      }
    };
  }, [matchId]);

  const forceReconnect = () => {
    attemptRef.current = 0;
    if (wsRef.current) {
      wsRef.current.close();
    }
  };

  return { status, lastSeq, replayedCount, forceReconnect };
}
