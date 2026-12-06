import { useCallback, useEffect, useState } from 'react';
import api, { readError } from '../api.js';
import { useAuth } from '../AuthContext.jsx';
import Shell from '../components/Shell.jsx';

/** Conversations per listing and person (FR-033 to FR-036). Reloads every 15 s while open. */
export default function Messages() {
  const { user } = useAuth();
  const [convos, setConvos] = useState(null);
  const [sel, setSel] = useState(null);
  const [thread, setThread] = useState([]);
  const [text, setText] = useState('');
  const [error, setError] = useState('');

  const loadConvos = useCallback(() => api.get('/api/messages').then((r) => setConvos(r.data)).catch((e) => setError(readError(e).message)), []);
  const loadThread = useCallback((c) => api.get(`/api/messages/${c.listingId}/${c.otherId}`).then((r) => setThread(r.data)).catch((e) => setError(readError(e).message)), []);

  useEffect(() => {                       // FR-036: refresh the inbox every 15 s
    loadConvos();
    const t = setInterval(loadConvos, 15000);
    return () => clearInterval(t);
  }, [loadConvos]);
  useEffect(() => {
    if (!sel) return undefined;
    loadThread(sel).then(loadConvos);
    const t = setInterval(() => loadThread(sel), 15000);
    return () => clearInterval(t);
  }, [sel, loadThread, loadConvos]);

  async function send(e) {
    e.preventDefault();
    setError('');
    try {
      await api.post('/api/messages', { listingId: sel.listingId, receiverId: sel.otherId, content: text });
      setText('');
      await loadThread(sel);
    } catch (err) { setError(readError(err).message); }
  }

  return (
    <Shell>
      <h1>Messages</h1>
      {error && <p className="banner error" role="alert">{error}</p>}
      {!convos && !error && <p className="muted">Loading...</p>}
      {convos?.length === 0 && <p className="muted">No conversations yet. {user.role === 'TENANT' ? 'Open a listing and use “Message the owner”.' : 'Tenants can message you from your listing pages.'}</p>}
      <div className="two" style={{ gridTemplateColumns: '1fr 2fr' }}>
        <div>
          {convos?.map((c) => (
            <button key={`${c.listingId}:${c.otherId}`} className={`convo ${sel && sel.listingId === c.listingId && sel.otherId === c.otherId ? 'sel' : ''}`} onClick={() => setSel(c)}>
              <strong>{c.otherName}</strong> {c.unread > 0 && <span className="badge bad">{c.unread} new</span>}<br />
              <small className="muted">{c.listingTitle}</small><br />
              <small>{c.lastMessage.length > 50 ? `${c.lastMessage.slice(0, 50)}…` : c.lastMessage}</small>
            </button>
          ))}
        </div>
        {sel && (
          <div>
            <h2 style={{ marginTop: 0 }}>{sel.otherName} · {sel.listingTitle}</h2>
            <div className="thread" aria-live="polite">
              {thread.map((m) => (
                <div key={m.id} className={`bubble ${m.senderId === user.id ? 'mine' : ''}`}>{m.content}<small>{new Date(m.sentAt).toLocaleString()}</small></div>
              ))}
            </div>
            <form onSubmit={send}>
              <textarea required maxLength={1000} value={text} onChange={(e) => setText(e.target.value)} aria-label="Your message" placeholder="Write a message..." />
              <button className="btn" type="submit" disabled={!text.trim()}>Send</button>
            </form>
          </div>
        )}
      </div>
    </Shell>
  );
}
