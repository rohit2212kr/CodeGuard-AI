const API_BASE_URL = (
  import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api'
).replace(/\/+$/, '');

export class ApiError extends Error {
  constructor(message, status, details = null) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.details = details;
  }
}

async function request(path, options = {}) {
  const { headers = {}, ...rest } = options;
  let response;

  try {
    response = await fetch(`${API_BASE_URL}${path}`, {
      ...rest,
      headers: {
        'Content-Type': 'application/json',
        ...headers,
      },
    });
  } catch (networkErr) {
    if (networkErr?.name === 'AbortError') {
      throw networkErr;
    }
    throw new ApiError(
      `Unable to reach CodeGuard API (${API_BASE_URL}). Verify the backend is running.`,
      0,
      networkErr
    );
  }

  if (response.status === 204) {
    return null;
  }

  const text = await response.text();
  let data = null;
  if (text) {
    try {
      data = JSON.parse(text);
    } catch {
      data = text;
    }
  }

  if (!response.ok) {
    const message =
      (data && typeof data === 'object' && (data.message || data.error)) ||
      `Request failed with HTTP ${response.status}`;
    throw new ApiError(message, response.status, data);
  }

  return data;
}

export function getGitHubLoginUrl() {
  return `${API_BASE_URL}/auth/github/login`;
}

export function getGitHubAuthStatus(signal) {
  return request('/auth/github/status', { method: 'GET', signal });
}

export function getGitHubRepos(signal) {
  return request('/github/repos', { method: 'GET', signal });
}

export function connectGitHubRepo(fullName) {
  return request('/github/repos/connect', {
    method: 'POST',
    body: JSON.stringify({ fullName }),
  });
}

export function checkHealth(signal) {
  return request('/health', { method: 'GET', signal });
}

export function getPullRequests(repoId, signal) {
  const query = repoId ? `?repoId=${encodeURIComponent(repoId)}` : '';
  return request(`/pull-requests${query}`, { method: 'GET', signal });
}

export function getPullRequestFindings(prId, signal) {
  return request(`/pull-requests/${encodeURIComponent(prId)}/findings`, {
    method: 'GET',
    signal,
  });
}

export function getRepositories(signal) {
  return request('/repositories', { method: 'GET', signal });
}

export function createRepository(payload) {
  return request('/repositories', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function toggleRepository(id) {
  return request(`/repositories/${encodeURIComponent(id)}/toggle`, {
    method: 'PATCH',
  });
}

export function getTeamRules(repoId, signal) {
  return request(`/repositories/${encodeURIComponent(repoId)}/rules`, {
    method: 'GET',
    signal,
  });
}

export function createTeamRule(repoId, payload) {
  return request(`/repositories/${encodeURIComponent(repoId)}/rules`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function toggleTeamRule(ruleId) {
  return request(`/rules/${encodeURIComponent(ruleId)}/toggle`, {
    method: 'PATCH',
  });
}

export function deleteTeamRule(ruleId) {
  return request(`/rules/${encodeURIComponent(ruleId)}`, {
    method: 'DELETE',
  });
}
