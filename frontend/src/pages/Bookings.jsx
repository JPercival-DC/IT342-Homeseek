import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import api, { readError } from '../api.js';
import Shell from '../components/Shell.jsx';
import { peso, StatusBadge } from '../components/ui.jsx';

/** Booking requests: tenants see and cancel their own (FR-042); owners approve or decline (FR-039, FR-040). */
export default function Bookings({ role }) {
  const owner = role === 'OWNER';
  const base = owner ? '/api/owner/bookings' : '/api/tenant/bookings';
  const [items, setItems] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(null);

  const load = useCallback(() => api.get(base).then((r) => setItems(r.data)).catch((e) => setError(readError(e).message)), [base]);
  useEffect(() => { load(); }, [load]);

  async function act(id, action) {
    if ((action === 'decline' || action === 'cancel') && !window.confirm(`Are you sure you want to ${action} this request?`)) return;
    setBusy(id); setError('');
    try { await api.patch(`${base}/${id}/${action}`); } catch (e) { setError(readError(e).message); }
    setBusy(null);
    load();                                 // reload either way so a stale row (already handled, room full) shows its real state
  }

  return (
    <Shell>
      <h1>{owner ? 'Booking Requests' : 'My Bookings'}</h1>
      {error && <p className="banner error" role="alert">{error}</p>}
      {!items && !error && <p className="muted">Loading...</p>}
      {items?.length === 0 && <p className="muted">{owner ? 'No booking requests yet.' : <>You have not requested a room yet. <Link to="/listings">Browse listings</Link>.</>}</p>}
      {items?.length > 0 && (
        <div style={{ overflowX: 'auto' }}>
          <table>
            <thead><tr><th>Property / room</th>{owner && <th>Tenant</th>}<th>Move-in</th><th>Rate</th><th>Status</th><th>Action</th></tr></thead>
            <tbody>
              {items.map((b) => (
                <tr key={b.id}>
                  <td><Link to={`/listings/${b.listingId}`}>{b.listingTitle}</Link><br /><span className="muted">{b.roomName}</span>{b.message && <><br /><em className="muted">“{b.message}”</em></>}</td>
                  {owner && <td>{b.tenantName}<br /><span className="muted">{b.tenantEmail}<br />{b.tenantPhone}</span></td>}
                  <td>{b.moveInDate}</td>
                  <td>{peso(b.monthlyRate)}</td>
                  <td><StatusBadge status={b.status} /></td>
                  <td>
                    {b.status === 'PENDING' && owner && (
                      <div className="row left">
                        <button className="btn small" disabled={busy === b.id} onClick={() => act(b.id, 'approve')}>Approve</button>
                        <button className="btn danger small" disabled={busy === b.id} onClick={() => act(b.id, 'decline')}>Decline</button>
                      </div>
                    )}
                    {b.status === 'PENDING' && !owner && <button className="btn danger small" disabled={busy === b.id} onClick={() => act(b.id, 'cancel')}>Cancel</button>}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </Shell>
  );
}
