import '@testing-library/jest-dom';
import { beforeEach } from 'vitest';

// The backend sets this readable, non-secret hint on login/register/refresh.
// Existing tests assume an active session unless they explicitly clear it.
beforeEach(() => {
  document.cookie = 'smartbiz_session_hint=1; path=/';
});
