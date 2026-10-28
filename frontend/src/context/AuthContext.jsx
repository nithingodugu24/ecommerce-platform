import React, { createContext, useContext, useState, useEffect } from 'react';
import { api, getToken, getStoredUser, refreshSession } from '../api/client';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(getStoredUser);
  const [token, setTokenState] = useState(getToken);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    let active = true;
    const ended = () => { setUser(null); setTokenState(null); };
    window.addEventListener('ecom:session-ended', ended);
    refreshSession().then(data => { if (active) { setUser(data); setTokenState(data.accessToken); } }).catch(() => {});
    return () => { active = false; window.removeEventListener('ecom:session-ended', ended); };
  }, []);
  const isAuthenticated = !!token;
  const isAdmin = user?.role === 'ADMIN';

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

  const logout = async () => {
    await api.auth.logout();
    setUser(null);
    setTokenState(null);
  };

  return (
    <AuthContext.Provider value={{
      user,
      token,
      isAuthenticated,
      isAdmin,
      loading,
      login,
      register,
      logout
    }}>
      {children}
    </AuthContext.Provider>
  );
}

export const useAuth = () => useContext(AuthContext);
