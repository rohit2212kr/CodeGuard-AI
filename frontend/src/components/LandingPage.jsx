import { useEffect, useRef, useState } from 'react';
import {
  AlertCircle,
  ArrowDown,
  ArrowRight,
  Github,
  Loader2,
  Play,
  Shield,
  X,
} from 'lucide-react';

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

const DIFF_SNIPPET = `// line 2: hardcoded API key
const API_KEY = "AIzaSyD...REDACTED_EXAMPLE_KEY";
// line 6: unsafe eval on user input
const result = eval(req.query.q);`;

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
  const [activeTab, setActiveTab] = useState('review');
  const [isScanning, setIsScanning] = useState(false);
  const reviewPreviewRef = useRef(null);
  const scanTimerRef = useRef(null);

  useEffect(() => {
    return () => {
      if (scanTimerRef.current) {
        clearTimeout(scanTimerRef.current);
      }
    };
  }, []);

  const handleScrollToDemo = () => {
    reviewPreviewRef.current?.scrollIntoView({
      behavior: 'smooth',
      block: 'start',
    });
  };

  const handleSelectTab = (tab) => {
    if (scanTimerRef.current) {
      clearTimeout(scanTimerRef.current);
      scanTimerRef.current = null;
    }
    setIsScanning(false);
    setActiveTab(tab);
  };

  const handleSimulateScan = () => {
    if (isScanning) return;
    setIsScanning(true);
    if (scanTimerRef.current) {
      clearTimeout(scanTimerRef.current);
    }
    scanTimerRef.current = setTimeout(() => {
      scanTimerRef.current = null;
      setIsScanning(false);
      setActiveTab('review');
    }, 600);
  };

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
        <div className="mx-auto max-w-5xl px-6 py-12 sm:py-14">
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

          <section className="max-w-2xl pb-10">
            <h1 className="text-3xl font-semibold tracking-tight text-zinc-950 sm:text-4xl">
              Automated Pull-Request Security Reviews
            </h1>
            <p className="mt-4 text-sm leading-relaxed text-zinc-600 sm:text-base">
              Connect a GitHub repository to catch hardcoded secrets, injection risks, and logic flaws automatically on every PR using a two-stage regex and Gemini AI pipeline.
            </p>
            <div className="mt-7 flex flex-wrap items-center gap-3">
              <button
                type="button"
                onClick={onSignInWithGitHub}
                className="inline-flex h-10 items-center gap-2.5 bg-zinc-950 px-5 text-xs font-medium text-white transition-colors hover:bg-zinc-800"
              >
                <Github className="h-4 w-4" />
                <span>Continue with GitHub</span>
                <ArrowRight className="h-3.5 w-3.5" />
              </button>

              <button
                type="button"
                onClick={handleScrollToDemo}
                className="inline-flex h-10 items-center gap-2 border border-zinc-300 bg-white px-4 text-xs font-medium text-zinc-700 transition-colors hover:border-zinc-950 hover:text-zinc-950"
              >
                <span>Try Interactive Demo</span>
                <ArrowDown className="h-3.5 w-3.5" />
              </button>
            </div>
          </section>

          <section
            aria-label="Architecture and verification stack"
            className="border-t border-zinc-200 py-3.5"
          >
            <p className="overflow-x-auto whitespace-nowrap font-mono text-[11px] tracking-tight text-zinc-600">
              Java 21 · Spring Boot 3.4 · MySQL (TiDB Cloud) · Gemini 3.5 Flash-Lite · 66 Automated Tests · React 18
            </p>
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

          <section
            id="review-preview"
            ref={reviewPreviewRef}
            className="scroll-mt-6 pt-2"
          >
            <div className="mb-3 font-mono text-[11px] font-medium uppercase tracking-widest text-zinc-500">
              SAMPLE OUTPUT · EXAMPLE PR REVIEW
            </div>

            <div className="border border-zinc-950 bg-white">
              <div className="flex flex-wrap items-center justify-between gap-2 border-b border-zinc-200 bg-zinc-50 px-5 py-2.5">
                <div
                  role="tablist"
                  aria-label="Interactive review demo views"
                  className="inline-flex border border-zinc-200 bg-white p-0.5"
                >
                  <button
                    type="button"
                    role="tab"
                    aria-selected={!isScanning && activeTab === 'diff'}
                    onClick={() => handleSelectTab('diff')}
                    className={`px-2.5 py-1 font-mono text-xs transition-colors ${
                      !isScanning && activeTab === 'diff'
                        ? 'bg-zinc-950 font-medium text-white'
                        : 'text-zinc-600 hover:text-zinc-950'
                    }`}
                  >
                    Inspect PR Diff
                  </button>
                  <button
                    type="button"
                    role="tab"
                    aria-selected={!isScanning && activeTab === 'review'}
                    onClick={() => handleSelectTab('review')}
                    className={`px-2.5 py-1 font-mono text-xs transition-colors ${
                      !isScanning && activeTab === 'review'
                        ? 'bg-zinc-950 font-medium text-white'
                        : 'text-zinc-600 hover:text-zinc-950'
                    }`}
                  >
                    CodeGuard Review
                  </button>
                </div>

                <button
                  type="button"
                  onClick={handleSimulateScan}
                  disabled={isScanning}
                  className="inline-flex items-center gap-1.5 border border-zinc-950 bg-white px-2.5 py-1 font-mono text-[11px] font-medium text-zinc-950 transition-colors hover:bg-zinc-950 hover:text-white disabled:cursor-not-allowed disabled:opacity-60"
                >
                  {isScanning ? (
                    <Loader2 className="h-3 w-3 animate-spin" />
                  ) : (
                    <Play className="h-3 w-3" />
                  )}
                  <span>{isScanning ? 'Scanning...' : 'Simulate Scan'}</span>
                </button>
              </div>

              {isScanning ? (
                <div className="flex flex-col items-start justify-center gap-2 px-5 py-12 font-mono">
                  <div className="flex items-center gap-2 text-xs font-medium text-zinc-950">
                    <Loader2 className="h-3.5 w-3.5 animate-spin" />
                    <span>Stage 1 Regex → Stage 2 Gemini 3.5 Flash-Lite...</span>
                  </div>
                  <p className="text-[11px] text-zinc-500">
                    Analyzing backend/routes/testAudit.js against security rules and scoring risk
                  </p>
                </div>
              ) : activeTab === 'diff' ? (
                <div>
                  <div className="flex flex-wrap items-center justify-between gap-2 border-b border-zinc-200 px-5 py-2.5 font-mono text-xs">
                    <span className="font-medium text-zinc-950">
                      backend/routes/testAudit.js
                    </span>
                    <span className="text-[11px] text-zinc-500">
                      PR diff preview
                    </span>
                  </div>
                  <div className="p-5">
                    <pre className="overflow-x-auto border border-zinc-900 bg-zinc-950 p-4 font-mono text-xs leading-relaxed text-zinc-100">
                      <code>{DIFF_SNIPPET}</code>
                    </pre>
                  </div>
                </div>
              ) : (
                <div>
                  <div className="flex flex-wrap items-center justify-between gap-2 border-b border-zinc-200 px-5 py-2.5">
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
              )}
            </div>

            <div className="mt-3 flex justify-end">
              <a
                href="https://github.com/rohit2212kr/API-Explorer/pull/1"
                target="_blank"
                rel="noopener noreferrer"
                className="font-mono text-xs text-zinc-600 underline-offset-4 transition-colors hover:text-zinc-950 hover:underline"
              >
                View live bot comment on GitHub (PR #1) ↗
              </a>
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
