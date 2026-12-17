import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useRef,
  useState,
  type ReactNode,
} from 'react';
import { registerAuthHandlers, setAccessToken } from '../lib/apiClient';
import {
  fetchCurrentUser,
  hasSessionHint,
  loginUser,
  logoutUser,
  refreshAuthSession,
  registerUser,
  switchActiveBusiness,
  type AuthResponse,
  type LoginPayload,
  type RegisterPayload,
  type UserProfile,
} from '../services/authService';
import { createBusiness, type CreateBusinessPayload } from '../services/businessService';

export interface AuthContextValue {
  user: UserProfile | null;
  accessToken: string | null;
  isInitializing: boolean;
  isAuthenticated: boolean;
  login: (payload: LoginPayload) => Promise<AuthResponse>;
  register: (payload: RegisterPayload) => Promise<AuthResponse>;
  logout: () => Promise<void>;
  switchBusiness: (businessId: string) => Promise<AuthResponse>;
  onboardBusiness: (payload: CreateBusinessPayload) => Promise<AuthResponse>;
  refreshProfile: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<UserProfile | null>(null);
  const [token, setToken] = useState<string | null>(null);
  const [isInitializing, setIsInitializing] = useState(true);
  const refreshPromiseRef = useRef<Promise<string | null> | null>(null);

  const applySession = useCallback((auth: AuthResponse) => {
    setAccessToken(auth.accessToken);
    setToken(auth.accessToken);
    setUser(auth.user);
  }, []);

  const clearSession = useCallback(() => {
    setAccessToken(null);
    setToken(null);
    setUser(null);
  }, []);

  const refreshAccessToken = useCallback(async (): Promise<string | null> => {
    if (!hasSessionHint()) {
      clearSession();
      return null;
    }
    if (refreshPromiseRef.current) {
      return refreshPromiseRef.current;
    }

    const promise = (async () => {
      try {
        const auth = await refreshAuthSession();
        applySession(auth);
        return auth.accessToken;
      } catch {
        clearSession();
        return null;
      } finally {
        refreshPromiseRef.current = null;
      }
    })();

    refreshPromiseRef.current = promise;
    return promise;
  }, [applySession, clearSession]);

  useEffect(() => {
    registerAuthHandlers({
      onRefresh: refreshAccessToken,
      onUnauthorized: clearSession,
    });
  }, [refreshAccessToken, clearSession]);

  useEffect(() => {
    let mounted = true;
    if (!hasSessionHint()) {
      clearSession();
      setIsInitializing(false);
      return () => {
        mounted = false;
      };
    }
    (async () => {
      try {
        const auth = await refreshAuthSession();
        if (mounted) {
          applySession(auth);
        }
      } catch {
        if (mounted) {
          clearSession();
        }
      } finally {
        if (mounted) {
          setIsInitializing(false);
        }
      }
    })();

    return () => {
      mounted = false;
    };
  }, [applySession, clearSession]);

  const login = useCallback(
    async (payload: LoginPayload) => {
      const auth = await loginUser(payload);
      applySession(auth);
      return auth;
    },
    [applySession],
  );

  const register = useCallback(
    async (payload: RegisterPayload) => {
      const auth = await registerUser(payload);
      applySession(auth);
      return auth;
    },
    [applySession],
  );

  const logout = useCallback(async () => {
    try {
      await logoutUser();
    } finally {
      clearSession();
    }
  }, [clearSession]);

  const switchBusiness = useCallback(
    async (businessId: string) => {
      const auth = await switchActiveBusiness(businessId);
      applySession(auth);
      return auth;
    },
    [applySession],
  );

  const onboardBusiness = useCallback(
    async (payload: CreateBusinessPayload) => {
      const res = await createBusiness(payload);
      applySession(res.auth);
      return res.auth;
    },
    [applySession],
  );

  const refreshProfile = useCallback(async () => {
    const profile = await fetchCurrentUser();
    setUser(profile);
  }, []);

  return (
    <AuthContext.Provider
      value={{
        user,
        accessToken: token,
        isInitializing,
        isAuthenticated: Boolean(user && token),
        login,
        register,
        logout,
        switchBusiness,
        onboardBusiness,
        refreshProfile,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used inside AuthProvider');
  }
  return ctx;
}
