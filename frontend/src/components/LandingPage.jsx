import { AlertCircle, ArrowRight, Github, Shield, X } from 'lucide-react';

const HOW_IT_WORKS_STEPS = [
  {
    step: '01 / Connect',
    description: 'Link your GitHub repository and webhook in one click.',
  },
  {
    step: '02 / Two-Stage Scan',
    description:
      'Stage 1 regex flags secrets and patterns; Stage 2 (gemini-3.5-flash-lite) analyzes the diff for security and logic issues.',
  },
  {
    step: '03 / Automated Review',
    description:
      'CodeGuard AI calculates a 0–100 risk score and posts structured findings with suggested fixes straight to the PR.',
  },
];

const PREVIEW_FINDINGS = [
  {
    severity: 'CRITICAL',
    category: 'SECURITY',
    location: 'backend/routes/testAudit.js:2',
    source: 'REGEX',
    description: 'Potential hardcoded Google or Gemini API key detected.',
  },
  {
    severity: 'HIGH',
    category: 'SECURITY',
    location: 'backend/routes/testAudit.js:2',
    source: 'AI',
    description:
      'Hardcoded API key detected in source code. Move to environment variables.',
  },
  {
    severity: 'CRITICAL',
    category: 'SECURITY',
    location: 'backend/routes/testAudit.js:6',
    source: 'AI',
    description:
      'Use of `eval()` with user-controlled input allows arbitrary code execution.',
  },
];

export default function LandingPage({
  onSignInWithGitHub,
  oauthError,
  onDismissOAuthError,
}) {
  return (
    <div className="flex min-h-screen flex-col bg-white text-zinc-950">
      <header className="border-b border-zinc-200">
        <div className="mx-auto flex h-14 max-w-5xl items-center justify-between px-6">
          <div className="flex items-center gap-2.5">
            <div className="flex h-7 w-7 items-center justify-center bg-zinc-950 text-white">
              <Shield className="h-4 w-4" strokeWidth={1.75} />
            </div>
            <span className="text-sm font-semibold tracking-tight text-zinc-950">
              CodeGuard AI
            </span>
          </div>

          <button
            type="button"
            onClick={onSignInWithGitHub}
            className="inline-flex h-8 items-center gap-2 border border-zinc-950 bg-white px-3 text-xs font-medium text-zinc-950 transition-colors hover:bg-zinc-950 hover:text-white"
          >
            <Github className="h-3.5 w-3.5" />
            <span>Sign in with GitHub</span>
          </button>
        </div>
      </header>

      <main className="flex-1">
        <div className="mx-auto max-w-5xl px-6 py-14 sm:py-16">
          {oauthError && (
            <div className="mb-8 flex items-center justify-between gap-2 border border-zinc-950 bg-zinc-50 px-3.5 py-2.5 text-xs text-zinc-950">
              <div className="flex items-center gap-2">
                <AlertCircle className="h-4 w-4 shrink-0" />
                <span>{oauthError}</span>
              </div>
              <button
                type="button"
                onClick={onDismissOAuthError}
                aria-label="Dismiss authentication error"
                className="p-0.5 text-zinc-500 hover:text-zinc-950"
              >
                <X className="h-3.5 w-3.5" />
              </button>
            </div>
          )}

          <section className="max-w-2xl pb-12">
            <h1 className="text-3xl font-semibold tracking-tight text-zinc-950 sm:text-4xl">
              Automated Pull-Request Security Reviews
            </h1>
            <p className="mt-4 text-sm leading-relaxed text-zinc-600 sm:text-base">
              Connect a GitHub repository to catch hardcoded secrets, injection risks, and logic flaws automatically on every PR using a two-stage regex and Gemini AI pipeline.
            </p>
            <div className="mt-7">
              <button
                type="button"
                onClick={onSignInWithGitHub}
                className="inline-flex h-10 items-center gap-2.5 bg-zinc-950 px-5 text-xs font-medium text-white transition-colors hover:bg-zinc-800"
              >
                <Github className="h-4 w-4" />
                <span>Continue with GitHub</span>
                <ArrowRight className="h-3.5 w-3.5" />
              </button>
            </div>
          </section>

          <section className="border-t border-zinc-200 py-10">
            <div className="grid grid-cols-1 divide-y divide-zinc-200 border border-zinc-200 md:grid-cols-3 md:divide-x md:divide-y-0">
              {HOW_IT_WORKS_STEPS.map((item) => (
                <div key={item.step} className="p-5">
                  <div className="font-mono text-xs font-semibold tracking-tight text-zinc-950">
                    {item.step}
                  </div>
                  <p className="mt-2 text-xs leading-relaxed text-zinc-600">
                    {item.description}
                  </p>
                </div>
              ))}
            </div>
          </section>

          <section className="pt-2">
            <div className="border border-zinc-950 bg-white">
              <div className="flex flex-wrap items-center justify-between gap-2 border-b border-zinc-200 bg-zinc-50 px-5 py-3">
                <span className="font-mono text-xs font-semibold text-zinc-950">
                  CodeGuard AI Review Summary
                </span>
                <span className="font-mono text-[11px] text-zinc-500">
                  github-pr-review-bot
                </span>
              </div>

              <div className="border-b border-zinc-200 px-5 py-3 font-mono text-xs text-zinc-800">
                <div className="flex flex-wrap items-center gap-x-3 gap-y-1.5">
                  <span>
                    Status:{' '}
                    <span className="bg-zinc-950 px-1.5 py-0.5 text-[11px] font-medium text-white">
                      CHANGES_REQUESTED
                    </span>
                  </span>
                  <span className="text-zinc-300">|</span>
                  <span>
                    Risk Score:{' '}
                    <strong className="font-semibold text-zinc-950">100/100</strong>
                  </span>
                  <span className="text-zinc-300">|</span>
                  <span>
                    Total Findings:{' '}
                    <strong className="font-semibold text-zinc-950">3</strong>{' '}
                    <span className="text-zinc-600">(CRITICAL: 2 | HIGH: 1)</span>
                  </span>
                </div>
              </div>

              <div className="divide-y divide-zinc-200">
                {PREVIEW_FINDINGS.map((finding, idx) => (
                  <div
                    key={`${finding.location}-${finding.source}-${idx}`}
                    className="px-5 py-3.5 text-xs"
                  >
                    <div className="flex flex-wrap items-center gap-2 font-mono text-[11px]">
                      <span
                        className={`px-1.5 py-0.5 font-medium ${
                          finding.severity === 'CRITICAL'
                            ? 'bg-zinc-950 text-white'
                            : 'bg-zinc-800 text-white'
                        }`}
                      >
                        [{finding.severity} / {finding.category}]
                      </span>
                      <span className="font-medium text-zinc-950">
                        {finding.location}
                      </span>
                      <span className="border border-zinc-300 px-1.5 py-0.5 text-[10px] text-zinc-600">
                        ({finding.source})
                      </span>
                    </div>
                    <p className="mt-1.5 text-xs text-zinc-700">
                      {finding.description}
                    </p>
                  </div>
                ))}
              </div>
            </div>
          </section>
        </div>
      </main>

      <footer className="border-t border-zinc-200">
        <div className="mx-auto flex h-12 max-w-5xl items-center justify-between px-6 text-xs text-zinc-500">
          <span className="font-mono">CodeGuard AI</span>
          <a
            href="https://github.com/rohit2212kr/CodeGuard-AI"
            target="_blank"
            rel="noreferrer"
            className="font-mono underline-offset-2 transition-colors hover:text-zinc-950 hover:underline"
          >
            github.com/rohit2212kr/CodeGuard-AI
          </a>
        </div>
      </footer>
    </div>
  );
}
