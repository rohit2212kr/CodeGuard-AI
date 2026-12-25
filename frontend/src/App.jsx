import { useCallback, useEffect, useState } from 'react';
import { Github, LogOut } from 'lucide-react';
import {
  getGitHubAuthStatus,
  getGitHubLoginUrl,
  getRepositories,
} from './api/client';
import LandingPage from './components/LandingPage';
import PullRequestsView from './components/PullRequestsView';
import RepositoriesView from './components/RepositoriesView';
import Sidebar from './components/Sidebar';
import TeamRulesView from './components/TeamRulesView';

const AUTH_STORAGE_KEY = 'codeguard_auth';

const VIEW_LABELS = {
  'pull-requests': 'Pull Requests',
  repositories: 'Repositories',
  'team-rules': 'Team Rules',
};

function parseOAuthCallbackState() {
  const params = new URLSearchParams(window.location.search);
  const githubParam = params.get('github');
  const errorMessage = params.get('message');
  return { githubParam, errorMessage };
}

function readStoredAuth() {
  try {
    const raw = localStorage.getItem(AUTH_STORAGE_KEY);
    if (!raw) {
      return null;
    }
    const parsed = JSON.parse(raw);
    if (parsed && parsed.connected === true) {
      return { connected: true, username: parsed.username || null };
    }
  } catch {
    // Ignore malformed localStorage entries.
  }
  return null;
}

function writeStoredAuth(auth) {
  try {
    localStorage.setItem(AUTH_STORAGE_KEY, JSON.stringify(auth));
  } catch {
    // Ignore storage access errors.
  }
}

function clearStoredAuth() {
  try {
    localStorage.removeItem(AUTH_STORAGE_KEY);
    sessionStorage.clear();
  } catch {
    // Ignore storage access errors.
  }
}

export default function App() {
  const [initialCallback] = useState(parseOAuthCallbackState);
  const [storedAuth] = useState(readStoredAuth);

  const [isAuthenticated, setIsAuthenticated] = useState(() =>
    Boolean(initialCallback.githubParam === 'connected' || storedAuth)
  );
  const [activeView, setActiveView] = useState(() =>
    initialCallback.githubParam ? 'repositories' : 'pull-requests'
  );
  const [repositories, setRepositories] = useState([]);
  const [reposLoading, setReposLoading] = useState(false);
  const [reposError, setReposError] = useState('');

  const [githubAuth, setGithubAuth] = useState(() => {
    if (initialCallback.githubParam === 'connected') {
      return { connected: true, username: storedAuth?.username || null };
    }
    return storedAuth || { connected: false, username: null };
  });
  const [autoOpenPicker, setAutoOpenPicker] = useState(
    initialCallback.githubParam === 'connected'
  );
  const [oauthBannerError, setOauthBannerError] = useState(
    initialCallback.githubParam === 'error'
      ? initialCallback.errorMessage || 'GitHub OAuth connection failed.'
      : ''
  );

  useEffect(() => {
    if (initialCallback.githubParam === 'connected') {
      writeStoredAuth({
        connected: true,
        username: storedAuth?.username || null,
      });
    }
    if (initialCallback.githubParam) {
      window.history.replaceState({}, '', '/');
    }
  }, [initialCallback, storedAuth]);

  const loadRepositories = useCallback(async (signal) => {
    setReposLoading(true);
    setReposError('');
    try {
      const data = await getRepositories(signal);
      setRepositories(Array.isArray(data) ? data : []);
    } catch (err) {
      if (err?.name !== 'AbortError') {
        setReposError(err.message || 'Failed to load repositories.');
      }
    } finally {
      setReposLoading(false);
    }
  }, []);

  const loadGitHubAuthStatus = useCallback(async (signal) => {
    try {
      const status = await getGitHubAuthStatus(signal);
      if (status && typeof status.connected === 'boolean') {
        if (status.connected) {
          const nextAuth = {
            connected: true,
            username: status.username || null,
          };
          setGithubAuth(nextAuth);
          writeStoredAuth(nextAuth);
        } else {
          clearStoredAuth();
          setGithubAuth({ connected: false, username: null });
          setIsAuthenticated(false);
        }
      }
    } catch {
      // Preserve cached session if backend is temporarily unreachable.
    }
  }, []);

  useEffect(() => {
    if (!isAuthenticated) {
      return undefined;
    }
    const controller = new AbortController();
    loadRepositories(controller.signal);
    loadGitHubAuthStatus(controller.signal);
    return () => controller.abort();
  }, [isAuthenticated, loadRepositories, loadGitHubAuthStatus]);

  const handleStartGitHubAuth = useCallback(() => {
    window.location.assign(getGitHubLoginUrl());
  }, []);

  const handleConnectWithGitHub = useCallback(() => {
    if (!githubAuth.connected) {
      handleStartGitHubAuth();
      return;
    }
    setActiveView('repositories');
    setAutoOpenPicker(true);
  }, [githubAuth.connected, handleStartGitHubAuth]);

  const handleLogout = useCallback(() => {
    clearStoredAuth();
    setIsAuthenticated(false);
    setGithubAuth({ connected: false, username: null });
    setRepositories([]);
    setReposError('');
    setAutoOpenPicker(false);
    setOauthBannerError('');
    setActiveView('pull-requests');
    if (window.location.pathname !== '/' || window.location.search) {
      window.history.replaceState({}, '', '/');
    }
  }, []);

  if (!isAuthenticated) {
    return (
      <LandingPage
        onSignInWithGitHub={handleStartGitHubAuth}
        oauthError={oauthBannerError}
        onDismissOAuthError={() => setOauthBannerError('')}
      />
    );
  }

  return (
    <div className="flex min-h-screen flex-col bg-white text-zinc-950 md:flex-row">
      <Sidebar activeView={activeView} onSelectView={setActiveView} />

      <div className="flex min-w-0 flex-1 flex-col">
        <nav
          aria-label="Dashboard top bar"
          className="flex h-14 items-center justify-between gap-3 border-b border-zinc-200 bg-white px-6"
        >
          <div className="font-mono text-xs text-zinc-500">
            Console /{' '}
            <span className="font-medium text-zinc-950">
              {VIEW_LABELS[activeView]}
            </span>
          </div>

          <div className="flex items-center gap-3">
            <div className="inline-flex items-center gap-2 border border-zinc-200 bg-zinc-50 px-2.5 py-1 font-mono text-[11px] text-zinc-800">
              <Github className="h-3.5 w-3.5 text-zinc-700" />
              <span>
                {githubAuth.username
                  ? `@${githubAuth.username}`
                  : githubAuth.connected
                    ? 'GitHub Connected'
                    : 'Not Connected'}
              </span>
            </div>

            <button
              type="button"
              onClick={handleLogout}
              className="inline-flex h-7 items-center gap-1.5 border border-zinc-200 bg-white px-2.5 text-xs font-medium text-zinc-700 transition-colors hover:border-zinc-950 hover:text-zinc-950"
            >
              <LogOut className="h-3.5 w-3.5" />
              <span>Log out</span>
            </button>
          </div>
        </nav>

        <main className="flex min-w-0 flex-1 flex-col">
          {activeView === 'pull-requests' && (
            <PullRequestsView
              repositories={repositories}
              onConnectWithGitHub={handleConnectWithGitHub}
            />
          )}
          {activeView === 'repositories' && (
            <RepositoriesView
              repositories={repositories}
              loading={reposLoading}
              error={reposError}
              onRefresh={() => {
                loadRepositories();
                loadGitHubAuthStatus();
              }}
              githubAuth={githubAuth}
              onGitHubDisconnected={() =>
                setGithubAuth({ connected: false, username: null })
              }
              autoOpenPicker={autoOpenPicker}
              onConsumeAutoOpenPicker={() => setAutoOpenPicker(false)}
              initialOAuthError={oauthBannerError}
              onDismissOAuthError={() => setOauthBannerError('')}
            />
          )}
          {activeView === 'team-rules' && (
            <TeamRulesView
              repositories={repositories}
              onGoToRepositories={() => setActiveView('repositories')}
            />
          )}
        </main>
      </div>
    </div>
  );
}
