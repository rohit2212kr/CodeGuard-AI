import { useEffect, useState, useCallback } from 'react';
import {
  FolderGit2,
  GitPullRequest,
  RefreshCw,
  Shield,
  SlidersHorizontal,
} from 'lucide-react';
import { checkHealth } from '../api/client';

const NAV_ITEMS = [
  { id: 'pull-requests', label: 'Pull Requests', icon: GitPullRequest },
  { id: 'repositories', label: 'Repositories', icon: FolderGit2 },
  { id: 'team-rules', label: 'Team Rules', icon: SlidersHorizontal },
];

export default function Sidebar({ activeView, onSelectView }) {
  const [health, setHealth] = useState({ status: 'CHECKING', service: null });
  const [checking, setChecking] = useState(false);

  const pollHealth = useCallback(async (signal) => {
    setChecking(true);
    try {
      const data = await checkHealth(signal);
      setHealth({
        status: data?.status === 'UP' ? 'UP' : 'DOWN',
        service: data?.service || 'codeguard-ai',
      });
    } catch (err) {
      if (err?.name !== 'AbortError') {
        setHealth({ status: 'DOWN', service: null });
      }
    } finally {
      setChecking(false);
    }
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    pollHealth(controller.signal);
    const intervalId = setInterval(() => pollHealth(), 30000);

    return () => {
      controller.abort();
      clearInterval(intervalId);
    };
  }, [pollHealth]);

  return (
    <aside className="flex w-full shrink-0 flex-col border-b border-zinc-200 bg-zinc-50 md:w-60 md:border-b-0 md:border-r">
      <div className="flex h-14 items-center justify-between gap-2.5 border-b border-zinc-200 px-4">
        <div className="flex items-center gap-2.5">
          <div className="flex h-7 w-7 items-center justify-center bg-zinc-950 text-white">
            <Shield className="h-4 w-4" strokeWidth={1.75} />
          </div>
          <div className="leading-tight">
            <div className="text-sm font-semibold tracking-tight text-zinc-950">
              CodeGuard AI
            </div>
            <div className="font-mono text-[10px] uppercase tracking-widest text-zinc-500">
              PR Review Console
            </div>
          </div>
        </div>

        <div className="flex items-center gap-1.5 border border-zinc-200 bg-white px-2 py-1 md:hidden">
          <span
            className={`h-2 w-2 rounded-full ${
              health.status === 'UP'
                ? 'bg-zinc-950'
                : health.status === 'CHECKING'
                  ? 'animate-pulse bg-zinc-400'
                  : 'border border-zinc-400 bg-white'
            }`}
          />
          <span className="font-mono text-[10px] font-medium text-zinc-950">
            API: {health.status}
          </span>
        </div>
      </div>

      <nav className="flex gap-1 overflow-x-auto p-2 md:flex-1 md:flex-col md:overflow-visible md:p-3">
        {NAV_ITEMS.map((item) => {
          const Icon = item.icon;
          const active = activeView === item.id;
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => onSelectView(item.id)}
              className={`flex items-center gap-2.5 whitespace-nowrap px-3 py-2 text-left text-xs font-medium transition-colors ${
                active
                  ? 'bg-zinc-950 text-white'
                  : 'text-zinc-700 hover:bg-zinc-200/70 hover:text-zinc-950'
              }`}
            >
              <Icon className="h-4 w-4 shrink-0" strokeWidth={1.75} />
              <span>{item.label}</span>
            </button>
          );
        })}
      </nav>

      <div className="hidden border-t border-zinc-200 p-3 md:block">
        <div className="flex items-center justify-between border border-zinc-200 bg-white px-3 py-2">
          <div className="flex items-center gap-2">
            <span
              className={`h-2 w-2 rounded-full ${
                health.status === 'UP'
                  ? 'bg-zinc-950'
                  : health.status === 'CHECKING'
                    ? 'animate-pulse bg-zinc-400'
                    : 'border border-zinc-400 bg-white'
              }`}
              title={`Backend status: ${health.status}`}
            />
            <div>
              <div className="font-mono text-[11px] font-medium text-zinc-950">
                API: {health.status}
              </div>
              <div className="font-mono text-[10px] text-zinc-500">
                {health.service || 'localhost:8080'}
              </div>
            </div>
          </div>
          <button
            type="button"
            onClick={() => pollHealth()}
            disabled={checking}
            title="Check backend health"
            className="p-1 text-zinc-500 transition-colors hover:text-zinc-950 disabled:opacity-40"
          >
            <RefreshCw
              className={`h-3.5 w-3.5 ${checking ? 'animate-spin' : ''}`}
            />
          </button>
        </div>
      </div>
    </aside>
  );
}
