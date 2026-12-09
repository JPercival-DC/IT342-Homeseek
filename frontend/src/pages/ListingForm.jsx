import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import api, { readError } from '../api.js';
import Shell from '../components/Shell.jsx';
import Field from '../components/Field.jsx';
import { photoSrc, ROOM_TYPES, StatusBadge } from '../components/ui.jsx';

const blankRoom = { roomName: '', roomType: 'SINGLE', capacity: 1, slotsAvailable: 1, monthlyRate: '' };

/** Server returns field messages; these client checks only save a round trip. */
function checkListing(f, rooms) {
  const e = {};
  if (!f.title.trim()) e.title = 'Enter a title';
  if (!f.description.trim()) e.description = 'Describe the property';
  if (!f.address.trim()) e.address = 'Enter the street address';
  if (!f.barangay.trim()) e.barangay = 'Enter the barangay';
  if (rooms) rooms.forEach((r, i) => { Object.assign(e, roomErrors(r, `room${i}`)); });
  return e;
}
function roomErrors(r, key) {
  const e = {};
  if (!r.roomName.trim()) e[`${key}Name`] = 'Name the room';
  if (!(Number(r.monthlyRate) > 0)) e[`${key}Rate`] = 'Enter a rate above 0';
  if (Number(r.slotsAvailable) > Number(r.capacity)) e[`${key}Slots`] = 'Slots cannot exceed capacity';
  return e;
}
const roomBody = (r) => ({ ...r, capacity: Number(r.capacity), slotsAvailable: Number(r.slotsAvailable), monthlyRate: Number(r.monthlyRate) });

function RoomFields({ room, onChange, errors, k }) {
  const set = (e) => onChange({ ...room, [e.target.name]: e.target.value });
  return (
    <div className="grid2">
      <Field id={`${k}-roomName`} label="Room name" name="roomName" value={room.roomName} onChange={set} error={errors[`${k}Name`]} />
      <div className="field"><label htmlFor={`${k}-type`}>Room type</label>
        <select id={`${k}-type`} name="roomType" value={room.roomType} onChange={set}>{Object.entries(ROOM_TYPES).map(([v, t]) => <option key={v} value={v}>{t}</option>)}</select></div>
      <Field id={`${k}-capacity`} label="Capacity" name="capacity" type="number" min="1" max="50" value={room.capacity} onChange={set} />
      <Field id={`${k}-slots`} label="Slots available" name="slotsAvailable" type="number" min="0" max="50" value={room.slotsAvailable} onChange={set} error={errors[`${k}Slots`]} />
      <Field id={`${k}-rate`} label="Monthly rate (₱)" name="monthlyRate" type="number" min="1" value={room.monthlyRate} onChange={set} error={errors[`${k}Rate`]} />
    </div>
  );
}

/** Create (FR-011 to FR-014) and edit (FR-015, FR-017, FR-018, FR-028) a listing, its rooms and photos. */
export default function ListingForm() {
  const { id } = useParams();
  const editing = Boolean(id);
  const navigate = useNavigate();
  const [amenities, setAmenities] = useState([]);
  const [f, setF] = useState({ title: '', description: '', address: '', barangay: '', houseRules: '', latitude: '', longitude: '', amenityIds: [] });
  const [rooms, setRooms] = useState([{ ...blankRoom }]);
  const [listing, setListing] = useState(null);
  const [newRoom, setNewRoom] = useState({ ...blankRoom });
  const [errors, setErrors] = useState({});
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [busy, setBusy] = useState(false);

  const fill = (l) => {
    setListing(l);
    setF({ title: l.title, description: l.description, address: l.address, barangay: l.barangay, houseRules: l.houseRules || '',
      latitude: l.latitude ?? '', longitude: l.longitude ?? '', amenityIds: l.amenities.map((a) => a.id) });
  };
  useEffect(() => { api.get('/api/amenities').then((r) => setAmenities(r.data)).catch(() => {}); }, []);
  useEffect(() => { if (editing) api.get(`/api/owner/listings/${id}`).then((r) => fill(r.data)).catch((e) => setError(readError(e).message)); }, [editing, id]);

  const set = (e) => setF({ ...f, [e.target.name]: e.target.value });
  const toggle = (aid) => setF({ ...f, amenityIds: f.amenityIds.includes(aid) ? f.amenityIds.filter((x) => x !== aid) : [...f.amenityIds, aid] });

  async function run(fn, okMessage) {
    setError(''); setNotice(''); setBusy(true);
    try { await fn(); if (okMessage) setNotice(okMessage); } catch (err) { const r = readError(err); setError(r.message); setErrors(r.fieldErrors); }
    setBusy(false);
  }

  function submit(e) {
    e.preventDefault();
    const local = checkListing(f, editing ? null : rooms);
    setErrors(local);
    if (Object.keys(local).length) return;
    const body = { ...f, latitude: f.latitude === '' ? null : Number(f.latitude), longitude: f.longitude === '' ? null : Number(f.longitude) };
    run(async () => {
      if (editing) { const r = await api.put(`/api/owner/listings/${id}`, body); fill(r.data); setNotice('Saved.'); }
      else { const r = await api.post('/api/owner/listings', { ...body, rooms: rooms.map(roomBody) }); navigate(`/owner/listings/${r.data.id}/edit`, { replace: true }); }
    });
  }

  const call = (method, url, data, msg) => run(async () => { const r = await api[method](`/api/owner/listings/${id}${url}`, data); setListing(r.data); }, msg);
  const addRoom = (e) => {
    e.preventDefault();
    const local = roomErrors(newRoom, 'new'); setErrors(local);
    if (!Object.keys(local).length) call('post', '/rooms', roomBody(newRoom), 'Room added.').then(() => setNewRoom({ ...blankRoom }));
  };
  const upload = (e) => {
    const data = new FormData();
    [...e.target.files].forEach((file) => data.append('files', file));
    e.target.value = '';
    call('post', '/photos', data, 'Photos uploaded.');
  };

  if (editing && !listing) {            // do not show an empty form that the loaded data would then overwrite
    return <Shell><h1>Edit listing</h1>{error ? <p className="banner error" role="alert">{error}</p> : <p className="muted">Loading...</p>}</Shell>;
  }
  return (
    <Shell>
      <h1>{editing ? 'Edit listing' : 'List a property'}</h1>
      {listing && <p>Status: <StatusBadge status={listing.status} /> {listing.status === 'REJECTED' && <span className="error">{listing.rejectionReason}</span>}</p>}
      {error && <p className="banner error" role="alert">{error}</p>}
      {notice && <p className="notice" role="status">{notice}</p>}
      <form className="card" style={{ margin: '0 0 1.5rem' }} onSubmit={submit} noValidate>
        <h2 style={{ marginTop: 0 }}>Property details</h2>
        <Field id="title" label="Title" name="title" value={f.title} onChange={set} error={errors.title} maxLength={150} />
        <div className="field"><label htmlFor="description">Description</label>
          <textarea id="description" name="description" value={f.description} onChange={set} maxLength={4000} aria-invalid={errors.description ? 'true' : 'false'} />
          {errors.description && <small className="error" role="alert">{errors.description}</small>}</div>
        <div className="grid2">
          <Field id="address" label="Street address" name="address" value={f.address} onChange={set} error={errors.address} />
          <Field id="barangay" label="Barangay" name="barangay" value={f.barangay} onChange={set} error={errors.barangay} />
          <Field id="latitude" label="Map pin latitude (optional)" name="latitude" type="number" step="any" value={f.latitude} onChange={set} error={errors.latitude} hint="Left empty, the address is looked up automatically." />
          <Field id="longitude" label="Map pin longitude (optional)" name="longitude" type="number" step="any" value={f.longitude} onChange={set} error={errors.longitude} />
        </div>
        <div className="field"><label htmlFor="houseRules">House rules (optional)</label><textarea id="houseRules" name="houseRules" value={f.houseRules} onChange={set} maxLength={2000} /></div>
        <fieldset style={{ border: 0, padding: 0 }}><legend className="lbl">Amenities</legend>
          <div className="chips">{amenities.map((a) => <label key={a.id}><input type="checkbox" checked={f.amenityIds.includes(a.id)} onChange={() => toggle(a.id)} /> {a.name}</label>)}</div></fieldset>
        {!editing && (
          <>
            <h2>Rooms</h2>
            {errors.rooms && <p className="error">{errors.rooms}</p>}
            {rooms.map((r, i) => (
              <div className="room" style={{ display: 'block' }} key={i}>
                <RoomFields room={r} k={`room${i}`} errors={errors} onChange={(nr) => setRooms(rooms.map((x, j) => (j === i ? nr : x)))} />
                {rooms.length > 1 && <button type="button" className="btn danger small" onClick={() => setRooms(rooms.filter((_, j) => j !== i))}>Remove room</button>}
              </div>
            ))}
            <button type="button" className="btn secondary small" onClick={() => setRooms([...rooms, { ...blankRoom }])}>+ Add another room</button>
          </>
        )}
        <div className="row left" style={{ marginTop: '1rem' }}>
          <button className="btn" type="submit" disabled={busy}>{busy ? 'Saving...' : editing ? 'Save changes' : 'Submit for verification'}</button>
          <Link className="btn secondary" to="/owner/listings">Back</Link>
        </div>
      </form>

      {editing && listing && (
        <>
          <section className="card" style={{ margin: '0 0 1.5rem' }}>
            <h2 style={{ marginTop: 0 }}>Rooms and availability</h2>
            {listing.rooms.map((r) => <RoomRow key={r.id} room={r} busy={busy} onSave={(b) => call('put', `/rooms/${r.id}`, b, 'Room updated.')}
              onStatus={(b) => call('patch', `/rooms/${r.id}`, b, 'Availability updated.')} onDelete={() => call('delete', `/rooms/${r.id}`, undefined, 'Room deleted.')} />)}
            <form onSubmit={addRoom} noValidate><h3>Add a room</h3>
              <RoomFields room={newRoom} k="new" errors={errors} onChange={setNewRoom} />
              <button className="btn secondary small" type="submit" disabled={busy}>Add room</button></form>
          </section>
          <section className="card" style={{ margin: 0 }}>
            <h2 style={{ marginTop: 0 }}>Photos ({listing.photos.length}/10)</h2>
            <p className="muted">JPG or PNG, up to 5 MB each. The first photo is the cover; you can change it.</p>
            <div className="gallery">
              {listing.photos.map((p) => (
                <figure key={p.id} style={{ margin: 0 }}>
                  <img src={photoSrc(p.url)} alt="" className={p.cover ? 'cover' : ''} />
                  <div className="row left">{p.cover ? <span className="badge ok">Cover</span> : <button className="btn secondary small" onClick={() => call('patch', `/photos/${p.id}/cover`, undefined, 'Cover changed.')}>Set cover</button>}
                    <button className="btn danger small" onClick={() => window.confirm('Delete this photo?') && call('delete', `/photos/${p.id}`, undefined, 'Photo deleted.')}>Delete</button></div>
                </figure>
              ))}
            </div>
            <p><label className="btn secondary" style={{ marginTop: '.75rem' }}>Upload photos<input type="file" accept="image/jpeg,image/png" multiple hidden onChange={upload} /></label></p>
          </section>
        </>
      )}
    </Shell>
  );
}

function RoomRow({ room, onSave, onStatus, onDelete, busy }) {
  const [r, setR] = useState({ roomName: room.roomName, roomType: room.roomType, capacity: room.capacity, slotsAvailable: room.slotsAvailable, monthlyRate: room.monthlyRate });
  useEffect(() => setR({ roomName: room.roomName, roomType: room.roomType, capacity: room.capacity, slotsAvailable: room.slotsAvailable, monthlyRate: room.monthlyRate }), [room]);
  return (
    <div className="room" style={{ display: 'block' }}>
      <div className="row left"><strong>{room.roomName}</strong> <StatusBadge status={room.availabilityStatus} /> <span className="muted">{room.slotsAvailable}/{room.capacity} slots free</span></div>
      <RoomFields room={r} k={`r${room.id}`} errors={{}} onChange={setR} />
      <div className="row left">
        <button className="btn small" disabled={busy} onClick={() => onSave(roomBody(r))}>Save room</button>
        {room.availabilityStatus !== 'AVAILABLE' && <button className="btn secondary small" disabled={busy || room.slotsAvailable === 0} onClick={() => onStatus({ availabilityStatus: 'AVAILABLE' })}>Mark available</button>}
        {room.availabilityStatus !== 'RESERVED' && <button className="btn secondary small" disabled={busy} onClick={() => onStatus({ availabilityStatus: 'RESERVED' })}>Mark reserved</button>}
        {room.availabilityStatus !== 'OCCUPIED' && <button className="btn secondary small" disabled={busy} onClick={() => onStatus({ availabilityStatus: 'OCCUPIED' })}>Mark occupied</button>}
        <button className="btn danger small" disabled={busy} onClick={() => window.confirm(`Delete ${room.roomName}?`) && onDelete()}>Delete</button>
      </div>
    </div>
  );
}
