import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import api, { readError } from '../api.js';
import Shell from '../components/Shell.jsx';
import { ListingCard } from '../components/ui.jsx';

export default function Favorites() {
  const [items, setItems] = useState(null);
  const [error, setError] = useState('');
  useEffect(() => { api.get('/api/tenant/favorites').then((r) => setItems(r.data)).catch((e) => setError(readError(e).message)); }, []);

  async function remove(id) {
    try { await api.delete(`/api/tenant/favorites/${id}`); setItems(items.filter((l) => l.id !== id)); }
    catch (e) { setError(readError(e).message); }
  }

  return (
    <Shell>
      <h1>Saved Listings</h1>
      {error && <p className="banner error" role="alert">{error}</p>}
      {!items && !error && <p className="muted">Loading...</p>}
      {items?.length === 0 && <p className="muted">Nothing saved yet. <Link to="/listings">Browse listings</Link> and press Save.</p>}
      {items?.map((l) => <ListingCard key={l.id} listing={l} saved onToggleSave={remove} />)}
    </Shell>
  );
}
