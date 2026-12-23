
import axios from 'axios'

/**
 * api.js - All HTTP calls to the Spring Boot backend.
 *
 * Features:
 * - Automatically attaches JWT token to requests.
 * - Handles expired JWT tokens.
 * - Does not redirect or refresh the page for failed login.
 * - Does not redirect or refresh the page for registration errors.
 * - Preserves existing API endpoints.
 */

// Create Axios instance
const api = axios.create({
  baseURL: '',
  headers: {
    'Content-Type': 'application/json'
  },
  timeout: 30000
})

// Request interceptor
// Automatically attaches JWT token to requests
api.interceptors.request.use(
  (config) => {
    const token = localStorage.getItem('coderank_token')

    if (token) {
      config.headers['Authorization'] = `Bearer ${token}`
    }

    return config
  },
  (error) => {
    return Promise.reject(error)
  }
)

// Response interceptor
// Handles unauthorized responses (401)
api.interceptors.response.use(
  (response) => {
    return response
  },
  (error) => {

    const status = error.response?.status
    const requestUrl = error.config?.url || ''

    // Identify authentication requests
    const isAuthRequest =
      requestUrl.includes('/auth/login') ||
      requestUrl.includes('/auth/register')

    // Handle expired or invalid JWT for protected API requests only
    if (status === 401 && !isAuthRequest) {

      // Clear expired authentication data
      localStorage.removeItem('coderank_token')
      localStorage.removeItem('coderank_user')

      // Redirect only if not already on login page
      if (window.location.pathname !== '/login') {
        window.location.replace('/login')
      }
    }

    // Return error to the calling component
    return Promise.reject(error)
  }
)

// Authentication API calls
export const authService = {

  // POST /auth/register
  // Request: { username, email, password }
  register: (data) => api.post('/auth/register', data),

  // POST /auth/login
  // Request: { username, password }
  login: (data) => api.post('/auth/login', data)

}

// Code Execution API calls
export const executionService = {

  // POST /api/execute
  execute: (data) => api.post('/api/execute', data),

  // GET /api/executions/history
  getHistory: () => api.get('/api/executions/history')

}

// Export Axios instance
export default api
