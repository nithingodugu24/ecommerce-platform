import React, { createContext, useContext, useState, useEffect } from 'react';
import { api, getToken, getStoredUser, refreshSession, setToken, setStoredUser } from '../api/client';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(getStoredUser);
  const [token, setTokenState] = useState(getToken);
  const [authReady, setAuthReady] = useState(() => !getStoredUser() || Boolean(getToken()));
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    let active = true;
    const handleSessionEnded = () => {
      if (!active) return;
      setUser(null);
      setTokenState(null);
      setAuthReady(true);
    };
    window.addEventListener('ecom:session-ended', handleSessionEnded);

    if (getStoredUser() && !getToken()) {
      refreshSession()
        .then((data) => {
          if (active) {
            setUser({
              userId: data.userId,
              email: data.email,
              role: data.role,
              status: data.status,
            });
            setTokenState(data.accessToken);
            setAuthReady(true);
          }
        })
        .catch(() => {
          if (active) {
            setUser(null);
            setTokenState(null);
            setAuthReady(true);
          }
        });
    } else {
      setAuthReady(true);
    }

    return () => {
      active = false;
      window.removeEventListener('ecom:session-ended', handleSessionEnded);
    };
  }, []);

  const isAuthenticated = Boolean(token);
  const isAdmin = isAuthenticated && user?.role === 'ADMIN';

  const login = async (email, password) => {
    setLoading(true);
    try {
      const data = await api.auth.login(email, password);
      setUser({
        userId: data.userId,
        email: data.email,
        role: data.role,
        status: data.status,
      });
      setTokenState(data.accessToken);
      setAuthReady(true);
      return data;
    } finally {
      setLoading(false);
    }
  };

  const register = async (email, password) => {
    setLoading(true);
    try {
      return await api.auth.register(email, password);
    } finally {
      setLoading(false);
    }
  };

  const changePassword = async (currentPassword, newPassword) => {
    setLoading(true);
    try {
      await api.auth.changePassword(currentPassword, newPassword);
      setToken(null);
      setStoredUser(null);
      setUser(null);
      setTokenState(null);
    } finally {
      setLoading(false);
    }
  };

  const logout = async () => {
    await api.auth.logout();
    setUser(null);
    setTokenState(null);
  };

  return (
    <AuthContext.Provider
      value={{
        user,
        token,
        isAuthenticated,
        isAdmin,
        authReady,
        loading,
        login,
        register,
        changePassword,
        logout,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export const useAuth = () => useContext(AuthContext);
