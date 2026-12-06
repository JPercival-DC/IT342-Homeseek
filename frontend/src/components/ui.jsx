import { Link } from 'react-router-dom';

export const peso = (n) => (n == null ? '-' : `₱${Number(n).toLocaleString('en-PH', { maximumFractionDigits: 0 })}`);
export const photoSrc = (url) => (url ? `${import.meta.env.VITE_API_URL || ''}${url}` : null);
export const ROOM_TYPES = { SINGLE: 'Single room', SHARED: 'Shared room', BEDSPACE: 'Bedspace' };

const TONE = { APPROVED: 'ok', PENDING: 'warn', REJECTED: 'bad', DECLINED: 'bad', CANCELLED: 'gray', ARCHIVED: 'gray', AVAILABLE: 'ok', RESERVED: 'warn', OCCUPIED: 'gray' };
export function StatusBadge({ status }) {
  return <span className={`badge ${TONE[status] || ''}`}>{status.charAt(0) + status.slice(1).toLowerCase()}</span>;
}

/** Large horizontal listing card (SRS FR-022). Used by search and by favorites. */
export function ListingCard({ listing, saved, onToggleSave }) {
  const cover = photoSrc(listing.coverUrl);
  return (
    <article className="listing">
      <div className="photo" style={cover ? { backgroundImage: `url(${cover})` } : undefined} role="img" aria-label={cover ? `Photo of ${listing.title}` : 'No photo yet'}>
        {!cover && 'No photo yet'}
      </div>
      <div className="info">
        <h3>{listing.title}</h3>
        <span className="muted">📍 {listing.address}, {listing.barangay}, Cebu City</span>
        <span className="price">{peso(listing.lowestRate)}<small className="muted">/month</small></span>
        <div className="tags">
          <span className={`badge ${listing.available && listing.status === 'APPROVED' ? 'ok' : 'gray'}`}>{listing.status !== 'APPROVED' ? 'Unavailable' : listing.available ? 'Available' : 'Full'}</span>
          <span className="badge">{listing.rooms.length} room{listing.rooms.length === 1 ? '' : 's'}</span>
          {listing.amenities.slice(0, 3).map((a) => <span key={a.id} className="badge gray">{a.name}</span>)}
        </div>
        <p className="muted">{listing.description.length > 140 ? `${listing.description.slice(0, 140)}…` : listing.description}</p>
        <div className="actions">
          {onToggleSave && (
            <button className="btn secondary small" onClick={() => onToggleSave(listing.id)} aria-pressed={saved}>{saved ? '♥ Saved' : '♡ Save'}</button>
          )}
          {listing.status === 'APPROVED'
            ? <Link className="btn small" to={`/listings/${listing.id}`}>View Details →</Link>
            : <span className="badge bad">No longer available</span>}
        </div>
      </div>
    </article>
  );
}
