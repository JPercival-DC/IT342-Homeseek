import { useCallback, useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import api, { readError } from '../api.js';
import { useAuth } from '../AuthContext.jsx';
import { ListingCard, ROOM_TYPES } from '../components/ui.jsx';

const EMPTY = { q: '', barangay: '', minPrice: '', maxPrice: '', roomType: '', availableOnly: false, sort: '', amenities: [] };

/** Public search and filter (FR-019 to FR-023). Tenants also get the save button (FR-043). */
export default function Listings() {
  const { user } = useAuth();
  const [params] = useSearchParams();
  const start = { ...EMPTY, q: params.get('q') || '' };
  const [form, setForm] = useState(start);
  const [applied, setApplied] = useState(start);
  const [page, setPage] = useState(0);
  const [data, setData] = useState(null);
  const [amenities, setAmenities] = useState([]);
  const [saved, setSaved] = useState(new Set());
  const [more, setMore] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => { api.get('/api/amenities').then((r) => setAmenities(r.data)).catch(() => {}); }, []);
  useEffect(() => {
    if (user?.role !== 'TENANT') return;
    api.get('/api/tenant/favorites').then((r) => setSaved(new Set(r.data.map((l) => l.id)))).catch(() => {});
  }, [user]);

  const load = useCallback(() => {
    const params = { page, size: 12 };
    Object.entries(applied).forEach(([k, v]) => { if (v !== '' && v !== false && !(Array.isArray(v) && !v.length)) params[k] = v; });
    api.get('/api/listings', { params, paramsSerializer: { indexes: null } })
      .then((r) => { setData(r.data); setError(''); })
      .catch((err) => setError(readError(err).message));
  }, [applied, page]);
  useEffect(load, [load]);

  const set = (e) => setForm({ ...form, [e.target.name]: e.target.type === 'checkbox' ? e.target.checked : e.target.value });
  const toggleAmenity = (id) => setForm({ ...form, amenities: form.amenities.includes(id) ? form.amenities.filter((x) => x !== id) : [...form.amenities, id] });
  const submit = (e) => { e.preventDefault(); setPage(0); setApplied(form); };
  const reset = () => { setForm(EMPTY); setApplied(EMPTY); setPage(0); };

  async function toggleSave(id) {
    const next = new Set(saved);
    try {
      if (saved.has(id)) { await api.delete(`/api/tenant/favorites/${id}`); next.delete(id); }
      else { await api.put(`/api/tenant/favorites/${id}`); next.add(id); }
      setSaved(next);
    } catch (err) { setError(readError(err).message); }
  }

  return (
    <div className="container">
      <form className="searchbar" onSubmit={submit} role="search">
        <input type="search" name="q" value={form.q} onChange={set} placeholder="Search by property name or address..." aria-label="Search listings" />
        <button className="btn" type="submit">Search</button>
        <button className="btn secondary" type="button" onClick={reset}>Reset</button>
        <button className="btn secondary" type="button" onClick={() => setMore(!more)} aria-expanded={more}>{more ? '▲ Fewer Filters' : '▼ More Filters'}</button>
        {more && (
          <>
            <div className="filters">
              <input name="barangay" value={form.barangay} onChange={set} placeholder="Barangay (e.g. Lahug)" aria-label="Barangay" />
              <input name="minPrice" type="number" min="0" value={form.minPrice} onChange={set} placeholder="Min price" aria-label="Minimum price" />
              <input name="maxPrice" type="number" min="0" value={form.maxPrice} onChange={set} placeholder="Max price" aria-label="Maximum price" />
              <select name="roomType" value={form.roomType} onChange={set} aria-label="Room type">
                <option value="">Any room type</option>
                {Object.entries(ROOM_TYPES).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
              </select>
              <select name="sort" value={form.sort} onChange={set} aria-label="Sort by">
                <option value="">Newest first</option><option value="price_asc">Price: low to high</option><option value="price_desc">Price: high to low</option>
              </select>
              <label><input type="checkbox" name="availableOnly" checked={form.availableOnly} onChange={set} /> Available only</label>
            </div>
            <div className="chips" role="group" aria-label="Amenities">
              {amenities.map((a) => (
                <label key={a.id}><input type="checkbox" checked={form.amenities.includes(a.id)} onChange={() => toggleAmenity(a.id)} /> {a.name}</label>
              ))}
            </div>
          </>
        )}
      </form>
      <div className="row left" style={{ justifyContent: 'space-between' }}>
        <h1>Property Listings</h1>
        {data && <span className="muted" role="status">{data.totalElements} {data.totalElements === 1 ? 'property' : 'properties'} found</span>}
      </div>
      {error && <p className="error banner" role="alert">{error}</p>}
      {!data && !error && <p className="muted">Loading...</p>}
      {data && data.content.length === 0 && <p className="card center muted">No listings match your search. Try removing some filters.</p>}
      {data?.content.map((l) => (
        <ListingCard key={l.id} listing={l} saved={saved.has(l.id)} onToggleSave={user?.role === 'TENANT' ? toggleSave : undefined} />
      ))}
      {data && data.totalPages > 1 && (
        <div className="pager">
          <button className="btn secondary small" disabled={page === 0} onClick={() => setPage(page - 1)}>← Previous</button>
          <span>Page {page + 1} of {data.totalPages}</span>
          <button className="btn secondary small" disabled={page + 1 >= data.totalPages} onClick={() => setPage(page + 1)}>Next →</button>
        </div>
      )}
    </div>
  );
}
