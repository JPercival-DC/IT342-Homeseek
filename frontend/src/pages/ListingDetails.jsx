import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import api, { readError } from '../api.js';
import { useAuth } from '../AuthContext.jsx';
import { peso, photoSrc, ROOM_TYPES } from '../components/ui.jsx';

/** Public listing details (FR-024). Tenants can request a room (FR-037) and message the owner (FR-033). */
export default function ListingDetails() {
  const { id } = useParams();
  const { user } = useAuth();
  const [l, setL] = useState(null);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [book, setBook] = useState(null);       // room being requested
  const [form, setForm] = useState({ moveInDate: '', message: '' });
  const [msg, setMsg] = useState('');
  const today = new Date().toISOString().slice(0, 10);
  const maxDate = new Date(Date.now() + 365 * 864e5).toISOString().slice(0, 10);

  useEffect(() => {
    api.get(`/api/listings/${id}`).then((r) => setL(r.data)).catch((err) => setError(err.response?.status === 404 ? 'This listing is not available.' : readError(err).message));
  }, [id]);

  async function requestRoom(e) {
    e.preventDefault();
    setError(''); setNotice('');
    try {
      await api.post('/api/tenant/bookings', { roomId: book.id, moveInDate: form.moveInDate, message: form.message });
      setNotice('Request sent. The owner will be notified and you can follow it under My Bookings.');
      setBook(null); setForm({ moveInDate: '', message: '' });
    } catch (err) { setError(readError(err).message); }
  }

  async function sendMessage(e) {
    e.preventDefault();
    setError(''); setNotice('');
    try {
      await api.post('/api/messages', { listingId: l.id, content: msg });
      setNotice('Message sent. Continue the conversation under Messages.');
      setMsg('');
    } catch (err) { setError(readError(err).message); }
  }

  if (error && !l) return <div className="container"><p className="banner error" role="alert">{error}</p><Link to="/listings">← Back to listings</Link></div>;
  if (!l) return <div className="container"><p className="muted">Loading...</p></div>;
  const hasPin = l.latitude != null && l.longitude != null;
  const d = 0.004;
  const osm = hasPin && `https://www.openstreetmap.org/export/embed.html?bbox=${l.longitude - d}%2C${l.latitude - d}%2C${+l.longitude + d}%2C${+l.latitude + d}&layer=mapnik&marker=${l.latitude}%2C${l.longitude}`;

  return (
    <div className="container">
      <Link to="/listings">← Back to listings</Link>
      <h1 style={{ marginTop: '.5rem' }}>{l.title}</h1>
      <p className="muted">📍 {l.address}, {l.barangay}, Cebu City · Listed by {l.ownerName}</p>
      {error && <p className="banner error" role="alert">{error}</p>}
      {notice && <p className="notice" role="status">{notice}</p>}
      <div className="two">
        <div>
          {l.photos.length > 0 ? (
            <>
              <img className="hero-photo" src={photoSrc(l.coverUrl)} alt={`Main photo of ${l.title}`} />
              {l.photos.length > 1 && <div className="gallery" style={{ marginTop: '.6rem' }}>{l.photos.map((p) => <img key={p.id} src={photoSrc(p.url)} alt="" />)}</div>}
            </>
          ) : <div className="card center muted">No photos yet</div>}
          <h2>About this place</h2>
          <p style={{ whiteSpace: 'pre-line' }}>{l.description}</p>
          {l.houseRules && <><h2>House rules</h2><p style={{ whiteSpace: 'pre-line' }}>{l.houseRules}</p></>}
          <h2>Amenities</h2>
          <div className="tags">{l.amenities.length ? l.amenities.map((a) => <span key={a.id} className="badge">{a.name}</span>) : <span className="muted">None listed</span>}</div>
          {hasPin && <><h2>Location</h2><iframe className="map" title={`Map of ${l.title}`} src={osm} loading="lazy" /></>}
        </div>
        <aside>
          <div className="card" style={{ margin: 0 }}>
            <span className="price">{peso(l.lowestRate)}<small className="muted"> /month from</small></span>
            <h2>Rooms</h2>
            {l.rooms.map((r) => (
              <div className="room" key={r.id}>
                <div>
                  <strong>{r.roomName}</strong> · {ROOM_TYPES[r.roomType]}<br />
                  <span className="muted">{peso(r.monthlyRate)}/month · {r.open ? `${r.slotsAvailable} of ${r.capacity} slot${r.slotsAvailable === 1 ? '' : 's'} free` : 'Full'}</span><br />
                  {r.statusUpdatedAt && <small className="muted">Availability updated {new Date(r.statusUpdatedAt).toLocaleString()}</small>}
                </div>
                {user?.role === 'TENANT' && <button className="btn small" disabled={!r.open} onClick={() => { setBook(r); setNotice(''); }}>Request</button>}
              </div>
            ))}
            {!user && <p className="muted"><Link to="/login">Log in</Link> as a tenant to request a room or message the owner.</p>}
            {user && user.role !== 'TENANT' && <p className="muted">Only tenant accounts can request rooms.</p>}
            {book && (
              <form onSubmit={requestRoom} aria-label="Booking request">
                <h3>Request {book.roomName}</h3>
                <label className="lbl" htmlFor="move">Move-in date</label>
                <input id="move" type="date" required min={today} max={maxDate} value={form.moveInDate} onChange={(e) => setForm({ ...form, moveInDate: e.target.value })} />
                <label className="lbl" htmlFor="bmsg" style={{ marginTop: '.6rem', display: 'block' }}>Message (optional)</label>
                <textarea id="bmsg" maxLength={500} value={form.message} onChange={(e) => setForm({ ...form, message: e.target.value })} />
                <div className="row left"><button className="btn" type="submit">Send request</button><button type="button" className="btn secondary" onClick={() => setBook(null)}>Cancel</button></div>
              </form>
            )}
          </div>
          {user?.role === 'TENANT' && (
            <form className="card" style={{ margin: '1rem 0 0' }} onSubmit={sendMessage} aria-label="Message the owner">
              <h3>Message the owner</h3>
              <textarea required maxLength={1000} value={msg} onChange={(e) => setMsg(e.target.value)} placeholder="Ask about availability, rules..." aria-label="Message" />
              <button className="btn" type="submit" disabled={!msg.trim()}>Send message</button>
            </form>
          )}
        </aside>
      </div>
    </div>
  );
}
