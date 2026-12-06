import { useCallback, useEffect, useState } from 'react';
import api, { readError } from '../api.js';
import Shell from '../components/Shell.jsx';
import { peso, photoSrc, StatusBadge } from '../components/ui.jsx';

/** Verification queue (FR-045 to FR-048): review pending listings, approve, or reject with a reason. */
export default function AdminListings() {
  const [status, setStatus] = useState('PENDING');
  const [items, setItems] = useState(null);
  const [error, setError] = useState('');
  const [rejecting, setRejecting] = useState(null);
  const [reason, setReason] = useState('');

  const load = useCallback(() => api.get('/api/admin/listings', { params: { status } }).then((r) => setItems(r.data)).catch((e) => setError(readError(e).message)), [status]);
  useEffect(() => { setItems(null); load(); }, [load]);

  async function act(id, action, body) {
    setError('');
    try { await api.patch(`/api/admin/listings/${id}/${action}`, body); setRejecting(null); setReason(''); } catch (e) { setError(readError(e).message); }
    load();
  }

  return (
    <Shell>
      <h1>Verification Queue</h1>
      <div className="row left" style={{ marginBottom: '1rem' }}>
        {['PENDING', 'APPROVED', 'REJECTED'].map((s) => (
          <button key={s} className={`btn small ${status === s ? '' : 'secondary'}`} onClick={() => setStatus(s)}>{s.charAt(0) + s.slice(1).toLowerCase()}</button>
        ))}
      </div>
      {error && <p className="banner error" role="alert">{error}</p>}
      {!items && !error && <p className="muted">Loading...</p>}
      {items?.length === 0 && <p className="muted">No {status.toLowerCase()} listings.</p>}
      {items?.map((l) => (
        <article className="card" style={{ margin: '0 0 1rem' }} key={l.id}>
          <div className="row left" style={{ justifyContent: 'space-between' }}>
            <h3>{l.title}</h3><StatusBadge status={l.status} />
          </div>
          <p className="muted">📍 {l.address}, {l.barangay} · Owner: {l.ownerName} · from {peso(l.lowestRate)}/month · {l.rooms.length} room(s)</p>
          <p style={{ whiteSpace: 'pre-line' }}>{l.description}</p>
          {l.latitude != null && l.longitude != null ? <p><a href={`https://www.openstreetmap.org/?mlat=${l.latitude}&mlon=${l.longitude}#map=17/${l.latitude}/${l.longitude}`} target="_blank" rel="noreferrer">View map location</a></p> : <p className="muted">No map location.</p>}
          {l.photos.length > 0 ? <div className="gallery">{l.photos.map((p) => <img key={p.id} src={photoSrc(p.url)} alt="" />)}</div> : <p className="muted">No photos uploaded.</p>}
          {l.rejectionReason && <p className="error">Rejected: {l.rejectionReason}</p>}
          {l.status === 'PENDING' && (rejecting === l.id ? (
            <form onSubmit={(e) => { e.preventDefault(); act(l.id, 'reject', { reason }); }}>
              <label className="lbl" htmlFor={`r${l.id}`}>Reason for rejection (at least 10 characters, shown to the owner)</label>
              <textarea id={`r${l.id}`} required maxLength={1000} value={reason} onChange={(e) => setReason(e.target.value)} />
              <div className="row left"><button className="btn danger" disabled={reason.trim().length < 10} type="submit">Confirm reject</button><button type="button" className="btn secondary" onClick={() => setRejecting(null)}>Cancel</button></div>
            </form>
          ) : (
            <div className="row left" style={{ marginTop: '.75rem' }}>
              <button className="btn" onClick={() => act(l.id, 'approve')}>Approve</button>
              <button className="btn danger" onClick={() => { setRejecting(l.id); setReason(''); }}>Reject</button>
            </div>
          ))}
        </article>
      ))}
    </Shell>
  );
}
