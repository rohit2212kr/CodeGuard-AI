import { useCallback, useEffect, useState } from 'react';
import {
  AlertCircle,
  Plus,
  RefreshCw,
  SlidersHorizontal,
  Trash2,
} from 'lucide-react';
import {
  createTeamRule,
  deleteTeamRule,
  getTeamRules,
  toggleTeamRule,
} from '../api/client';
import { SEVERITY_STYLES, formatTimestamp } from '../utils/format';

const SEVERITIES = ['CRITICAL', 'HIGH', 'MEDIUM', 'LOW'];

export default function TeamRulesView({ repositories, onGoToRepositories }) {
  const [selectedRepoId, setSelectedRepoId] = useState('');
  const [rules, setRules] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const [ruleText, setRuleText] = useState('');
  const [severity, setSeverity] = useState('HIGH');
  const [isEnabled, setIsEnabled] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [busyRuleId, setBusyRuleId] = useState(null);

  useEffect(() => {
    if (repositories.length === 0) {
      setSelectedRepoId('');
      setRules([]);
      return;
    }
    if (!selectedRepoId || !repositories.some((r) => r.id === selectedRepoId)) {
      setSelectedRepoId(repositories[0].id);
    }
  }, [repositories, selectedRepoId]);

  const loadRules = useCallback(
    async (signal) => {
      if (!selectedRepoId) {
        setRules([]);
        return;
      }
      setLoading(true);
      setError('');
      try {
        const data = await getTeamRules(selectedRepoId, signal);
        setRules(Array.isArray(data) ? data : []);
      } catch (err) {
        if (err?.name !== 'AbortError') {
          setError(err.message || 'Failed to load team rules.');
        }
      } finally {
        setLoading(false);
      }
    },
    [selectedRepoId]
  );

  useEffect(() => {
    const controller = new AbortController();
    loadRules(controller.signal);
    return () => controller.abort();
  }, [loadRules]);

  const handleCreateRule = async (e) => {
    e.preventDefault();
    if (!selectedRepoId) {
      return;
    }
    if (!ruleText.trim()) {
      setError('Rule description must not be blank.');
      return;
    }

    setSubmitting(true);
    setError('');
    try {
      const created = await createTeamRule(selectedRepoId, {
        ruleText: ruleText.trim(),
        severity,
        isEnabled,
      });
      setRules((prev) => [...prev, created]);
      setRuleText('');
      setSeverity('HIGH');
      setIsEnabled(true);
    } catch (err) {
      setError(err.message || 'Failed to create team rule.');
    } finally {
      setSubmitting(false);
    }
  };

  const handleToggleRule = async (ruleId) => {
    setBusyRuleId(ruleId);
    setError('');
    try {
      const updated = await toggleTeamRule(ruleId);
      setRules((prev) => prev.map((r) => (r.id === ruleId ? updated : r)));
    } catch (err) {
      setError(err.message || 'Failed to update rule status.');
    } finally {
      setBusyRuleId(null);
    }
  };

  const handleDeleteRule = async (ruleId) => {
    setBusyRuleId(ruleId);
    setError('');
    try {
      await deleteTeamRule(ruleId);
      setRules((prev) => prev.filter((r) => r.id !== ruleId));
    } catch (err) {
      setError(err.message || 'Failed to delete team rule.');
    } finally {
      setBusyRuleId(null);
    }
  };

  return (
    <div className="flex flex-1 flex-col">
      <header className="flex flex-wrap items-center justify-between gap-3 border-b border-zinc-200 px-6 py-4">
        <div>
          <h1 className="text-base font-semibold tracking-tight text-zinc-950">
            Team Rules
          </h1>
          <p className="text-xs text-zinc-500">
            Custom engineering standards injected into Gemini AI pull request reviews.
          </p>
        </div>

        {repositories.length > 0 && (
          <div className="flex items-center gap-2">
            <select
              aria-label="Select repository for team rules"
              value={selectedRepoId}
              onChange={(e) => setSelectedRepoId(e.target.value)}
              className="h-8 border border-zinc-300 bg-white px-2.5 font-mono text-xs text-zinc-950 focus:border-zinc-950 focus:outline-none"
            >
              {repositories.map((repo) => (
                <option key={repo.id} value={repo.id}>
                  {repo.fullName}
                </option>
              ))}
            </select>

            <button
              type="button"
              onClick={() => loadRules()}
              disabled={loading}
              className="inline-flex h-8 items-center gap-1.5 border border-zinc-300 bg-white px-3 text-xs font-medium text-zinc-900 transition-colors hover:border-zinc-950 disabled:opacity-50"
            >
              <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
              <span>Refresh</span>
            </button>
          </div>
        )}
      </header>

      <div className="flex-1 space-y-6 p-6">
        {error && (
          <div className="flex items-center gap-2 border border-zinc-950 bg-zinc-50 px-3.5 py-2.5 text-xs text-zinc-950">
            <AlertCircle className="h-4 w-4 shrink-0" />
            <span>{error}</span>
          </div>
        )}

        {repositories.length === 0 ? (
          <div className="flex flex-col items-center justify-center border border-dashed border-zinc-300 px-6 py-14 text-center">
            <SlidersHorizontal className="mb-2 h-6 w-6 text-zinc-400" strokeWidth={1.5} />
            <div className="text-sm font-medium text-zinc-950">
              Connect a repository first
            </div>
            <p className="mt-1 max-w-md text-xs text-zinc-500">
              Team rules are scoped per repository. Connect a GitHub repository before adding review rules.
            </p>
            <button
              type="button"
              onClick={onGoToRepositories}
              className="mt-4 h-8 bg-zinc-950 px-3 text-xs font-medium text-white hover:bg-zinc-800"
            >
              Go to Repositories
            </button>
          </div>
        ) : (
          <>
            <form
              onSubmit={handleCreateRule}
              className="border border-zinc-200 bg-zinc-50 p-4"
            >
              <div className="mb-3 font-mono text-[11px] uppercase tracking-wider text-zinc-500">
                Add Custom Rule
              </div>
              <div className="flex flex-col gap-3 sm:flex-row sm:items-center">
                <input
                  type="text"
                  required
                  placeholder="e.g., Reject raw JDBC queries outside repository layer"
                  value={ruleText}
                  onChange={(e) => setRuleText(e.target.value)}
                  className="h-9 flex-1 border border-zinc-300 bg-white px-3 text-xs text-zinc-950 focus:border-zinc-950 focus:outline-none"
                />

                <select
                  aria-label="Rule severity"
                  value={severity}
                  onChange={(e) => setSeverity(e.target.value)}
                  className="h-9 border border-zinc-300 bg-white px-2.5 font-mono text-xs text-zinc-950 focus:border-zinc-950 focus:outline-none"
                >
                  {SEVERITIES.map((sev) => (
                    <option key={sev} value={sev}>
                      {sev}
                    </option>
                  ))}
                </select>

                <label className="flex cursor-pointer items-center gap-2 whitespace-nowrap px-1 text-xs text-zinc-700">
                  <input
                    type="checkbox"
                    checked={isEnabled}
                    onChange={(e) => setIsEnabled(e.target.checked)}
                    className="h-3.5 w-3.5 accent-zinc-950"
                  />
                  <span>Enabled</span>
                </label>

                <button
                  type="submit"
                  disabled={submitting}
                  className="inline-flex h-9 items-center justify-center gap-1.5 bg-zinc-950 px-4 text-xs font-medium text-white transition-colors hover:bg-zinc-800 disabled:opacity-50"
                >
                  <Plus className="h-3.5 w-3.5" />
                  <span>{submitting ? 'Adding...' : 'Add Rule'}</span>
                </button>
              </div>
            </form>

            {loading && rules.length === 0 ? (
              <div className="border border-zinc-200 p-8 text-center font-mono text-xs text-zinc-500">
                Loading team rules...
              </div>
            ) : rules.length === 0 ? (
              <div className="border border-dashed border-zinc-300 px-6 py-12 text-center">
                <div className="text-sm font-medium text-zinc-950">
                  No rules configured for this repository
                </div>
                <p className="mt-1 text-xs text-zinc-500">
                  Add a custom rule above to enforce project-specific standards during AI reviews.
                </p>
              </div>
            ) : (
              <div className="divide-y divide-zinc-200 border border-zinc-200">
                {rules.map((rule) => {
                  const busy = busyRuleId === rule.id;
                  return (
                    <div
                      key={rule.id}
                      className="flex flex-col justify-between gap-3 px-4 py-3.5 sm:flex-row sm:items-center"
                    >
                      <div className="min-w-0 space-y-1">
                        <div className="flex flex-wrap items-center gap-2">
                          <span
                            className={`px-1.5 py-0.5 font-mono text-[10px] font-medium uppercase tracking-wider ${
                              SEVERITY_STYLES[rule.severity] || SEVERITY_STYLES.LOW
                            }`}
                          >
                            {rule.severity}
                          </span>
                          <span className="font-mono text-[11px] text-zinc-400">
                            {formatTimestamp(rule.createdAt)}
                          </span>
                        </div>
                        <p
                          className={`text-xs ${
                            rule.isEnabled
                              ? 'text-zinc-950'
                              : 'text-zinc-400 line-through'
                          }`}
                        >
                          {rule.ruleText || rule.ruleName}
                        </p>
                      </div>

                      <div className="flex shrink-0 items-center gap-2">
                        <button
                          type="button"
                          onClick={() => handleToggleRule(rule.id)}
                          disabled={busy}
                          className={`border px-2.5 py-1 font-mono text-[11px] uppercase tracking-wider transition-colors disabled:opacity-50 ${
                            rule.isEnabled
                              ? 'border-zinc-950 bg-zinc-950 text-white hover:bg-zinc-800'
                              : 'border-zinc-300 bg-white text-zinc-600 hover:border-zinc-950 hover:text-zinc-950'
                          }`}
                        >
                          {rule.isEnabled ? 'Enabled' : 'Disabled'}
                        </button>

                        <button
                          type="button"
                          onClick={() => handleDeleteRule(rule.id)}
                          disabled={busy}
                          aria-label={`Delete rule ${rule.ruleName}`}
                          className="border border-zinc-200 p-1.5 text-zinc-500 transition-colors hover:border-zinc-950 hover:text-zinc-950 disabled:opacity-50"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </>
        )}
      </div>
    </div>
  );
}
