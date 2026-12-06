import { Outlet } from 'react-router-dom';
import Navbar from './Navbar.jsx';

export default function PublicLayout() {
  return (
    <div className="page">
      <Navbar />
      <div className="page-body"><Outlet /></div>
      <footer className="footer">© HomeSeek · Verified boarding houses in Cebu City</footer>
    </div>
  );
}