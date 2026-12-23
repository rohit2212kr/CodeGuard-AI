import { useEffect, useState } from 'react';
import {
  AlertCircle,
  Eye,
  EyeOff,
  FolderGit2,
  Plus,
  RefreshCw,
  X,
} from 'lucide-react';
import { createRepository, toggleRepository } from '../api/client';
import { formatTimestamp } from '../utils/format';

export default function RepositoriesView({
  repositories,
  loading,
  error,
  onRefresh,
}) {
  const [modalOpen, setModalOpen] = useState(false);
  const [githubRepoId, setGithubRepoId] = useState('');
  const [fullName, setFullName] = useState('');
  const [webhookSecret, setWebhookSecret] = useState('');
  const [isActive, setIsActive] = useState(true);
  const [showSecret, setShowSecret] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [formError, setFormError] = useState('');

  const [togglingId, setTogglingId] = useState(null);
  const [actionError, setActionError] = useState('');

  const resetModal = () => {
    setGithubRepoId('');
    setFullName('');
    setWebhookSecret('');
    setIsActive(true);
    setShowSecret(false);
    setFormError('');
  };

  const handleOpenModal = () => {
    resetModal();
    setModalOpen(true);
  };

  useEffect(() => {
    if (!modalOpen) {
      return undefined;
    }
    const onKeyDown = (e) => {
      if (e.key === 'Escape' && !submitting) {
        setModalOpen(false);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [modalOpen, submitting]);

  const handleCreate = async (e) => {
    e.preventDefault();
    setFormError('');

    const parsedRepoId = Number(githubRepoId);
    if (!Number.isInteger(parsedRepoId) || parsedRepoId <= 0) {
      setFormError('GitHub Repo ID must be a positive integer.');
      return;
    }
    if (!fullName.trim() || !fullName.includes('/')) {
      setFormError('Repository full name must follow the owner/repo format.');
      return;
    }

    setSubmitting(true);
    try {
      await createRepository({
        githubRepoId: parsedRepoId,
        fullName: fullName.trim(),
        webhookSecret: webhookSecret.trim() || null,
        isActive,
      });
      setModalOpen(false);
      await onRefresh();
    } catch (err) {
      setFormError(err.message || 'Failed to register repository.');
    } finally {
      setSubmitting(false);
    }
  };

  const handleToggle = async (repoId) => {
    setActionError('');
    setTogglingId(repoId);
    try {
      await toggleRepository(repoId);
      await onRefresh();
    } catch (err) {
      setActionError(err.message || 'Failed to update repository status.');
    } finally {
      setTogglingId(null);
    }
  };

  const visibleError = actionError || error;

  return (
    <div className="flex flex-1 flex-col">
      <header className="flex flex-wrap items-center justify-between gap-3 border-b border-zinc-200 px-6 py-4">
        <div>
          <h1 className="text-base font-semibold tracking-tight text-zinc-950">
            Repositories
          </h1>
          <p className="text-xs text-zinc-500">
            GitHub repositories monitored by CodeGuard AI webhooks.
          </p>
        </div>

        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={onRefresh}
            disabled={loading}
            className="inline-flex h-8 items-center gap-1.5 border border-zinc-300 bg-white px-3 text-xs font-medium text-zinc-900 transition-colors hover:border-zinc-950 disabled:opacity-50"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
            <span>Refresh</span>
          </button>

          <button
            type="button"
            onClick={handleOpenModal}
            className="inline-flex h-8 items-center gap-1.5 bg-zinc-950 px-3 text-xs font-medium text-white transition-colors hover:bg-zinc-800"
          >
            <Plus className="h-3.5 w-3.5" />
            <span>Connect Repository</span>
          </button>
        </div>
      </header>

      <div className="flex-1 p-6">
        {visibleError && (
          <div className="mb-4 flex items-center gap-2 border border-zinc-950 bg-zinc-50 px-3.5 py-2.5 text-xs text-zinc-950">
            <AlertCircle className="h-4 w-4 shrink-0" />
            <span>{visibleError}</span>
          </div>
        )}

        {loading && repositories.length === 0 ? (
          <div className="border border-zinc-200 p-8 text-center font-mono text-xs text-zinc-500">
            Loading repositories...
          </div>
        ) : repositories.length === 0 ? (
          <div className="flex flex-col items-center justify-center border border-dashed border-zinc-300 px-6 py-14 text-center">
            <FolderGit2 className="mb-2 h-6 w-6 text-zinc-400" strokeWidth={1.5} />
            <div className="text-sm font-medium text-zinc-950">
              No repositories connected
            </div>
            <p className="mt-1 max-w-md text-xs text-zinc-500">
              Connect a repository with its GitHub numeric ID and webhook secret to start reviewing pull requests.
            </p>
            <button
              type="button"
              onClick={handleOpenModal}
              className="mt-4 inline-flex h-8 items-center gap-1.5 bg-zinc-950 px-3 text-xs font-medium text-white hover:bg-zinc-800"
            >
              <Plus className="h-3.5 w-3.5" />
              <span>Connect Repository</span>
            </button>
          </div>
        ) : (
          <div className="overflow-x-auto border border-zinc-200">
            <table className="w-full border-collapse text-left text-xs">
              <thead>
                <tr className="border-b border-zinc-200 bg-zinc-50 font-mono text-[11px] uppercase tracking-wider text-zinc-500">
                  <th className="px-4 py-2.5 font-medium">Repository</th>
                  <th className="px-4 py-2.5 font-medium">GitHub Repo ID</th>
                  <th className="px-4 py-2.5 font-medium">Webhook Status</th>
                  <th className="px-4 py-2.5 text-right font-medium">Connected</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-zinc-200">
                {repositories.map((repo) => {
                  const busy = togglingId === repo.id;
                  return (
                    <tr key={repo.id} className="hover:bg-zinc-50">
                      <td className="whitespace-nowrap px-4 py-3 font-mono font-medium text-zinc-950">
                        {repo.fullName}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3 font-mono tabular-nums text-zinc-600">
                        {repo.githubRepoId}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3">
                        <button
                          type="button"
                          onClick={() => handleToggle(repo.id)}
                          disabled={busy}
                          className={`inline-flex items-center gap-2 border px-2.5 py-1 font-mono text-[11px] uppercase tracking-wider transition-colors disabled:opacity-50 ${
                            repo.isActive
                              ? 'border-zinc-950 bg-zinc-950 text-white hover:bg-zinc-800'
                              : 'border-zinc-300 bg-white text-zinc-600 hover:border-zinc-950 hover:text-zinc-950'
                          }`}
                        >
                          <span
                            className={`h-1.5 w-1.5 rounded-full ${
                              repo.isActive ? 'bg-white' : 'bg-zinc-400'
                            }`}
                          />
                          <span>{busy ? 'Updating...' : repo.isActive ? 'Active' : 'Inactive'}</span>
                        </button>
                      </td>
                      <td className="whitespace-nowrap px-4 py-3 text-right font-mono text-zinc-500">
                        {formatTimestamp(repo.createdAt)}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {modalOpen && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-zinc-950/35 p-4"
          onClick={() => !submitting && setModalOpen(false)}
        >
          <div
            className="w-full max-w-md border border-zinc-950 bg-white shadow-2xl"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between border-b border-zinc-200 px-5 py-3.5">
              <h2 className="text-sm font-semibold text-zinc-950">
                Connect Repository
              </h2>
              <button
                type="button"
                onClick={() => setModalOpen(false)}
                disabled={submitting}
                aria-label="Close modal"
                className="p-1 text-zinc-500 hover:text-zinc-950"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            <form onSubmit={handleCreate} className="space-y-4 p-5">
              {formError && (
                <div className="flex items-center gap-2 border border-zinc-950 bg-zinc-50 px-3 py-2 text-xs text-zinc-950">
                  <AlertCircle className="h-4 w-4 shrink-0" />
                  <span>{formError}</span>
                </div>
              )}

              <div>
                <label className="mb-1 block font-mono text-[11px] uppercase tracking-wider text-zinc-600">
                  GitHub Repo ID
                </label>
                <input
                  type="number"
                  required
                  min="1"
                  placeholder="123456789"
                  value={githubRepoId}
                  onChange={(e) => setGithubRepoId(e.target.value)}
                  className="h-9 w-full border border-zinc-300 px-3 font-mono text-xs text-zinc-950 focus:border-zinc-950 focus:outline-none"
                />
              </div>

              <div>
                <label className="mb-1 block font-mono text-[11px] uppercase tracking-wider text-zinc-600">
                  Full Name
                </label>
                <input
                  type="text"
                  required
                  placeholder="owner/repository"
                  value={fullName}
                  onChange={(e) => setFullName(e.target.value)}
                  className="h-9 w-full border border-zinc-300 px-3 font-mono text-xs text-zinc-950 focus:border-zinc-950 focus:outline-none"
                />
              </div>

              <div>
                <label className="mb-1 block font-mono text-[11px] uppercase tracking-wider text-zinc-600">
                  Webhook Secret
                </label>
                <div className="relative">
                  <input
                    type={showSecret ? 'text' : 'password'}
                    placeholder="HMAC-SHA256 secret"
                    value={webhookSecret}
                    onChange={(e) => setWebhookSecret(e.target.value)}
                    className="h-9 w-full border border-zinc-300 pl-3 pr-9 font-mono text-xs text-zinc-950 focus:border-zinc-950 focus:outline-none"
                  />
                  <button
                    type="button"
                    onClick={() => setShowSecret((prev) => !prev)}
                    aria-label={showSecret ? 'Hide webhook secret' : 'Show webhook secret'}
                    className="absolute right-2 top-1/2 -translate-y-1/2 p-1 text-zinc-500 hover:text-zinc-950"
                  >
                    {showSecret ? (
                      <EyeOff className="h-3.5 w-3.5" />
                    ) : (
                      <Eye className="h-3.5 w-3.5" />
                    )}
                  </button>
                </div>
              </div>

              <label className="flex cursor-pointer items-center gap-2 text-xs text-zinc-800">
                <input
                  type="checkbox"
                  checked={isActive}
                  onChange={(e) => setIsActive(e.target.checked)}
                  className="h-3.5 w-3.5 accent-zinc-950"
                />
                <span>Enable webhook reviews immediately</span>
              </label>

              <div className="flex justify-end gap-2 border-t border-zinc-200 pt-4">
                <button
                  type="button"
                  onClick={() => setModalOpen(false)}
                  disabled={submitting}
                  className="h-8 border border-zinc-300 bg-white px-3 text-xs font-medium text-zinc-700 hover:border-zinc-950 hover:text-zinc-950"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  disabled={submitting}
                  className="h-8 bg-zinc-950 px-4 text-xs font-medium text-white hover:bg-zinc-800 disabled:opacity-50"
                >
                  {submitting ? 'Connecting...' : 'Connect'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
