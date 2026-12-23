import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';
import type { Role } from '../api/types';

interface NavItem {
  to: string;
  label: string;
  roles: Role[];
}

const NAV_ITEMS: NavItem[] = [
  { to: '/dashboard', label: 'Dashboard', roles: ['ADMIN'] },
  { to: '/reports', label: 'Reports', roles: ['ADMIN'] },
  { to: '/plans', label: 'Plans', roles: ['ADMIN', 'AGENT', 'CUSTOMER'] },
  { to: '/policies', label: 'Policies', roles: ['ADMIN', 'AGENT', 'CUSTOMER'] },
  { to: '/claims', label: 'Claims', roles: ['ADMIN', 'AGENT', 'CUSTOMER'] },
  { to: '/payments', label: 'Payments', roles: ['ADMIN', 'AGENT', 'CUSTOMER'] },
  { to: '/audit-logs', label: 'Audit Logs', roles: ['ADMIN'] },
];

export default function Layout() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();

  if (!user) {
    return null;
  }

  const handleLogout = () => {
    logout();
    navigate('/login', { replace: true });
  };

  const items = NAV_ITEMS.filter((item) => item.roles.includes(user.role));

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <div className="brand">
          <span className="brand-mark" aria-hidden="true">
            IM
          </span>
          <div>
            <div className="brand-name">Insurance MS</div>
            <div className="brand-sub">Enterprise Insurance</div>
          </div>
        </div>

        <nav className="nav" aria-label="Main navigation">
          {items.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              className={({ isActive }) => `nav-link${isActive ? ' active' : ''}`}
            >
              {item.label}
            </NavLink>
          ))}
        </nav>

        <div className="sidebar-footer">
          <div className="user-chip">
            <div className="user-avatar" aria-hidden="true">
              {user.fullName.charAt(0).toUpperCase()}
            </div>
            <div className="user-meta">
              <div className="user-name" data-testid="current-user-name">
                {user.fullName}
              </div>
              <div className="user-role">{user.role}</div>
            </div>
          </div>
          <button type="button" className="btn btn-ghost btn-block" onClick={handleLogout}>
            Sign out
          </button>
        </div>
      </aside>

      <main className="main">
        <Outlet />
      </main>
    </div>
  );
}
