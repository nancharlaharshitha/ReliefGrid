import React, { createContext, useContext, useEffect, useState } from 'react'
import { api, setUnauthorizedHandler, tokenStore } from '../api'

const AuthContext = createContext(null)

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null)
  const [checking, setChecking] = useState(true)

  useEffect(() => {
    setUnauthorizedHandler(() => setUser(null))
    const token = tokenStore.get()
    if (!token) {
      setChecking(false)
      return
    }
    api.me()
      .then(u => setUser(u))
      .catch(() => {
        tokenStore.set('')
        setUser(null)
      })
      .finally(() => setChecking(false))
  }, [])

  const login = async (email, password) => {
    const res = await api.login({ email, password })
    tokenStore.set(res.token)
    setUser(res.user)
    return res.user
  }

  const register = async payload => {
    const res = await api.register(payload)
    tokenStore.set(res.token)
    setUser(res.user)
    return res.user
  }

  const logout = () => {
    tokenStore.set('')
    setUser(null)
  }

  const role = user?.role || ''
  const value = {
    user,
    checking,
    login,
    register,
    logout,
    isCoordinator: role === 'COORDINATOR',
    isWarehouse: role === 'WAREHOUSE_MANAGER' || role === 'COORDINATOR',
    isNgo: role === 'NGO' || role === 'COORDINATOR'
  }

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export const useAuth = () => useContext(AuthContext)
