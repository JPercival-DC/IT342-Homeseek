import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../AuthContext.jsx';
import { ROLE_HOME } from '../roles.js';

export default function Home() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const [q, setQ] = useState('');
  return (
    <>
      <section className="hero">
        <h1>Seek your Perfect Home</h1>
        <p>Verified boarding houses and rooms in Cebu City, in one place.</p>
        <form className="searchbar" style={{ width: 'min(640px, 100%)' }} role="search"
          onSubmit={(e) => { e.preventDefault(); navigate(`/listings${q.trim() ? `?q=${encodeURIComponent(q.trim())}` : ''}`); }}>
          <input type="search" value={q} onChange={(e) => setQ(e.target.value)} placeholder="Search by property name or address..." aria-label="Search listings" />
          <button className="btn" type="submit">Search</button>
        </form>
        {user ? <Link className="btn secondary" to={ROLE_HOME[user.role]}>Go to my dashboard</Link> : (
          <div className="row"><Link className="btn" to="/register">Create account</Link><Link className="btn secondary" to="/login">Log in</Link></div>
        )}
      </section>
    </>
  );
}
