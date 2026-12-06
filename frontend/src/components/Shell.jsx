import { Link, NavLink } from 'react-router-dom';
import { useAuth } from '../AuthContext.jsx';
import { ROLE_LABEL, ROLE_NAV } from '../roles.js';
import Navbar from './Navbar.jsx';

/** Navbar, role badge bar and role-based side navigation shared by every signed-in page. */
export default function Shell({ children }) {
  const { user } = useAuth();
  const role = user.role;
  return (
    <div className="shell">
      <Navbar />
      <div className="subbar">
        <span><Link to="/profile">{user.fullName}</Link> · <span className="badge">{ROLE_LABEL[role]}</span></span>
      </div>
      <div className="body">
        <nav className="side" aria-label={`${ROLE_LABEL[role]} navigation`}>
          <ul>
            {ROLE_NAV[role].map((item) => (
              <li key={item.label}><NavLink to={item.to} end>{item.label}</NavLink></li>
            ))}
          </ul>
        </nav>
        <main>{children}</main>
      </div>
    </div>
  );
}
