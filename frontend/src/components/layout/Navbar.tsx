import { useState } from "react";
import { useTheme } from "../../context/useTheme";
import { useAuth } from "../../context/useAuth";

interface NavbarProps {
  isRoomActive?: boolean;
}

function Navbar({ isRoomActive = false }: NavbarProps) {
  const [isMenuOpen, setIsMenuOpen] = useState(false);
  const [isLoggingOut, setIsLoggingOut] = useState(false);
  const [logoutError, setLogoutError] = useState<string | null>(null);

  const { isDark, toggleTheme } = useTheme();

  const {
    account,
    authStatus,
    authError,
    isLoading,
    isAuthenticated,
    logout,
    refreshAccount,
  } = useAuth();

  const navLinkClass =
    "text-sm font-medium text-gray-600 transition-colors hover:text-blue-600 focus-visible:outline-2 focus-visible:outline-offset-4 focus-visible:outline-blue-600 dark:text-gray-300 dark:hover:text-blue-400";

  const closeMenu = () => setIsMenuOpen(false);
  const currentPath = window.location.pathname;

  const showSignIn = currentPath !== "/login";
  const showCreateAccount = currentPath !== "/register";

  async function handleLogout() {
    setIsLoggingOut(true);
    setLogoutError(null);

    try {
      await logout();
      closeMenu();
    } catch {
      setLogoutError("Logout failed. Please try again.");
    } finally {
      setIsLoggingOut(false);
    }
  }

  async function handleRetry() {
    setLogoutError(null);
    await refreshAccount();
  }

  // Preserve the compact navigation while a room is active.
  if (isRoomActive) {
    return (
      <header className="sticky top-0 z-50 border-b border-gray-200 bg-white/95 backdrop-blur dark:border-gray-800 dark:bg-gray-950/95">
        <nav
          className="mx-auto flex h-16 max-w-7xl items-center px-4 sm:px-6"
          aria-label="Main navigation"
        >
          <span
            className="inline-flex shrink-0 items-center gap-2"
            aria-label="FrameHost"
          >
            <BrandIcon />
            <BrandName />
          </span>

          <div className="ml-auto">
            <ThemeToggle isDark={isDark} toggleTheme={toggleTheme} />
          </div>
        </nav>
      </header>
    );
  }

  return (
    <header className="sticky top-0 z-50 border-b border-gray-200 bg-white/95 backdrop-blur dark:border-gray-800 dark:bg-gray-950/95">
      <nav
        className="mx-auto flex h-16 max-w-7xl items-center px-4 sm:px-6"
        aria-label="Main navigation"
      >
        {/* Brand */}
        <a
          href="/"
          onClick={closeMenu}
          className="inline-flex shrink-0 items-center gap-2 focus-visible:outline-2 focus-visible:outline-offset-4 focus-visible:outline-blue-600"
          aria-label="FrameHost home"
        >
          <BrandIcon />
          <BrandName />
        </a>

        {/* Desktop navigation */}
        <div className="ml-auto hidden flex-1 items-center justify-between md:flex">
          <div className="mx-auto flex items-center gap-6 lg:gap-8">
            <a href="#how-it-works" className={navLinkClass}>
              How it works
            </a>

            <a href="#device-roles" className={navLinkClass}>
              Device roles
            </a>
          </div>

          {/* Desktop actions */}
          <div className="flex shrink-0 items-center gap-3">
            <ThemeToggle isDark={isDark} toggleTheme={toggleTheme} />

            <DesktopAuthActions
              isLoading={isLoading}
              isAuthenticated={isAuthenticated}
              authStatus={authStatus}
              authError={authError}
              displayName={account?.displayName}
              isLoggingOut={isLoggingOut}
              logoutError={logoutError}
              onLogout={handleLogout}
              onRetry={handleRetry}
              showSignIn={showSignIn}
              showCreateAccount={showCreateAccount}
            />
          </div>
        </div>

        {/* Mobile actions */}
        <div className="ml-auto flex shrink-0 items-center gap-2 md:hidden">
          <ThemeToggle isDark={isDark} toggleTheme={toggleTheme} />

          <button
            type="button"
            onClick={() => setIsMenuOpen((open) => !open)}
            className="inline-flex h-10 w-10 items-center justify-center rounded-lg text-gray-700 transition-colors hover:bg-gray-100 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-600 dark:text-gray-200 dark:hover:bg-gray-800"
            aria-label={isMenuOpen ? "Close menu" : "Open menu"}
            aria-expanded={isMenuOpen}
            aria-controls="mobile-navigation"
          >
            {isMenuOpen ? (
              <svg
                className="h-5 w-5"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                strokeWidth="2"
                aria-hidden="true"
              >
                <path
                  strokeLinecap="round"
                  strokeLinejoin="round"
                  d="m6 6 12 12M18 6 6 18"
                />
              </svg>
            ) : (
              <svg
                className="h-5 w-5"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                strokeWidth="2"
                aria-hidden="true"
              >
                <path
                  strokeLinecap="round"
                  strokeLinejoin="round"
                  d="M4 6h16M4 12h16M4 18h16"
                />
              </svg>
            )}
          </button>
        </div>
      </nav>

      {/* Mobile navigation dropdown */}
      {isMenuOpen && (
        <div
          id="mobile-navigation"
          className="border-t border-gray-100 bg-white px-5 py-4 dark:border-gray-800 dark:bg-gray-950 md:hidden"
        >
          <div className="mx-auto flex max-w-7xl flex-col gap-4">
            <a
              href="#how-it-works"
              onClick={closeMenu}
              className={navLinkClass}
            >
              How it works
            </a>

            <a
              href="#device-roles"
              onClick={closeMenu}
              className={navLinkClass}
            >
              Device roles
            </a>

            <div className="border-t border-gray-200 pt-4 dark:border-gray-800">
              <MobileAuthActions
                isLoading={isLoading}
                isAuthenticated={isAuthenticated}
                authStatus={authStatus}
                authError={authError}
                displayName={account?.displayName}
                isLoggingOut={isLoggingOut}
                logoutError={logoutError}
                onLogout={handleLogout}
                onRetry={handleRetry}
                closeMenu={closeMenu}
                showSignIn={showSignIn}
                showCreateAccount={showCreateAccount}
              />
            </div>
          </div>
        </div>
      )}
    </header>
  );
}

/* Desktop authentication actions */
function DesktopAuthActions({
  isLoading,
  isAuthenticated,
  authStatus,
  authError,
  displayName,
  isLoggingOut,
  logoutError,
  showSignIn,
  showCreateAccount,
  onLogout,
  onRetry,
}: {
  isLoading: boolean;
  isAuthenticated: boolean;
  authStatus: string;
  authError: string | null;
  displayName?: string;
  isLoggingOut: boolean;
  showSignIn: boolean;
  showCreateAccount: boolean;
  logoutError: string | null;
  onLogout: () => void;
  onRetry: () => void;
}) {
  if (isLoading) {
    return (
      <span className="text-sm text-gray-500 dark:text-gray-400">
        Checking session...
      </span>
    );
  }

  if (authStatus === "ERROR" && !isAuthenticated) {
    return (
      <div className="flex items-center gap-2">
        <span
          className="text-xs text-amber-600 dark:text-amber-400"
          title={authError ?? undefined}
        >
          Connection issue
        </span>
        <button
          type="button"
          onClick={onRetry}
          className="rounded-lg border border-gray-300 px-3 py-2 text-sm font-medium hover:bg-gray-100 dark:border-gray-700 dark:hover:bg-gray-800"
        >
          Retry
        </button>
      </div>
    );
  }

  if (isAuthenticated) {
    return (
      <div className="flex items-center gap-3">
        <div className="text-right">
          <p className="max-w-32 truncate text-sm font-semibold text-gray-800 dark:text-gray-100">
            {displayName}
          </p>
          {authStatus === "ERROR" && (
            <p
              className="text-xs text-amber-600 dark:text-amber-400"
              title={authError ?? undefined}
            >
              Connection issue
            </p>
          )}
        </div>

        <button
          type="button"
          onClick={onLogout}
          disabled={isLoggingOut}
          className="rounded-lg border border-gray-300 px-3 py-2 text-sm font-medium text-gray-700 transition-colors hover:bg-gray-100 disabled:cursor-not-allowed disabled:opacity-50 dark:border-gray-700 dark:text-gray-200 dark:hover:bg-gray-800"
        >
          {isLoggingOut ? "Logging out..." : "Logout"}
        </button>

        {logoutError && (
          <span className="text-xs text-red-600" role="alert">
            {logoutError}
          </span>
        )}
      </div>
    );
  }

  return (
    <div className="flex items-center gap-3">
      {showSignIn && (
        <a
          href="/login"
          className="whitespace-nowrap rounded-lg px-3 py-2 text-sm font-semibold text-gray-700 transition-colors hover:bg-gray-100 dark:text-gray-200 dark:hover:bg-gray-800"
        >
          Sign in
        </a>
      )}

      {showCreateAccount && (
        <a
          href="/register"
          className="whitespace-nowrap rounded-lg bg-blue-600 px-4 py-2 text-sm font-semibold text-white transition-colors hover:bg-blue-700"
        >
          Create account
        </a>
      )}
    </div>
  );
}

/* Mobile authentication actions */
function MobileAuthActions({
  isLoading,
  isAuthenticated,
  authStatus,
  authError,
  displayName,
  isLoggingOut,
  logoutError,
  showSignIn,
  showCreateAccount,
  onLogout,
  onRetry,
  closeMenu,
}: {
  isLoading: boolean;
  isAuthenticated: boolean;
  authStatus: string;
  authError: string | null;
  displayName?: string;
  isLoggingOut: boolean;
  showSignIn: boolean;
  showCreateAccount: boolean;
  logoutError: string | null;
  onLogout: () => void;
  onRetry: () => void;
  closeMenu: () => void;
}) {
  if (isLoading) {
    return (
      <p className="text-sm text-gray-500 dark:text-gray-400">
        Checking session...
      </p>
    );
  }

  if (authStatus === "ERROR" && !isAuthenticated) {
    return (
      <div className="flex flex-col gap-3">
        <p
          className="text-sm text-amber-600 dark:text-amber-400"
          title={authError ?? undefined}
        >
          Unable to verify your account.
        </p>
        <button
          type="button"
          onClick={onRetry}
          className="w-fit rounded-lg border border-gray-300 px-4 py-2 text-sm font-medium dark:border-gray-700"
        >
          Retry
        </button>
      </div>
    );
  }

  if (isAuthenticated) {
    return (
      <div className="flex flex-col gap-3">
        <div>
          <p className="text-sm font-semibold text-gray-800 dark:text-gray-100">
            {displayName}
          </p>
          {authStatus === "ERROR" && (
            <p
              className="text-xs text-amber-600 dark:text-amber-400"
              title={authError ?? undefined}
            >
              Connection issue
            </p>
          )}
        </div>

        <button
          type="button"
          onClick={onLogout}
          disabled={isLoggingOut}
          className="w-fit rounded-lg border border-gray-300 px-4 py-2 text-sm font-medium text-gray-700 disabled:opacity-50 dark:border-gray-700 dark:text-gray-200"
        >
          {isLoggingOut ? "Logging out..." : "Logout"}
        </button>

        {logoutError && (
          <p className="text-sm text-red-600" role="alert">
            {logoutError}
          </p>
        )}
      </div>
    );
  }

  return (
    <div className="flex flex-col items-start gap-3">
      {showSignIn && (
        <a
          href="/login"
          onClick={closeMenu}
          className="text-sm font-semibold text-gray-700 dark:text-gray-200"
        >
          Sign in
        </a>
      )}

      {showCreateAccount && (
        <a
          href="/register"
          onClick={closeMenu}
          className="inline-flex rounded-lg bg-blue-600 px-4 py-2 text-sm font-semibold text-white hover:bg-blue-700"
        >
          Create account
        </a>
      )}
    </div>
  );
}

/* Theme toggle button */
function ThemeToggle({
  isDark,
  toggleTheme,
}: {
  isDark: boolean;
  toggleTheme: () => void;
}) {
  return (
    <button
      type="button"
      onClick={toggleTheme}
      className="inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-lg text-gray-700 transition-colors hover:bg-gray-100 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-600 dark:text-gray-200 dark:hover:bg-gray-800"
      aria-label={isDark ? "Switch to light mode" : "Switch to dark mode"}
      title={isDark ? "Switch to light mode" : "Switch to dark mode"}
    >
      {isDark ? (
        <svg
          className="h-5 w-5"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          strokeWidth="2"
          strokeLinecap="round"
          strokeLinejoin="round"
          aria-hidden="true"
        >
          <circle cx="12" cy="12" r="4" />
          <path d="M12 2v2m0 16v2M4.93 4.93l1.42 1.42m11.3 11.3 1.42 1.42M2 12h2m16 0h2M4.93 19.07l1.42-1.42m11.3-11.3 1.42-1.42" />
        </svg>
      ) : (
        <svg
          className="h-5 w-5"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          strokeWidth="2"
          strokeLinecap="round"
          strokeLinejoin="round"
          aria-hidden="true"
        >
          <path d="M20.985 12.486a9 9 0 1 1-9.473-9.472c.405-.022.617.463.402.807a6.5 6.5 0 0 0 8.268 8.268c.344-.215.829-.003.803.397Z" />
        </svg>
      )}
    </button>
  );
}

/* FrameHost logo icon */
function BrandIcon() {
  return (
    <svg
      viewBox="0 0 40 40"
      className="h-9 w-9 shrink-0"
      fill="none"
      aria-hidden="true"
    >
      <rect
        x="4"
        y="5"
        width="25"
        height="25"
        rx="6"
        stroke="#0EA5E9"
        strokeWidth="3"
      />
      <rect x="11" y="10" width="25" height="25" rx="6" fill="#2563EB" />
      <path d="M20 16L29 22.5L20 29V16Z" fill="white" />
    </svg>
  );
}

/* FrameHost brand name */
function BrandName() {
  return (
    <span className="text-lg font-bold tracking-tight text-gray-900 dark:text-gray-100 sm:text-xl">
      FrameHost<span className="text-blue-600">.</span>
    </span>
  );
}

export default Navbar;
