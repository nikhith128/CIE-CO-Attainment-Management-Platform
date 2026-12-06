import {
  useCallback,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react';
import * as authApi from '../../api/authApi';
import type { AuthUser, LoginRequest } from '../../api/types';
import { AuthContext, type AuthContextValue } from './useAuth';

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(null);
  const [isLoading, setIsLoading] = useState<boolean>(true);

  useEffect(() => {
    let active = true;

    async function hydrateSession() {
      const currentUser = await authApi.fetchCurrentUser();
      if (active) {
        setUser(currentUser);
        setIsLoading(false);
      }
    }

    void hydrateSession();
    return () => {
      active = false;
    };
  }, []);

  const signIn = useCallback(async (credentials: LoginRequest): Promise<AuthUser> => {
    const response = await authApi.login(credentials);
    setUser(response.user);
    return response.user;
  }, []);

  const signOut = useCallback(async () => {
    await authApi.logout();
    setUser(null);
  }, []);

  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      isLoading,
      isAuthenticated: user !== null,
      signIn,
      signOut,
    }),
    [user, isLoading, signIn, signOut],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
