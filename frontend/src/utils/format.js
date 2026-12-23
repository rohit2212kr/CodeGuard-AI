export const PR_STATUS_STYLES = {
  CHANGES_REQUESTED: 'bg-zinc-950 text-white border border-zinc-950',
  PASSED: 'bg-white text-zinc-900 border border-zinc-300',
  PENDING: 'bg-zinc-100 text-zinc-700 border border-dashed border-zinc-400',
};

export const SEVERITY_STYLES = {
  CRITICAL: 'bg-zinc-950 text-white border border-zinc-950',
  HIGH: 'bg-zinc-800 text-white border border-zinc-800',
  MEDIUM: 'bg-zinc-200 text-zinc-900 border border-zinc-300',
  LOW: 'bg-white text-zinc-600 border border-zinc-300',
};

export function formatTimestamp(isoString) {
  if (!isoString) {
    return '—';
  }
  const date = new Date(isoString);
  if (Number.isNaN(date.getTime())) {
    return '—';
  }
  return new Intl.DateTimeFormat('en-US', {
    month: 'short',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).format(date);
}
