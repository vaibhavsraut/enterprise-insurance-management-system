import { Link } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';

export default function NotFoundPage() {
  const { user } = useAuth();
  const home = user ? (user.role === 'ADMIN' ? '/dashboard' : '/policies') : '/login';
  return (
    <div className="full-page-loader">
      <div className="card notice-card">
        <h2>Page not found</h2>
        <p>The page you asked for does not exist.</p>
        <Link className="btn btn-primary" to={home}>
          Go to home page
        </Link>
      </div>
    </div>
  );
}
