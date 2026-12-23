import type { ReactNode } from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';
import type { Role } from '../api/types';
import { FullPageLoader } from './ui';

interface ProtectedRouteProps {
  children: ReactNode;
  roles?: Role[];
}

/** Redirects anonymous users to /login and users without the required role to their home page. */
export default function ProtectedRoute({ children, roles }: ProtectedRouteProps) {
  const { user, loading } = useAuth();
  const location = useLocation();

  if (loading) {
    return <FullPageLoader label="Checking your session..." />;
  }
  if (!user) {
    return <Navigate to="/login" replace state={{ from: location.pathname }} />;
  }
  if (roles && roles.length > 0 && !roles.includes(user.role)) {
    return (
      <div className="page">
        <div className="card notice-card" role="alert">
          <h2>Access denied</h2>
          <p>
            Your role ({user.role}) is not allowed to open this page. Use the navigation to go to a page that is
            available to you.
          </p>
          <a className="btn btn-primary" href={user.role === 'ADMIN' ? '/dashboard' : '/policies'}>
            Go to my home page
          </a>
        </div>
      </div>
    );
  }
  return <>{children}</>;
}
