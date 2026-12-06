import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import api, { readError } from '../api.js';
import { ROLE_LABEL, ROLE_NAV } from '../roles.js';
import Shell from '../components/Shell.jsx';

const STAT_LABELS = { totalUsers: 'Total users', tenants: 'Tenants', owners: 'Owners', admins: 'Admins', activeUsers: 'Active users',
  pendingListings: 'Pending listings', approvedListings: 'Approved listings', myListings: 'My listings', pendingBookings: 'Pending requests',
  favorites: 'Saved listings', approvedBookings: 'Approved bookings' };

/** One dashboard component for all roles: navigation comes from ROLE_NAV, data from /api/{role}/dashboard. */
export default function Dashboard({ role }) {
  const [data, setData] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    api.get(`/api/${role.toLowerCase()}/dashboard`)
      .then((res) => setData(res.data))
      .catch((err) => setError(readError(err).message));
  }, [role]);

  return (
    <Shell>
      <h1>{ROLE_LABEL[role]} Dashboard</h1>
      {error && <p className="error banner" role="alert">{error}</p>}
      {!data && !error && <p className="muted">Loading...</p>}
      {data && (
        <>
          <p>{data.welcome}</p>
          {data.stats && (
            <section aria-label="Summary">
              <div className="stats">
                {Object.entries(data.stats).map(([key, value]) => (
                  <div className="stat" key={key}><span className="value">{value}</span><span className="muted">{STAT_LABELS[key] || key}</span></div>
                ))}
              </div>
            </section>
          )}
          <h2>Quick links</h2>
          <ul className="modules">
            {ROLE_NAV[role].filter((n) => n.to !== `/${role.toLowerCase()}`).map((n) => <li key={n.to}><Link to={n.to}>{n.label}</Link></li>)}
          </ul>
        </>
      )}
    </Shell>
  );
}
