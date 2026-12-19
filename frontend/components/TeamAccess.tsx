"use client";
import { useCallback, useEffect, useState } from "react";
import { api, Doc, PermissionRow } from "@/lib/api";
import { containerSubject, subjectLabel } from "@/lib/subjects";

const LEVELS = ["VIEWER", "EDITOR", "OWNER"] as const;

export default function TeamAccess({ doc }: { doc: Doc }) {
  const [rows, setRows] = useState<PermissionRow[]>([]);
  const [kind, setKind] = useState<"group" | "project">("group");
  const [id, setId] = useState("");
  const [level, setLevel] = useState<string>("VIEWER");
  const [error, setError] = useState("");

  const refresh = useCallback(() => {
    api
      .permissionsFor(doc.id)
      .then((r) => {
        setRows(r.filter((row) => row.userId === null));
        setError("");
      })
      .catch((e) => {
        const msg = String(e);
        setError(msg.startsWith("Error: 403:") || msg.startsWith("403:")
          ? "Only admins or the document owner can manage team access."
          : msg);
      });
  }, [doc.id]);

  useEffect(() => {
    refresh();
  }, [refresh]);

  async function add(e: React.FormEvent) {
    e.preventDefault();
    if (!id.trim()) return;
    try {
      await api.grantSubject(doc.id, containerSubject(kind, id.trim()), level);
      setId("");
      refresh();
    } catch (err) {
      setError(String(err));
    }
  }

  async function remove(subject: string) {
    try {
      await api.revokeSubject(doc.id, subject);
      refresh();
    } catch (err) {
      setError(String(err));
    }
  }

  return (
    <div className="mt-4 border-t border-border/60 pt-3 text-sm">
      <p className="kicker mb-2">Team Access (ReBAC)</p>
      {error && <p className="mb-2 text-[12px] text-error">{error}</p>}
      {rows.length === 0 && (
        <p className="text-[12px] text-muted">No group or project grants.</p>
      )}
      <ul className="mt-1 space-y-1.5">
        {rows.map((r) => (
          <li
            key={r.subject}
            className="flex items-center justify-between rounded-xl border border-border/60 bg-page-bg/50 px-3 py-2 text-[13px]"
          >
            <div className="flex items-center gap-2">
              <span className="font-medium text-navy">{subjectLabel(r.subject)}</span>
              <span className={`badge text-[10px] ${
                r.permission === "OWNER" ? "badge-owner" :
                r.permission === "EDITOR" ? "badge-editor" : "badge-viewer"
              }`}>
                {r.permission}
              </span>
            </div>
            <button
              onClick={() => remove(r.subject)}
              className="text-[12px] font-medium text-error hover:underline"
            >
              remove
            </button>
          </li>
        ))}
      </ul>
      <form onSubmit={add} className="mt-3 flex flex-wrap items-center gap-2">
        <select
          value={kind}
          onChange={(e) => setKind(e.target.value as "group" | "project")}
          className="rounded-lg border border-border bg-page-bg px-2.5 py-1.5 text-[12px] text-navy outline-none focus:border-purple"
        >
          <option value="group">Group</option>
          <option value="project">Project</option>
        </select>
        <input
          value={id}
          onChange={(e) => setId(e.target.value)}
          placeholder="e.g. finance"
          className="rounded-lg border border-border bg-page-bg px-2.5 py-1.5 text-[12px] text-navy outline-none focus:border-purple"
        />
        <select
          value={level}
          onChange={(e) => setLevel(e.target.value)}
          className="rounded-lg border border-border bg-page-bg px-2.5 py-1.5 text-[12px] text-navy outline-none focus:border-purple"
        >
          {LEVELS.map((l) => (
            <option key={l} value={l}>
              {l}
            </option>
          ))}
        </select>
        <button
          type="submit"
          className="rounded-lg bg-purple px-3 py-1.5 text-[12px] font-medium text-white shadow-sm transition-all hover:opacity-90"
        >
          Grant
        </button>
      </form>
    </div>
  );
}
