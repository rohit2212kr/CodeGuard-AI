import { useCallback, useEffect, useState } from 'react';
import {
  getGitHubAuthStatus,
  getGitHubLoginUrl,
  getRepositories,
} from './api/client';
import PullRequestsView from './components/PullRequestsView';
import RepositoriesView from './components/RepositoriesView';
import Sidebar from './components/Sidebar';
import TeamRulesView from './components/TeamRulesView';

function parseOAuthCallbackState() {
  const params = new URLSearchParams(window.location.search);
  const githubParam = params.get('github');
  const errorMessage = params.get('message');
  return { githubParam, errorMessage };
}

export default function App() {
  const [initialCallback] = useState(parseOAuthCallbackState);
  const [activeView, setActiveView] = useState(() =>
    initialCallback.githubParam ? 'repositories' : 'pull-requests'
  );
  const [repositories, setRepositories] = useState([]);
  const [reposLoading, setReposLoading] = useState(true);
  const [reposError, setReposError] = useState('');

  const [githubAuth, setGithubAuth] = useState({
    connected: initialCallback.githubParam === 'connected',
    username: null,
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
    if (initialCallback.githubParam) {
      window.history.replaceState({}, '', window.location.pathname);
    }
  }, [initialCallback]);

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
        setGithubAuth({
          connected: status.connected,
          username: status.username || null,
        });
      }
    } catch {
      // Keep default disconnected state if backend is unreachable on initial mount.
    }
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    loadRepositories(controller.signal);
    loadGitHubAuthStatus(controller.signal);
    return () => controller.abort();
  }, [loadRepositories, loadGitHubAuthStatus]);

  const handleConnectWithGitHub = useCallback(() => {
    if (!githubAuth.connected) {
      window.location.assign(getGitHubLoginUrl());
      return;
    }
    setActiveView('repositories');
    setAutoOpenPicker(true);
  }, [githubAuth.connected]);

  return (
    <div className="flex min-h-screen flex-col bg-white text-zinc-950 md:flex-row">
      <Sidebar activeView={activeView} onSelectView={setActiveView} />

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
  );
}
