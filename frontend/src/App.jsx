import { useCallback, useEffect, useState } from 'react';
import { getRepositories } from './api/client';
import PullRequestsView from './components/PullRequestsView';
import RepositoriesView from './components/RepositoriesView';
import Sidebar from './components/Sidebar';
import TeamRulesView from './components/TeamRulesView';

export default function App() {
  const [activeView, setActiveView] = useState('pull-requests');
  const [repositories, setRepositories] = useState([]);
  const [reposLoading, setReposLoading] = useState(true);
  const [reposError, setReposError] = useState('');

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

  useEffect(() => {
    const controller = new AbortController();
    loadRepositories(controller.signal);
    return () => controller.abort();
  }, [loadRepositories]);

  return (
    <div className="flex min-h-screen flex-col bg-white text-zinc-950 md:flex-row">
      <Sidebar activeView={activeView} onSelectView={setActiveView} />

      <main className="flex min-w-0 flex-1 flex-col">
        {activeView === 'pull-requests' && (
          <PullRequestsView repositories={repositories} />
        )}
        {activeView === 'repositories' && (
          <RepositoriesView
            repositories={repositories}
            loading={reposLoading}
            error={reposError}
            onRefresh={() => loadRepositories()}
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
