import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import api, { readError } from '../api.js';
import Shell from '../components/Shell.jsx';
import { peso, StatusBadge } from '../components/ui.jsx';

/** The owner's listings with their review status (FR-016). Removing a listing archives it (FR-015). */
export default function MyListings() {
  const [items, setItems] = useState(null);
  const [error, setError] = useState('');
  const load = useCallback(() => api.get('/api/owner/listings').then((r) => setItems(r.data)).catch((e) => setError(readError(e).message)), []);
  useEffect(() => { load(); }, [load]);

  async function archive(l) {
    if (!window.confirm(`Archive "${l.title}"? It will no longer be visible to tenants.`)) return;
    try { await api.delete(`/api/owner/listings/${l.id}`); load(); } catch (e) { setError(readError(e).message); }
  }

  return (
    <Shell>
      <div className="row left" style={{ justifyContent: 'space-between' }}>
        <h1>My Listings</h1>
        <Link className="btn" to="/owner/listings/new">+ List a property</Link>
      </div>
      {error && <p className="banner error" role="alert">{error}</p>}
      {!items && !error && <p className="muted">Loading...</p>}
      {items?.length === 0 && <p className="muted">You have no listings yet. Add your first property.</p>}
      {items?.map((l) => (
        <article className="card" style={{ margin: '0 0 1rem' }} key={l.id}>
          <div className="row left" style={{ justifyContent: 'space-between' }}>
            <h3>{l.title}</h3><StatusBadge status={l.status} />
          </div>
          <p className="muted">📍 {l.address}, {l.barangay} · from {peso(l.lowestRate)}/month · {l.rooms.length} room(s) · {l.photos.length} photo(s)</p>
          {l.status === 'REJECTED' && <p className="error banner">Rejected: {l.rejectionReason}. Edit the listing to send it for review again.</p>}
          {l.status === 'PENDING' && <p className="muted">Waiting for admin verification.</p>}
          <div className="row left">
            {l.status !== 'ARCHIVED' && <Link className="btn small" to={`/owner/listings/${l.id}/edit`}>Edit</Link>}
            {l.status === 'APPROVED' && <Link className="btn secondary small" to={`/listings/${l.id}`}>View public page</Link>}
            {l.status !== 'ARCHIVED' && <button className="btn danger small" onClick={() => archive(l)}>Archive</button>}
          </div>
        </article>
      ))}
    </Shell>
  );
}
