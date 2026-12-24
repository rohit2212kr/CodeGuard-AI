import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  AlertCircle,
  CheckCircle2,
  FileCode2,
  GitPullRequest,
  Github,
  RefreshCw,
  X,
} from 'lucide-react';
import { getPullRequestFindings, getPullRequests } from '../api/client';
import {
  PR_STATUS_STYLES,
  SEVERITY_STYLES,
  formatTimestamp,
} from '../utils/format';

export default function PullRequestsView({ repositories, onConnectWithGitHub }) {
  const [selectedRepoId, setSelectedRepoId] = useState('');
  const [pullRequests, setPullRequests] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [selectedPr, setSelectedPr] = useState(null);
  const [findings, setFindings] = useState([]);
  const [findingsLoading, setFindingsLoading] = useState(false);
  const [findingsError, setFindingsError] = useState('');

  const loadPullRequests = useCallback(
    async (signal) => {
      setLoading(true);
      setError('');
      try {
        const data = await getPullRequests(selectedRepoId || null, signal);
        setPullRequests(Array.isArray(data) ? data : []);
      } catch (err) {
        if (err?.name !== 'AbortError') {
          setError(err.message || 'Failed to load pull requests.');
        }
      } finally {
        setLoading(false);
      }
    },
    [selectedRepoId]
  );

  useEffect(() => {
    const controller = new AbortController();
    loadPullRequests(controller.signal);
    return () => controller.abort();
  }, [loadPullRequests]);

  useEffect(() => {
    if (!selectedPr) {
      return undefined;
    }
    const controller = new AbortController();
    setFindingsLoading(true);
    setFindingsError('');
    setFindings([]);

    getPullRequestFindings(selectedPr.id, controller.signal)
      .then((data) => setFindings(Array.isArray(data) ? data : []))
      .catch((err) => {
        if (err?.name !== 'AbortError') {
          setFindingsError(err.message || 'Failed to load PR findings.');
        }
      })
      .finally(() => setFindingsLoading(false));

    return () => controller.abort();
  }, [selectedPr]);

  useEffect(() => {
    if (!selectedPr) {
      return undefined;
    }
    const onKeyDown = (e) => {
      if (e.key === 'Escape') {
        setSelectedPr(null);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [selectedPr]);

  const summary = useMemo(() => {
    const total = pullRequests.length;
    const changesRequested = pullRequests.filter(
      (pr) => pr.status === 'CHANGES_REQUESTED'
    ).length;
    const avgRisk =
      total > 0
        ? Math.round(
            pullRequests.reduce(
              (acc, pr) => acc + (Number(pr.overallRiskScore) || 0),
              0
            ) / total
          )
        : 0;
    return { total, changesRequested, avgRisk };
  }, [pullRequests]);

  return (
    <div className="flex flex-1 flex-col">
      <header className="flex flex-wrap items-center justify-between gap-3 border-b border-zinc-200 px-6 py-4">
        <div>
          <h1 className="text-base font-semibold tracking-tight text-zinc-950">
            Pull Requests
          </h1>
          <p className="text-xs text-zinc-500">
            Automated hybrid regex and Gemini code reviews across connected repositories.
          </p>
        </div>

        <div className="flex items-center gap-2">
          <select
            aria-label="Filter pull requests by repository"
            value={selectedRepoId}
            onChange={(e) => {
              setSelectedRepoId(e.target.value);
              setSelectedPr(null);
            }}
            className="h-8 border border-zinc-300 bg-white px-2.5 text-xs text-zinc-900 focus:border-zinc-950 focus:outline-none"
          >
            <option value="">All repositories</option>
            {repositories.map((repo) => (
              <option key={repo.id} value={repo.id}>
                {repo.fullName}
              </option>
            ))}
          </select>

          <button
            type="button"
            onClick={() => loadPullRequests()}
            disabled={loading}
            className="inline-flex h-8 items-center gap-1.5 border border-zinc-300 bg-white px-3 text-xs font-medium text-zinc-900 transition-colors hover:border-zinc-950 disabled:opacity-50"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
            <span>Refresh</span>
          </button>
        </div>
      </header>

      <section className="grid grid-cols-1 divide-y divide-zinc-200 border-b border-zinc-200 bg-zinc-50 sm:grid-cols-3 sm:divide-x sm:divide-y-0">
        <div className="px-6 py-3">
          <div className="font-mono text-[11px] uppercase tracking-wider text-zinc-500">
            PRs Scanned
          </div>
          <div className="mt-0.5 font-mono text-xl font-semibold tabular-nums text-zinc-950">
            {summary.total}
          </div>
        </div>
        <div className="px-6 py-3">
          <div className="font-mono text-[11px] uppercase tracking-wider text-zinc-500">
            Changes Requested
          </div>
          <div className="mt-0.5 font-mono text-xl font-semibold tabular-nums text-zinc-950">
            {summary.changesRequested}
          </div>
        </div>
        <div className="px-6 py-3">
          <div className="font-mono text-[11px] uppercase tracking-wider text-zinc-500">
            Average Risk Score
          </div>
          <div className="mt-0.5 font-mono text-xl font-semibold tabular-nums text-zinc-950">
            {summary.avgRisk}
            <span className="text-xs font-normal text-zinc-400">/100</span>
          </div>
        </div>
      </section>

      <div className="flex-1 p-6">
        {error && (
          <div className="mb-4 flex items-center gap-2 border border-zinc-950 bg-zinc-50 px-3.5 py-2.5 text-xs text-zinc-950">
            <AlertCircle className="h-4 w-4 shrink-0" />
            <span>{error}</span>
          </div>
        )}

        {loading && pullRequests.length === 0 ? (
          <div className="border border-zinc-200 p-8 text-center font-mono text-xs text-zinc-500">
            Loading pull requests...
          </div>
        ) : pullRequests.length === 0 ? (
          <div className="flex flex-col items-center justify-center border border-dashed border-zinc-300 px-6 py-14 text-center">
            <GitPullRequest className="mb-2 h-6 w-6 text-zinc-400" strokeWidth={1.5} />
            <div className="text-sm font-medium text-zinc-950">
              No pull requests scanned yet
            </div>
            <p className="mt-1 max-w-md text-xs text-zinc-500">
              Trigger a GitHub <span className="font-mono">opened</span> or{' '}
              <span className="font-mono">synchronize</span> webhook on a connected repository to inspect findings here.
            </p>
            {repositories.length === 0 && onConnectWithGitHub && (
              <button
                type="button"
                onClick={onConnectWithGitHub}
                className="mt-4 inline-flex h-8 items-center gap-1.5 bg-zinc-950 px-3 text-xs font-medium text-white hover:bg-zinc-800"
              >
                <Github className="h-3.5 w-3.5" />
                <span>Connect with GitHub</span>
              </button>
            )}
          </div>
        ) : (
          <div className="overflow-x-auto border border-zinc-200">
            <table className="w-full border-collapse text-left text-xs">
              <thead>
                <tr className="border-b border-zinc-200 bg-zinc-50 font-mono text-[11px] uppercase tracking-wider text-zinc-500">
                  <th className="px-4 py-2.5 font-medium">PR</th>
                  <th className="px-4 py-2.5 font-medium">Title</th>
                  <th className="px-4 py-2.5 font-medium">Repository</th>
                  <th className="px-4 py-2.5 font-medium">Author</th>
                  <th className="px-4 py-2.5 font-medium">Status</th>
                  <th className="px-4 py-2.5 font-medium">Risk</th>
                  <th className="px-4 py-2.5 text-right font-medium">Findings</th>
                  <th className="px-4 py-2.5 text-right font-medium">Updated</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-zinc-200">
                {pullRequests.map((pr) => {
                  const isSelected = selectedPr?.id === pr.id;
                  return (
                    <tr
                      key={pr.id}
                      onClick={() => setSelectedPr(pr)}
                      className={`cursor-pointer transition-colors ${
                        isSelected ? 'bg-zinc-100' : 'hover:bg-zinc-50'
                      }`}
                    >
                      <td className="whitespace-nowrap px-4 py-3 font-mono font-medium tabular-nums text-zinc-950">
                        #{pr.prNumber}
                      </td>
                      <td className="max-w-xs truncate px-4 py-3 font-medium text-zinc-950">
                        {pr.title}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3 font-mono text-zinc-600">
                        {pr.repoFullName}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3 text-zinc-700">
                        {pr.author}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3">
                        <span
                          className={`inline-block px-2 py-0.5 font-mono text-[10px] font-medium uppercase tracking-wider ${
                            PR_STATUS_STYLES[pr.status] || PR_STATUS_STYLES.PENDING
                          }`}
                        >
                          {pr.status}
                        </span>
                      </td>
                      <td className="whitespace-nowrap px-4 py-3">
                        <div className="flex items-center gap-2">
                          <span className="w-7 font-mono tabular-nums text-zinc-950">
                            {pr.overallRiskScore}
                          </span>
                          <div className="h-1.5 w-14 bg-zinc-200">
                            <div
                              className="h-full bg-zinc-950"
                              style={{
                                width: `${Math.min(100, Math.max(0, pr.overallRiskScore || 0))}%`,
                              }}
                            />
                          </div>
                        </div>
                      </td>
                      <td className="whitespace-nowrap px-4 py-3 text-right font-mono tabular-nums text-zinc-900">
                        {pr.findingsCount}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3 text-right font-mono text-zinc-500">
                        {formatTimestamp(pr.updatedAt)}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {selectedPr && (
        <div
          className="fixed inset-0 z-50 flex justify-end bg-zinc-950/30"
          onClick={() => setSelectedPr(null)}
        >
          <aside
            className="flex h-full w-full max-w-2xl flex-col border-l border-zinc-200 bg-white shadow-2xl"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-start justify-between gap-4 border-b border-zinc-200 px-6 py-4">
              <div className="min-w-0">
                <div className="flex flex-wrap items-center gap-2">
                  <span className="font-mono text-xs text-zinc-500">
                    {selectedPr.repoFullName} #{selectedPr.prNumber}
                  </span>
                  <span
                    className={`px-2 py-0.5 font-mono text-[10px] font-medium uppercase tracking-wider ${
                      PR_STATUS_STYLES[selectedPr.status] || PR_STATUS_STYLES.PENDING
                    }`}
                  >
                    {selectedPr.status}
                  </span>
                  <span className="border border-zinc-300 px-2 py-0.5 font-mono text-[10px] tabular-nums text-zinc-800">
                    RISK {selectedPr.overallRiskScore}/100
                  </span>
                </div>
                <h2 className="mt-1.5 text-sm font-semibold text-zinc-950">
                  {selectedPr.title}
                </h2>
                <p className="mt-0.5 text-xs text-zinc-500">
                  Author: <span className="text-zinc-800">{selectedPr.author}</span> · Updated{' '}
                  {formatTimestamp(selectedPr.updatedAt)}
                </p>
              </div>
              <button
                type="button"
                onClick={() => setSelectedPr(null)}
                aria-label="Close findings drawer"
                className="border border-zinc-200 p-1.5 text-zinc-500 transition-colors hover:border-zinc-950 hover:text-zinc-950"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            <div className="flex-1 overflow-y-auto p-6">
              {findingsError && (
                <div className="mb-4 flex items-center gap-2 border border-zinc-950 bg-zinc-50 px-3.5 py-2.5 text-xs text-zinc-950">
                  <AlertCircle className="h-4 w-4 shrink-0" />
                  <span>{findingsError}</span>
                </div>
              )}

              {findingsLoading ? (
                <div className="border border-zinc-200 p-8 text-center font-mono text-xs text-zinc-500">
                  Loading review findings...
                </div>
              ) : findings.length === 0 ? (
                <div className="flex flex-col items-center justify-center border border-dashed border-zinc-300 px-6 py-12 text-center">
                  <CheckCircle2 className="mb-2 h-6 w-6 text-zinc-700" strokeWidth={1.5} />
                  <div className="text-sm font-medium text-zinc-950">
                    No findings recorded
                  </div>
                  <p className="mt-1 text-xs text-zinc-500">
                    Neither regex patterns nor AI rules flagged issues for this pull request.
                  </p>
                </div>
              ) : (
                <div className="space-y-4">
                  <div className="font-mono text-[11px] uppercase tracking-wider text-zinc-500">
                    {findings.length} Finding{findings.length === 1 ? '' : 's'}
                  </div>

                  {findings.map((finding, index) => {
                    const location = finding.lineNumber
                      ? `${finding.filePath}:${finding.lineNumber}`
                      : finding.filePath;
                    return (
                      <article
                        key={finding.id || `${location}-${index}`}
                        className="border border-zinc-200 bg-white"
                      >
                        <div className="flex flex-wrap items-center justify-between gap-2 border-b border-zinc-200 bg-zinc-50 px-4 py-2.5">
                          <div className="flex min-w-0 items-center gap-2">
                            <FileCode2 className="h-3.5 w-3.5 shrink-0 text-zinc-500" />
                            <span className="truncate font-mono text-xs font-medium text-zinc-950">
                              {location}
                            </span>
                          </div>
                          <div className="flex items-center gap-1.5">
                            <span
                              className={`px-1.5 py-0.5 font-mono text-[10px] font-medium uppercase tracking-wider ${
                                SEVERITY_STYLES[finding.severity] || SEVERITY_STYLES.LOW
                              }`}
                            >
                              {finding.severity}
                            </span>
                            <span className="border border-zinc-300 bg-white px-1.5 py-0.5 font-mono text-[10px] uppercase tracking-wider text-zinc-700">
                              {finding.category}
                            </span>
                            <span className="border border-zinc-300 bg-white px-1.5 py-0.5 font-mono text-[10px] uppercase tracking-wider text-zinc-600">
                              {finding.source}
                            </span>
                          </div>
                        </div>

                        <div className="space-y-3 p-4">
                          <p className="text-xs leading-relaxed text-zinc-800">
                            {finding.description}
                          </p>

                          {finding.suggestedFix && (
                            <div>
                              <div className="mb-1 font-mono text-[10px] uppercase tracking-wider text-zinc-500">
                                Suggested Fix
                              </div>
                              <pre className="overflow-x-auto whitespace-pre-wrap border border-zinc-900 bg-zinc-950 p-3 font-mono text-xs leading-relaxed text-zinc-100">
                                <code>{finding.suggestedFix}</code>
                              </pre>
                            </div>
                          )}
                        </div>
                      </article>
                    );
                  })}
                </div>
              )}
            </div>
          </aside>
        </div>
      )}
    </div>
  );
}
