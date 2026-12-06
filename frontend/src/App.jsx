import { Navigate, Route, Routes } from 'react-router-dom';
import { useAuth } from './AuthContext.jsx';
import { ROLE_HOME } from './roles.js';
import ProtectedRoute from './components/ProtectedRoute.jsx';
import Home from './pages/Home.jsx';
import Login from './pages/Login.jsx';
import Register from './pages/Register.jsx';
import Dashboard from './pages/Dashboard.jsx';
import Forbidden from './pages/Forbidden.jsx';
import NotFound from './pages/NotFound.jsx';
import ForgotPassword from './pages/ForgotPassword.jsx';
import ResetPassword from './pages/ResetPassword.jsx';
import Profile from './pages/Profile.jsx';
import ChangePassword from './pages/ChangePassword.jsx';
import PublicLayout from './components/PublicLayout.jsx';
import Listings from './pages/Listings.jsx';
import ListingDetails from './pages/ListingDetails.jsx';
import Favorites from './pages/Favorites.jsx';
import Bookings from './pages/Bookings.jsx';
import Messages from './pages/Messages.jsx';
import Notifications from './pages/Notifications.jsx';
import MyListings from './pages/MyListings.jsx';
import ListingForm from './pages/ListingForm.jsx';
import AdminListings from './pages/AdminListings.jsx';
import AdminUsers from './pages/AdminUsers.jsx';

const ALL_ROLES = Object.keys(ROLE_HOME);

/** Pages for visitors only: a logged-in user is sent to their own dashboard instead. */
function GuestOnly({ children }) {
  const { user, loading } = useAuth();
  if (loading) return <p className="center muted">Loading...</p>;
  return user ? <Navigate to={ROLE_HOME[user.role]} replace /> : children;
}

export default function App() {
  return (
    <Routes>
      <Route element={<PublicLayout />}>
        <Route path="/" element={<Home />} />
        <Route path="/listings" element={<Listings />} />
        <Route path="/listings/:id" element={<ListingDetails />} />
        <Route path="/login" element={<GuestOnly><Login /></GuestOnly>} />
        <Route path="/register" element={<GuestOnly><Register /></GuestOnly>} />
        <Route path="/forgot-password" element={<GuestOnly><ForgotPassword /></GuestOnly>} />
        {/* Not guest-only: a logged-in user who opens a reset link must still reach it. */}
        <Route path="/reset-password" element={<ResetPassword />} />
        <Route path="/forbidden" element={<Forbidden />} />
        <Route path="*" element={<NotFound />} />
      </Route>
      <Route path="/tenant" element={<ProtectedRoute roles={['TENANT']}><Dashboard role="TENANT" /></ProtectedRoute>} />
      <Route path="/tenant/favorites" element={<ProtectedRoute roles={['TENANT']}><Favorites /></ProtectedRoute>} />
      <Route path="/tenant/bookings" element={<ProtectedRoute roles={['TENANT']}><Bookings role="TENANT" /></ProtectedRoute>} />
      <Route path="/owner" element={<ProtectedRoute roles={['OWNER']}><Dashboard role="OWNER" /></ProtectedRoute>} />
      <Route path="/owner/listings" element={<ProtectedRoute roles={['OWNER']}><MyListings /></ProtectedRoute>} />
      <Route path="/owner/listings/new" element={<ProtectedRoute roles={['OWNER']}><ListingForm /></ProtectedRoute>} />
      <Route path="/owner/listings/:id/edit" element={<ProtectedRoute roles={['OWNER']}><ListingForm /></ProtectedRoute>} />
      <Route path="/owner/bookings" element={<ProtectedRoute roles={['OWNER']}><Bookings role="OWNER" /></ProtectedRoute>} />
      <Route path="/admin" element={<ProtectedRoute roles={['ADMIN']}><Dashboard role="ADMIN" /></ProtectedRoute>} />
      <Route path="/admin/listings" element={<ProtectedRoute roles={['ADMIN']}><AdminListings /></ProtectedRoute>} />
      <Route path="/admin/users" element={<ProtectedRoute roles={['ADMIN']}><AdminUsers /></ProtectedRoute>} />
      <Route path="/messages" element={<ProtectedRoute roles={['TENANT', 'OWNER']}><Messages /></ProtectedRoute>} />
      <Route path="/notifications" element={<ProtectedRoute roles={ALL_ROLES}><Notifications /></ProtectedRoute>} />
      <Route path="/profile" element={<ProtectedRoute roles={ALL_ROLES}><Profile /></ProtectedRoute>} />
      <Route path="/change-password" element={<ProtectedRoute roles={ALL_ROLES}><ChangePassword /></ProtectedRoute>} />
    </Routes>
  );
}
