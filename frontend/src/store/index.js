import { defineStore } from 'pinia'

export const useZrStore = defineStore('zr', {
  state: () => ({
    token: localStorage.getItem('zr_token') || '',
    username: localStorage.getItem('zr_username') || ''
  }),
  actions: {
    setLogin(token, username) {
      this.token = token
      this.username = username
      localStorage.setItem('zr_token', token)
      localStorage.setItem('zr_username', username)
    },
    logout() {
      this.token = ''
      this.username = ''
      localStorage.removeItem('zr_token')
      localStorage.removeItem('zr_username')
    }
  }
})
