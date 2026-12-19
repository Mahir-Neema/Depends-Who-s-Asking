"use client";
import { useEffect, useRef, useState } from "react";
import { api, ChatTurn, getCurrentUserId, QueryResult } from "@/lib/api";
import DebugPanel from "@/components/DebugPanel";
import MarkdownMessage from "@/components/MarkdownMessage";
import Navbar from "@/components/Navbar";

interface Turn {
  question: string;
  result?: QueryResult;
  error?: string;
}

const CHAT_KEY_PREFIX = "securerag.chat.";

function chatStorageKey(userId: string): string {
  return `${CHAT_KEY_PREFIX}${userId}`;
}

function loadSavedTurns(userId: string): Turn[] {
  if (typeof window === "undefined" || !userId) return [];
  try {
    const raw = localStorage.getItem(chatStorageKey(userId));
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

function saveTurns(userId: string, turns: Turn[]): void {
  if (typeof window === "undefined" || !userId) return;
  try {
    const completed = turns.filter((t) => t.result || t.error);
    if (completed.length === 0) {
      localStorage.removeItem(chatStorageKey(userId));
    } else {
      localStorage.setItem(chatStorageKey(userId), JSON.stringify(completed));
    }
  } catch {
    // ignore storage quota errors
  }
}

function formatError(err: unknown): string {
  const raw = err instanceof Error ? err.message : String(err);
  const match = raw.match(/^\d+:\s*(\{.*\})$/);
  if (match) {
    try {
      const body = JSON.parse(match[1]);
      return body.message || `${body.status ?? ""} ${body.error ?? raw}`.trim();
    } catch {
      return raw;
    }
  }
  return raw;
}

const isNoAccess = (answer: string) =>
  answer.includes("I couldn't find an answer in the documents you have access to.") ||
  answer.includes("I do not have access to that information.");

export default function ChatPage() {
  const [turns, setTurns] = useState<Turn[]>([]);
  const [question, setQuestion] = useState("");
  const [busy, setBusy] = useState(false);
  const [userId, setUserId] = useState("");
  const [hydratedUser, setHydratedUser] = useState("");
  const bottomRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    const sync = () => {
      const uid = getCurrentUserId();
      setUserId(uid);
      if (uid) {
        setTurns(loadSavedTurns(uid));
        setHydratedUser(uid);
      }
    };
    sync();
    window.addEventListener("securerag-user-changed", sync);
    return () => window.removeEventListener("securerag-user-changed", sync);
  }, []);

  useEffect(() => {
    if (userId && hydratedUser === userId) {
      saveTurns(userId, turns);
    }
  }, [turns, userId, hydratedUser]);

  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: "smooth" });
  }, [turns.length, busy]);

  function clearChat() {
    if (busy) return;
    setTurns([]);
    if (userId) {
      try {
        localStorage.removeItem(chatStorageKey(userId));
      } catch {
        // ignore
      }
    }
  }

  async function submitQuestion(text: string) {
    const q = text.trim();
    if (!q || busy) return;

    const history: ChatTurn[] = turns
      .filter((t) => t.result && !isNoAccess(t.result.answer))
      .slice(-6)
      .map((t) => ({ question: t.question, answer: t.result!.answer }));

    setQuestion("");
    setBusy(true);
    setTurns((t) => [...t, { question: q }]);
    const patchLast = (patch: Partial<Turn>) =>
      setTurns((t) =>
        t.map((turn, i) => (i === t.length - 1 ? { ...turn, ...patch } : turn)),
      );
    try {
      patchLast({ result: await api.query(q, history) });
    } catch (err) {
      patchLast({ error: formatError(err) });
    } finally {
      setBusy(false);
    }
  }

  async function ask(e: React.FormEvent) {
    e.preventDefault();
    await submitQuestion(question);
  }

  return (
    <div className="flex min-h-screen flex-col bg-page-bg">
      <Navbar />

      <div className="mx-auto w-full max-w-[800px] flex-1 px-5 py-8">
        {turns.length === 0 ? (
          /* Empty state */
          <div className="flex flex-col items-center justify-center py-32 text-center">
            <div className="mb-6 flex h-16 w-16 items-center justify-center rounded-2xl gradient-purple text-white shadow-lg shadow-purple/20">
              <svg className="h-8 w-8" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={1.5}>
                <path strokeLinecap="round" strokeLinejoin="round" d="M9.813 15.904L9 18.75l-.813-2.846a4.5 4.5 0 00-3.09-3.09L2.25 12l2.846-.813a4.5 4.5 0 003.09-3.09L9 5.25l.813 2.846a4.5 4.5 0 003.09 3.09L15.75 12l-2.846.813a4.5 4.5 0 00-3.09 3.09zM18.259 8.715L18 9.75l-.259-1.035a3.375 3.375 0 00-2.455-2.456L14.25 6l1.036-.259a3.375 3.375 0 002.455-2.456L18 2.25l.259 1.035a3.375 3.375 0 002.455 2.456L21.75 6l-1.036.259a3.375 3.375 0 00-2.455 2.456z" />
              </svg>
            </div>
            <h2 className="text-2xl font-bold tracking-tight text-navy">
              Ask anything about your documents
            </h2>
            <p className="mt-2 max-w-md text-[14px] text-muted">
              SecureRAG will only retrieve information from documents you have
              permission to access. Follow-up questions remember your current session.
            </p>
            <div className="mt-8 flex flex-wrap justify-center gap-2">
              {[
                "What is our Q3 revenue?",
                "What are the Q4 engineering priorities?",
                "Summarize the financial outlook",
              ].map((suggestion) => (
                <button
                  key={suggestion}
                  onClick={() => submitQuestion(suggestion)}
                  className="rounded-full border border-border bg-card px-4 py-2 text-[13px] text-muted transition-all hover:border-purple-light hover:text-navy"
                >
                  {suggestion}
                </button>
              ))}
            </div>
            {userId && (
              <p className="mt-5 text-[12px] text-muted">
                Chatting as <span className="font-semibold text-navy">{userId}</span>
              </p>
            )}
          </div>
        ) : (
          /* Chat turns */
          <div className="space-y-6 pb-32">
            <div className="flex items-center justify-between border-b border-border/60 pb-3">
              <div className="flex items-center gap-2 text-[12px] text-muted">
                <span>
                  Saved locally for <span className="font-semibold text-navy">{userId}</span>
                </span>
                <span>&bull;</span>
                <span>{turns.length} message{turns.length !== 1 ? "s" : ""}</span>
              </div>
              <button
                type="button"
                onClick={clearChat}
                disabled={busy}
                className="rounded-lg px-2.5 py-1 text-[12px] font-medium text-muted transition-colors hover:bg-card hover:text-error disabled:opacity-50"
              >
                Clear chat
              </button>
            </div>

            {turns.map((t, i) => (
              <div key={i} className="animate-fade-in-up">
                {/* User question */}
                <div className="flex justify-end">
                  <div className="max-w-[85%] rounded-2xl rounded-br-md bg-navy px-5 py-3 text-[14px] leading-relaxed text-white">
                    {t.question}
                  </div>
                </div>

                {/* Answer */}
                <div className="mt-3 flex justify-start">
                  <div className="w-full max-w-[92%]">
                    {t.error && (
                      <div className="rounded-2xl border border-error/20 bg-error/5 px-5 py-3 text-[13px] text-error">
                        {t.error}
                      </div>
                    )}
                    {t.result && (
                      <div className="rounded-2xl border border-border bg-card px-6 py-5 shadow-sm">
                        {/* Answer markdown */}
                        <MarkdownMessage content={t.result.answer} />

                        {/* Sources */}
                        {t.result.sources.length > 0 && !isNoAccess(t.result.answer) && (
                          <div className="mt-4 flex flex-wrap items-center gap-2">
                            <span className="text-[11px] font-semibold uppercase tracking-wider text-muted">
                              Sources
                            </span>
                            {t.result.sources.map((s) => (
                              <span
                                key={s.documentId}
                                className="badge badge-auth text-[10px]"
                              >
                                <svg className="mr-1 h-3 w-3" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={2}>
                                  <path strokeLinecap="round" strokeLinejoin="round" d="M19.5 14.25v-2.625a3.375 3.375 0 00-3.375-3.375h-1.5A1.125 1.125 0 0113.5 7.125v-1.5a3.375 3.375 0 00-3.375-3.375H8.25m0 12.75h7.5m-7.5 3H12M10.5 2.25H5.625c-.621 0-1.125.504-1.125 1.125v17.25c0 .621.504 1.125 1.125 1.125h12.75c.621 0 1.125-.504 1.125-1.125V11.25a9 9 0 00-9-9z" />
                                </svg>
                                {s.documentName}
                              </span>
                            ))}
                          </div>
                        )}

                        {/* No access indicator */}
                        {isNoAccess(t.result.answer) && (
                          <div className="mt-3 flex items-center gap-2">
                            <span className="badge badge-blocked text-[10px]">
                              <svg className="mr-1 h-3 w-3" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={2}>
                                <path strokeLinecap="round" strokeLinejoin="round" d="M16.5 10.5V6.75a4.5 4.5 0 10-9 0v3.75m-.75 11.25h10.5a2.25 2.25 0 002.25-2.25v-6.75a2.25 2.25 0 00-2.25-2.25H6.75a2.25 2.25 0 00-2.25 2.25v6.75a2.25 2.25 0 002.25 2.25z" />
                              </svg>
                              Access Restricted
                            </span>
                          </div>
                        )}

                        {/* Debug */}
                        <DebugPanel debug={t.result.debug} />
                      </div>
                    )}
                    {!t.result && !t.error && (
                      <div className="flex items-center gap-3 rounded-2xl border border-border bg-card px-5 py-4">
                        <div className="flex gap-1">
                          <span className="h-2 w-2 animate-bounce rounded-full bg-purple [animation-delay:0ms]" />
                          <span className="h-2 w-2 animate-bounce rounded-full bg-purple [animation-delay:150ms]" />
                          <span className="h-2 w-2 animate-bounce rounded-full bg-purple [animation-delay:300ms]" />
                        </div>
                        <span className="text-[13px] text-muted">
                          Authorizing and retrieving…
                        </span>
                      </div>
                    )}
                  </div>
                </div>
              </div>
            ))}
            <div ref={bottomRef} />
          </div>
        )}
      </div>

      {/* Input bar — sticky at bottom */}
      <div className="sticky bottom-0 border-t border-border/70 bg-card/80 backdrop-blur-xl">
        <form
          onSubmit={ask}
          className="mx-auto flex max-w-[800px] items-center gap-3 px-5 py-4"
        >
          <input
            value={question}
            onChange={(e) => setQuestion(e.target.value)}
            placeholder="Ask a question or follow-up (e.g. 'give me in table format')…"
            className="input-field flex-1"
          />
          <button
            type="submit"
            disabled={busy || !question.trim()}
            className="btn-primary"
          >
            <svg className="h-4 w-4" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={2}>
              <path strokeLinecap="round" strokeLinejoin="round" d="M6 12L3.269 3.126A59.768 59.768 0 0121.485 12 59.77 59.77 0 013.27 20.876L5.999 12zm0 0h7.5" />
            </svg>
            Ask
          </button>
        </form>
      </div>
    </div>
  );
}
