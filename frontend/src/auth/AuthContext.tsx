import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { getStoredToken, setUnauthorizedListener, storeToken } from '../api/client';
import { loginRequest, meRequest, registerRequest, type RegisterPayload } from '../api/services';
import type { Role, User } from '../api/types';

interface AuthContextValue {
  user: User | null;
  loading: boolean;
  login: (email: string, password: string) => Promise<User>;
  register: (payload: RegisterPayload) => Promise<User>;
  logout: () => void;
  hasRole: (...roles: Role[]) => boolean;
}

const USER_KEY = 'insurance.user';

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

function readStoredUser(): User | null {
  try {
    const raw = localStorage.getItem(USER_KEY);
    return raw ? (JSON.parse(raw) as User) : null;
  } catch {
    return null;
  }
}

function storeUser(user: User | null): void {
  if (user) {
    localStorage.setItem(USER_KEY, JSON.stringify(user));
  } else {
    localStorage.removeItem(USER_KEY);
  }
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(readStoredUser);
  const [loading, setLoading] = useState<boolean>(Boolean(getStoredToken()));

  const logout = useCallback(() => {
    storeToken(null);
    storeUser(null);
    setUser(null);
  }, []);

  // Validate a stored token once at start-up so expired tokens log the user out.
  useEffect(() => {
    let cancelled = false;
    if (!getStoredToken()) {
      setLoading(false);
      return;
    }
    meRequest()
      .then((profile) => {
        if (!cancelled) {
          setUser(profile);
          storeUser(profile);
        }
      })
      .catch(() => {
        if (!cancelled) {
          logout();
        }
      })
      .finally(() => {
        if (!cancelled) {
          setLoading(false);
        }
      });
    return () => {
      cancelled = true;
    };
  }, [logout]);

  useEffect(() => {
    setUnauthorizedListener(() => {
      storeUser(null);
      setUser(null);
    });
    return () => setUnauthorizedListener(null);
  }, []);

  const login = useCallback(async (email: string, password: string) => {
    const response = await loginRequest(email, password);
    storeToken(response.accessToken);
    storeUser(response.user);
    setUser(response.user);
    return response.user;
  }, []);

  const register = useCallback(async (payload: RegisterPayload) => {
    const response = await registerRequest(payload);
    storeToken(response.accessToken);
    storeUser(response.user);
    setUser(response.user);
    return response.user;
  }, []);

  const hasRole = useCallback((...roles: Role[]) => (user ? roles.includes(user.role) : false), [user]);

  const value = useMemo<AuthContextValue>(
    () => ({ user, loading, login, register, logout, hasRole }),
    [user, loading, login, register, logout, hasRole],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used inside AuthProvider');
  }
  return context;
}
