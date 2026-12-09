import { useCallback, useEffect, useState } from 'react';
import api, { readError } from '../api.js';
import { useAuth } from '../AuthContext.jsx';
import Shell from '../components/Shell.jsx';

/** User management: search by email, deactivate or reactivate accounts. */
export default function AdminUsers() {
  const { user: me } = useAuth();
  const [q, setQ] = useState('');
  const [items, setItems] = useState(null);
  const [error, setError] = useState('');

  const load = useCallback((text) => api.get('/api/admin/users', { params: { q: text } }).then((r) => setItems(r.data)).catch((e) => setError(readError(e).message)), []);
  useEffect(() => { load(''); }, [load]);

  async function toggle(u) {
    if (u.active && !window.confirm(`Deactivate ${u.email}? They will not be able to log in.`)) return;
    setError('');
    try {
      const r = await api.patch(`/api/admin/users/${u.id}/active`, { active: !u.active });
      setItems(items.map((x) => (x.id === u.id ? r.data : x)));
    } catch (e) { setError(readError(e).message); }
  }

  return (
    <Shell>
      <h1>Users</h1>
      <form className="row left" onSubmit={(e) => { e.preventDefault(); load(q); }} style={{ marginBottom: '1rem' }} role="search">
        <input style={{ maxWidth: 320 }} value={q} onChange={(e) => setQ(e.target.value)} placeholder="Search by email" aria-label="Search users by email" />
        <button className="btn" type="submit">Search</button>
      </form>
      {error && <p className="banner error" role="alert">{error}</p>}
      {!items && !error && <p className="muted">Loading...</p>}
      {items && (
        <div style={{ overflowX: 'auto' }}>
          <table>
            <thead><tr><th>Name</th><th>Email</th><th>Phone</th><th>Role</th><th>Status</th><th /></tr></thead>
            <tbody>
              {items.map((u) => (
                <tr key={u.id}>
                  <td>{u.fullName}</td><td>{u.email}</td><td>{u.phone}</td><td>{u.role}</td>
                  <td><span className={`badge ${u.active ? 'ok' : 'bad'}`}>{u.active ? 'Active' : 'Deactivated'}</span></td>
                  <td>{u.id !== me.id && <button className={`btn small ${u.active ? 'danger' : ''}`} onClick={() => toggle(u)}>{u.active ? 'Deactivate' : 'Reactivate'}</button>}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </Shell>
  );
}
