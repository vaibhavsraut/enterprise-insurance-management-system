import { useState, type FormEvent } from 'react';
import { Link, Navigate, useNavigate } from 'react-router-dom';
import { toApiError } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { ErrorBanner } from '../components/ui';
import { todayIso } from '../utils/format';

type FieldErrors = Record<string, string>;

export default function RegisterPage() {
  const { user, register } = useAuth();
  const navigate = useNavigate();
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [phone, setPhone] = useState('');
  const [dateOfBirth, setDateOfBirth] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState<FieldErrors>({});
  const [submitting, setSubmitting] = useState(false);

  if (user) {
    return <Navigate to={user.role === 'ADMIN' ? '/dashboard' : '/policies'} replace />;
  }

  const validate = (): FieldErrors => {
    const errors: FieldErrors = {};
    if (!fullName.trim()) errors.fullName = 'Full name is required';
    if (!email.trim()) {
      errors.email = 'Email is required';
    } else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) {
      errors.email = 'Enter a valid email address';
    }
    if (phone.trim() && !/^[0-9+\- ]{7,20}$/.test(phone.trim())) {
      errors.phone = 'Phone must be 7 to 20 digits and may contain +, - or spaces';
    }
    if (dateOfBirth) {
      if (dateOfBirth >= todayIso()) {
        errors.dateOfBirth = 'Date of birth must be in the past';
      }
    } else {
      errors.dateOfBirth = 'Date of birth is required so we can calculate your premium';
    }
    if (!password) {
      errors.password = 'Password is required';
    } else if (password.length < 8) {
      errors.password = 'Password must be at least 8 characters long';
    } else if (!/[A-Za-z]/.test(password) || !/\d/.test(password)) {
      errors.password = 'Password must include at least one letter and one digit';
    }
    if (confirmPassword !== password) {
      errors.confirmPassword = 'Passwords do not match';
    }
    return errors;
  };

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault();
    setError('');
    const clientErrors = validate();
    setFieldErrors(clientErrors);
    if (Object.keys(clientErrors).length > 0) {
      setError('Please fix the highlighted fields.');
      return;
    }
    setSubmitting(true);
    try {
      await register({
        fullName: fullName.trim(),
        email: email.trim(),
        phone: phone.trim() || undefined,
        dateOfBirth: dateOfBirth || undefined,
        password,
      });
      navigate('/policies', { replace: true });
    } catch (err) {
      const apiError = toApiError(err);
      setError(apiError.message);
      setFieldErrors(apiError.fieldErrors);
    } finally {
      setSubmitting(false);
    }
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
        <h1>Protect what matters. Start with an account.</h1>
        <p>
          Browse plans, get an instant premium breakdown, buy a policy and manage your nominees, claims and payments in
          one customer portal.
        </p>
        <ul className="auth-points">
          <li>No paperwork to buy a policy</li>
          <li>See exactly how your premium is calculated</li>
          <li>Track every claim from submission to settlement</li>
          <li>Download-ready receipt reference for every payment</li>
        </ul>
      </div>

      <div className="auth-panel">
        <form className="auth-card" onSubmit={handleSubmit} noValidate>
          <h2>Create customer account</h2>
          <p className="muted">Staff accounts are created by an administrator.</p>

          {error && <ErrorBanner message={error} />}

          <label className="field">
            <span>Full name</span>
            <input
              data-testid="register-fullname"
              type="text"
              value={fullName}
              onChange={(e) => setFullName(e.target.value)}
              placeholder="Asha Rao"
            />
            {fieldErrors.fullName && <span className="field-error">{fieldErrors.fullName}</span>}
          </label>

          <div className="field-row">
            <label className="field">
              <span>Email</span>
              <input
                data-testid="register-email"
                type="email"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="asha@example.com"
              />
              {fieldErrors.email && <span className="field-error">{fieldErrors.email}</span>}
            </label>
            <label className="field">
              <span>Phone (optional)</span>
              <input
                data-testid="register-phone"
                type="tel"
                value={phone}
                onChange={(e) => setPhone(e.target.value)}
                placeholder="+91-9876543210"
              />
              {fieldErrors.phone && <span className="field-error">{fieldErrors.phone}</span>}
            </label>
          </div>

          <label className="field">
            <span>Date of birth</span>
            <input
              data-testid="register-dob"
              type="date"
              value={dateOfBirth}
              max={todayIso()}
              onChange={(e) => setDateOfBirth(e.target.value)}
            />
            {fieldErrors.dateOfBirth && <span className="field-error">{fieldErrors.dateOfBirth}</span>}
          </label>

          <div className="field-row">
            <label className="field">
              <span>Password</span>
              <input
                data-testid="register-password"
                type="password"
                autoComplete="new-password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="At least 8 characters"
              />
              {fieldErrors.password && <span className="field-error">{fieldErrors.password}</span>}
            </label>
            <label className="field">
              <span>Confirm password</span>
              <input
                data-testid="register-confirm"
                type="password"
                autoComplete="new-password"
                value={confirmPassword}
                onChange={(e) => setConfirmPassword(e.target.value)}
                placeholder="Repeat the password"
              />
              {fieldErrors.confirmPassword && <span className="field-error">{fieldErrors.confirmPassword}</span>}
            </label>
          </div>

          <button
            data-testid="register-submit"
            type="submit"
            className="btn btn-primary btn-block"
            disabled={submitting}
          >
            {submitting ? 'Creating account...' : 'Create account'}
          </button>

          <p className="auth-switch">
            Already have an account? <Link to="/login">Sign in</Link>
          </p>
        </form>
      </div>
    </div>
  );
}
