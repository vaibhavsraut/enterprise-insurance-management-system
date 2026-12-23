import { useState, type FormEvent } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { toApiError } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { ErrorBanner } from '../components/ui';

const DEMO_ACCOUNTS = [
  { role: 'Admin', email: 'admin@insurance.local', password: 'Admin@123' },
  { role: 'Agent', email: 'agent@insurance.local', password: 'Agent@123' },
  { role: 'Customer', email: 'customer@insurance.local', password: 'Customer@123' },
];

export default function LoginPage() {
  const { user, login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  if (user) {
    return <Navigate to={user.role === 'ADMIN' ? '/dashboard' : '/policies'} replace />;
  }

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault();
    setError('');
    if (!email.trim() || !password) {
      setError('Enter your email and password.');
      return;
    }
    setSubmitting(true);
    try {
      const loggedIn = await login(email.trim(), password);
      const from = (location.state as { from?: string } | null)?.from;
      const home = loggedIn.role === 'ADMIN' ? '/dashboard' : '/policies';
      navigate(from && from !== '/login' ? from : home, { replace: true });
    } catch (err) {
      setError(toApiError(err).message);
    } finally {
      setSubmitting(false);
    }
  };

  const fillDemo = (demoEmail: string, demoPassword: string) => {
    setEmail(demoEmail);
    setPassword(demoPassword);
    setError('');
  };

  return (
    <div className="auth-page">
      <div className="auth-hero">
        <div className="brand brand-light">
          <span className="brand-mark" aria-hidden="true">
            IM
          </span>
          <div>
            <div className="brand-name">Insurance MS</div>
            <div className="brand-sub">Enterprise Insurance Management</div>
          </div>
        </div>
        <h1>One place for policies, premiums, claims and payments.</h1>
        <p>
          Issue life, health and motor policies with a transparent rule-based premium engine. Manage nominees, review
          claims, record payments and track the business with live reports.
        </p>
        <ul className="auth-points">
          <li>Role-based access for admins, agents and customers</li>
          <li>Premium breakdown shown factor by factor</li>
          <li>Claim workflow from submission to settlement</li>
          <li>Dashboard and reports built on real database totals</li>
        </ul>
      </div>

      <div className="auth-panel">
        <form className="auth-card" onSubmit={handleSubmit} noValidate>
          <h2>Sign in</h2>
          <p className="muted">Use your account to continue.</p>

          {error && <ErrorBanner message={error} />}

          <label className="field">
            <span>Email</span>
            <input
              data-testid="login-email"
              type="email"
              autoComplete="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="you@example.com"
            />
          </label>

          <label className="field">
            <span>Password</span>
            <input
              data-testid="login-password"
              type="password"
              autoComplete="current-password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              placeholder="Your password"
            />
          </label>

          <button
            data-testid="login-submit"
            type="submit"
            className="btn btn-primary btn-block"
            disabled={submitting}
          >
            {submitting ? 'Signing in...' : 'Sign in'}
          </button>

          <p className="auth-switch">
            New customer? <Link to="/register">Create an account</Link>
          </p>

          <div className="demo-box">
            <div className="demo-title">Demo accounts (seeded locally)</div>
            <div className="demo-buttons">
              {DEMO_ACCOUNTS.map((demo) => (
                <button
                  key={demo.role}
                  type="button"
                  className="btn btn-small btn-secondary"
                  data-testid={`demo-${demo.role.toLowerCase()}`}
                  onClick={() => fillDemo(demo.email, demo.password)}
                >
                  {demo.role}
                </button>
              ))}
            </div>
            <div className="demo-hint">Click a role to fill the form. Passwords follow the pattern Role@123.</div>
          </div>
        </form>
      </div>
    </div>
  );
}
