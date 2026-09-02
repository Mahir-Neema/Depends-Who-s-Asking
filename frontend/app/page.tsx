"use client";
import { useState } from "react";
import { api, QueryResult } from "@/lib/api";
import UserSwitcher from "@/components/UserSwitcher";
import DebugPanel from "@/components/DebugPanel";

interface Turn {
  question: string;
  result?: QueryResult;
  error?: string;
}

export default function ChatPage() {
  const [turns, setTurns] = useState<Turn[]>([]);
  const [question, setQuestion] = useState("");
  const [busy, setBusy] = useState(false);

  async function ask(e: React.FormEvent) {
    e.preventDefault();
    const q = question.trim();
    if (!q || busy) return;
    setQuestion("");
    setBusy(true);
    setTurns((t) => [...t, { question: q }]);
    const patchLast = (patch: Partial<Turn>) =>
      setTurns((t) =>
        t.map((turn, i) => (i === t.length - 1 ? { ...turn, ...patch } : turn)),
      );
    try {
      patchLast({ result: await api.query(q) });
    } catch (err) {
      patchLast({ error: String(err) });
    } finally {
      setBusy(false);
    }
  }

  return (
    <main className="mx-auto max-w-3xl p-6">
      <div className="mb-6 flex items-center justify-between">
        <h1 className="text-xl font-semibold">SecureRAG</h1>
        <div className="flex items-center gap-4">
          <a href="/admin" className="text-sm text-blue-600 underline">
            Admin
          </a>
          <UserSwitcher />
        </div>
      </div>

      <div className="space-y-6">
        {turns.map((t, i) => (
          <div key={i}>
            <p className="font-medium">You: {t.question}</p>
            {t.error && <p className="text-sm text-red-600">{t.error}</p>}
            {t.result && (
              <div className="mt-2 rounded border p-3">
                <p className="whitespace-pre-wrap">{t.result.answer}</p>
                {t.result.sources.length > 0 && (
                  <p className="mt-2 text-sm text-gray-600">
                    Sources:{" "}
                    {t.result.sources.map((s) => s.documentName).join(", ")}
                  </p>
                )}
                <DebugPanel debug={t.result.debug} />
              </div>
            )}
            {!t.result && !t.error && (
              <p className="text-sm text-gray-400">Thinking…</p>
            )}
          </div>
        ))}
      </div>

      <form onSubmit={ask} className="mt-8 flex gap-2">
        <input
          value={question}
          onChange={(e) => setQuestion(e.target.value)}
          placeholder="Ask a question…"
          className="flex-1 rounded border px-3 py-2"
        />
        <button
          disabled={busy}
          className="rounded bg-blue-600 px-4 py-2 text-white disabled:opacity-50"
        >
          Ask
        </button>
      </form>
    </main>
  );
}
