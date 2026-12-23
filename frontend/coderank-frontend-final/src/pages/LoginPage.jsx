
import { useState } from 'react'
import { Link, useNavigate, useLocation } from 'react-router-dom'
import { toast } from 'react-hot-toast'
import { Eye, EyeOff, Loader, Terminal } from 'lucide-react'
import { authService } from '../services/api'
import { useAuth } from '../context/AuthContext'

export default function LoginPage() {
  const [form, setForm] = useState({
    username: '',
    password: ''
  })

  const [errors, setErrors] = useState({})
  const [showPassword, setShowPassword] = useState(false)
  const [loading, setLoading] = useState(false)

  const { login } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()

  const redirectTo = location.state?.from?.pathname || '/dashboard'

  // Validation
  const validate = () => {
    const errs = {}

    if (!form.username.trim()) {
      errs.username = 'Username is required'
    }

    if (!form.password) {
      errs.password = 'Password is required'
    }

    return errs
  }

  // Handle input changes
  const handleChange = (e) => {
    const { name, value } = e.target

    setForm(prev => ({
      ...prev,
      [name]: value
    }))

    if (errors[name]) {
      setErrors(prev => ({
        ...prev,
        [name]: ''
      }))
    }

    // Clear general login error when credentials are edited
    if (errors.general) {
      setErrors(prev => ({
        ...prev,
        general: ''
      }))
    }
  }

  // Handle login
  const handleSubmit = async (e) => {
    e.preventDefault()

    const errs = validate()

    if (Object.keys(errs).length > 0) {
      setErrors(errs)
      return
    }

    setLoading(true)

    try {
      const { data } = await authService.login(form)

      login(data)

      toast.success(`Welcome back, ${data.username}!`, {
        duration: 5000
      })

      navigate(redirectTo, { replace: true })

    } catch (err) {
      const msg =
        err.response?.data?.message ||
        'Invalid username or password'

      toast.error(msg, {
        duration: 5000
      })

      setErrors({
        general: msg
      })

    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="min-h-screen bg-[#1e1e2e] flex items-center justify-center p-4">
      <div className="w-full max-w-md fade-in">

        {/* Logo */}
        <div className="text-center mb-8">
          <div className="inline-flex items-center justify-center w-12 h-12 bg-green-600 rounded-xl mb-3">
            <Terminal size={24} className="text-white" />
          </div>

          <h1 className="text-2xl font-bold text-white">
            CodeRank
          </h1>

          <p className="text-[#6c7086] text-sm mt-1">
            Online Code Execution Platform
          </p>
        </div>

        {/* Login Card */}
        <div className="panel p-8">
          <h2 className="text-lg font-semibold text-white mb-6">
            Sign in to your account
          </h2>

          <form onSubmit={handleSubmit} className="space-y-4">

            {/* Username */}
            <div>
              <label className="block text-sm font-medium text-[#cdd6f4] mb-1.5">
                Username
              </label>

              <input
                name="username"
                type="text"
                value={form.username}
                onChange={handleChange}
                className={`input-field ${errors.username ? 'border-red-500 focus:ring-red-500' : ''}`}
                placeholder="Enter your username"
                autoComplete="username"
                autoFocus
              />

              {errors.username && (
                <p className="text-red-400 text-xs mt-1">
                  {errors.username}
                </p>
              )}
            </div>

            {/* Password */}
            <div>
              <label className="block text-sm font-medium text-[#cdd6f4] mb-1.5">
                Password
              </label>

              <div className="relative">
                <input
                  name="password"
                  type={showPassword ? 'text' : 'password'}
                  value={form.password}
                  onChange={handleChange}
                  className={`input-field pr-11 ${errors.password ? 'border-red-500 focus:ring-red-500' : ''}`}
                  placeholder="Enter your password"
                  autoComplete="current-password"
                />

                <button
                  type="button"
                  onClick={() => setShowPassword(prev => !prev)}
                  className="absolute right-3 top-1/2 -translate-y-1/2 text-[#585b70] hover:text-[#cdd6f4] transition-colors"
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                >
                  {showPassword
                    ? <EyeOff size={16} />
                    : <Eye size={16} />
                  }
                </button>
              </div>

              {errors.password && (
                <p className="text-red-400 text-xs mt-1">
                  {errors.password}
                </p>
              )}
            </div>

            {/* General Login Error */}
            {errors.general && (
              <div className="bg-red-900/30 border border-red-500/40 rounded-lg p-3">
                <p className="text-red-400 text-sm">
                  {errors.general}
                </p>
              </div>
            )}

            {/* Submit Button */}
            <button
              type="submit"
              disabled={loading}
              className="btn-primary w-full justify-center py-3 mt-2"
            >
              {loading ? (
                <>
                  <Loader size={16} className="spin" />
                  Signing in...
                </>
              ) : (
                'Sign In'
              )}
            </button>

          </form>

          {/* Register Link */}
          <p className="text-center text-sm text-[#6c7086] mt-6">
            Don't have an account?{' '}

            <Link
              to="/register"
              className="text-green-400 hover:text-green-300 font-medium transition-colors"
            >
              Create one
            </Link>
          </p>

        </div>
      </div>
    </div>
  )
}
