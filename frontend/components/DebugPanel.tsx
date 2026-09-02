"use client";
import { useState } from "react";
import { QueryDebug } from "@/lib/api";

export default function DebugPanel({ debug }: { debug: QueryDebug }) {
  const [open, setOpen] = useState(false);
  return (
    <div className="mt-2 text-xs text-gray-500">
      <button onClick={() => setOpen((o) => !o)} className="underline">
        {open ? "Hide" : "Show"} authorization debug
      </button>
      {open && (
        <p className="mt-1">
          {debug.candidateChunks} vector candidates → {debug.authorizedChunks}{" "}
          authorized chunks · retrieval {debug.retrievalMillis}ms · LLM{" "}
          {debug.llmMillis}ms · request {debug.requestId}
        </p>
      )}
    </div>
  );
}
