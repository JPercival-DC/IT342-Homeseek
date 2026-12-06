// Role-specific routes and navigation, taken from the SRS user roles (Section 2.2).
export const ROLE_HOME = { TENANT: '/tenant', OWNER: '/owner', ADMIN: '/admin' };
export const ROLE_LABEL = { TENANT: 'Tenant', OWNER: 'Owner', ADMIN: 'Admin' };

// Added to every role (Increment 2).
const ACCOUNT_NAV = [{ label: 'My Profile', to: '/profile' }, { label: 'Change Password', to: '/change-password' }];

export const ROLE_NAV = {
  TENANT: [
    { label: 'Dashboard', to: '/tenant' },
    { label: 'Search Listings', to: '/listings' },
    { label: 'Favorites', to: '/tenant/favorites' },
    { label: 'Messages', to: '/messages' },
    { label: 'My Bookings', to: '/tenant/bookings' },
    { label: 'Notifications', to: '/notifications' },
    ...ACCOUNT_NAV,
  ],
  OWNER: [
    { label: 'Dashboard', to: '/owner' },
    { label: 'My Listings', to: '/owner/listings' },
    { label: 'Booking Requests', to: '/owner/bookings' },
    { label: 'Messages', to: '/messages' },
    { label: 'Notifications', to: '/notifications' },
    ...ACCOUNT_NAV,
  ],
  ADMIN: [
    { label: 'Dashboard', to: '/admin' },
    { label: 'Verification Queue', to: '/admin/listings' },
    { label: 'Users', to: '/admin/users' },
    { label: 'Notifications', to: '/notifications' },
    ...ACCOUNT_NAV,
  ],
};
