import { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { api, clearAuth, getStoredToken, getStoredUser, saveAuth } from '../api/api';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [token, setToken] = useState(() => getStoredToken());
  const [user, setUser] = useState(() => getStoredUser());
  const [authLoading, setAuthLoading] = useState(false);

  // Verify stored token on mount (soft fail if offline so PWA still loads cached user)
  useEffect(() => {
    const existing = getStoredToken();
    if (!existing) return;
    let active = true;
    api.me(existing)
      .then((res) => {
        if (active && res?.user) {
          setUser(res.user);
          saveAuth(existing, res.user);
        }
      })
      .catch((err) => {
        if (active && err.status === 401) {
          clearAuth();
          setToken(null);
          setUser(null);
        }
      });
    return () => {
      active = false;
    };
  }, []);

  const login = useCallback(async (email, password) => {
    setAuthLoading(true);
    try {
      const res = await api.login({ email, password });
      saveAuth(res.token, res.user);
      setToken(res.token);
      setUser(res.user);
      return res.user;
    } finally {
      setAuthLoading(false);
    }
  }, []);

  const signup = useCallback(async (name, email, password) => {
    setAuthLoading(true);
    try {
      const res = await api.signup({ name, email, password });
      saveAuth(res.token, res.user);
      setToken(res.token);
      setUser(res.user);
      return res.user;
    } finally {
      setAuthLoading(false);
    }
  }, []);

  const logout = useCallback(() => {
    clearAuth();
    setToken(null);
    setUser(null);
  }, []);

  return (
    <AuthContext.Provider value={{ token, user, isAuthenticated: Boolean(token && user), isAdmin: user?.role === 'admin', authLoading, login, signup, logout }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used within AuthProvider');
  return ctx;
}
