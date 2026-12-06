import { useEffect, useState } from 'react';
import { Link, NavLink } from 'react-router-dom';
import api from '../api.js';
import { useAuth } from '../AuthContext.jsx';
import { ROLE_HOME } from '../roles.js';

export function Logo() {
  return (
    <svg viewBox="0 0 46 46" aria-hidden="true">
      <rect width="46" height="46" rx="8" fill="#004bee" />
      <path d="M8 23 23 10l15 13" fill="none" stroke="#fff" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round" />
      <text x="23" y="35" textAnchor="middle" fontSize="15" fontWeight="700" fill="#fff" fontFamily="system-ui, sans-serif">HS</text>
    </svg>
  );
}

/** Unread count for the bell. Polls every 30 s (ponytail: push updates would need WebSocket/SSE). */
function useUnread(enabled) {
  const [count, setCount] = useState(0);
  useEffect(() => {
    if (!enabled) return undefined;
    const load = () => api.get('/api/notifications/unread-count').then((r) => setCount(r.data.notifications + r.data.messages)).catch(() => {});
    load();
    const t = setInterval(load, 30000);
    return () => clearInterval(t);
  }, [enabled]);
  return count;
}

/** The one top bar for every page, public or signed in. */
export default function Navbar() {
  const { user, logout } = useAuth();
  const unread = useUnread(Boolean(user));
  return (
    <header className="navbar">
      <Link to="/" className="brand" aria-label="HomeSeek home"><Logo /><span className="word">HomeSeek</span></Link>
      <nav className="navlinks" aria-label="Main">
        <NavLink to="/" end>Home</NavLink>
        <NavLink to="/listings">Listings</NavLink>
        {user ? (
          <>
            <NavLink to={ROLE_HOME[user.role]}>Dashboard</NavLink>
            <NavLink to="/notifications" className="bell" aria-label={`Notifications, ${unread} unread`}>
              Alerts{unread > 0 && <span className="count">{unread}</span>}
            </NavLink>
            <button className="linkbtn" onClick={logout}>Log out</button>
          </>
        ) : (
          <>
            <NavLink to="/login">Login</NavLink>
            <NavLink to="/register">Register</NavLink>
          </>
        )}
      </nav>
    </header>
  );
}
