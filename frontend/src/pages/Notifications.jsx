import { useEffect, useState } from 'react';
import api, { readError } from '../api.js';
import Shell from '../components/Shell.jsx';

export default function Notifications() {
  const [items, setItems] = useState(null);
  const [error, setError] = useState('');
  const load = () => api.get('/api/notifications').then((r) => setItems(r.data)).catch((e) => setError(readError(e).message));
  useEffect(() => { load(); }, []);

  async function markAll() {
    try { await api.patch('/api/notifications/read-all'); load(); } catch (e) { setError(readError(e).message); }
  }
  async function markOne(id) {
    try { await api.patch(`/api/notifications/${id}/read`); load(); } catch (e) { setError(readError(e).message); }
  }

  return (
    <Shell>
      <h1>Notifications</h1>
      {error && <p className="banner error" role="alert">{error}</p>}
      {!items && !error && <p className="muted">Loading...</p>}
      {items?.length === 0 && <p className="muted">You have no notifications.</p>}
      {items?.some((n) => !n.read) && <button className="btn secondary small" onClick={markAll} style={{ marginBottom: '.75rem' }}>Mark all as read</button>}
      {items?.map((n) => (
        <div key={n.id} className="room" style={n.read ? undefined : { borderColor: 'var(--blue)' }}>
          <div>
            <span className="badge">{n.type.replace(/_/g, ' ').toLowerCase()}</span> {n.content}<br />
            <small className="muted">{new Date(n.createdAt).toLocaleString()}{n.emailStatus === 'FAILED' ? ' · email not delivered' : n.emailStatus === 'SENT' ? ' · emailed' : ''}</small>
          </div>
          {!n.read && <button className="btn secondary small" onClick={() => markOne(n.id)}>Mark read</button>}
        </div>
      ))}
    </Shell>
  );
}
