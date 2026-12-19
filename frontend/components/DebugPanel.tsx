"use client";
import { useState } from "react";
import { QueryDebug } from "@/lib/api";

export default function DebugPanel({ debug }: { debug: QueryDebug }) {
  const [open, setOpen] = useState(false);
  return (
    <div className="mt-3">
      <button
        onClick={() => setOpen((o) => !o)}
        className="btn-ghost text-[12px]"
      >
        <svg
          className="h-3.5 w-3.5"
          fill="none"
          viewBox="0 0 24 24"
          stroke="currentColor"
          strokeWidth={2}
        >
          <path
            strokeLinecap="round"
            strokeLinejoin="round"
            d="M9 12l2 2 4-4m5.618-4.016A11.955 11.955 0 0112 2.944a11.955 11.955 0 01-8.618 3.04A12.02 12.02 0 003 9c0 5.591 3.824 10.29 9 11.622 5.176-1.332 9-6.03 9-11.622 0-1.042-.133-2.052-.382-3.016z"
          />
        </svg>
        {open ? "Hide" : "Show"} authorization trace
      </button>
      {open && (
        <div className="mt-2 rounded-xl border border-border bg-page-bg p-3 text-[12px] animate-fade-in">
          <div className="flex flex-wrap gap-3">
            <div className="flex items-center gap-1.5">
              <span className="inline-block h-2 w-2 rounded-full bg-purple" />
              <span className="text-muted">Candidates:</span>
              <span className="font-semibold text-navy">
                {debug.candidateChunks}
              </span>
            </div>
            <span className="text-border">→</span>
            <div className="flex items-center gap-1.5">
              <span className="inline-block h-2 w-2 rounded-full bg-success" />
              <span className="text-muted">Authorized:</span>
              <span className="font-semibold text-navy">
                {debug.authorizedChunks}
              </span>
            </div>
            <div className="flex items-center gap-1.5">
              <span className="text-muted">Retrieval:</span>
              <span className="font-semibold text-navy">
                {debug.retrievalMillis}ms
              </span>
            </div>
            <div className="flex items-center gap-1.5">
              <span className="text-muted">LLM:</span>
              <span className="font-semibold text-navy">
                {debug.llmMillis}ms
              </span>
            </div>
            {debug.cached && (
              <div className="flex items-center gap-1.5">
                <span className="inline-block h-2 w-2 rounded-full bg-purple" />
                <span className="font-semibold text-purple">
                  Cached (Redis)
                </span>
              </div>
            )}
          </div>
          <p className="mt-1.5 text-[11px] text-muted/60 font-mono">
            {debug.requestId}
          </p>
        </div>
      )}
    </div>
  );
}
