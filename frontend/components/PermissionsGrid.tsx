"use client";
import { useCallback, useEffect, useState } from "react";
import { api, Doc, User, PermissionRow } from "@/lib/api";

const LEVELS = [
  { value: "NONE", label: "No Access", badgeClass: "bg-border/50 text-muted" },
  { value: "VIEWER", label: "Viewer", badgeClass: "badge-viewer" },
  { value: "EDITOR", label: "Editor", badgeClass: "badge-editor" },
  { value: "OWNER", label: "Owner", badgeClass: "badge-owner" },
] as const;

export default function PermissionsGrid({
  doc,
  users,
}: {
  doc: Doc;
  users: User[];
}) {
  const [rows, setRows] = useState<PermissionRow[]>([]);
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(true);

  const refresh = useCallback(() => {
    setLoading(true);
    api
      .permissionsFor(doc.id)
      .then((r) => {
        setRows(r);
        setError("");
      })
      .catch((e) => {
        const msg = String(e);
        setError(msg.startsWith("Error: 403:") || msg.startsWith("403:")
          ? "Only admins or the document owner can manage permissions."
          : msg);
      })
      .finally(() => setLoading(false));
  }, [doc.id]);

  useEffect(() => {
    refresh();
  }, [refresh]);

  function levelFor(userId: string): string {
    return rows.find((r) => r.userId === userId)?.permission ?? "NONE";
  }

  async function change(userId: string, level: string) {
    try {
      if (level === "NONE") await api.revoke(doc.id, userId);
      else await api.grant(doc.id, userId, level);
      refresh();
    } catch (e) {
      setError(String(e));
    }
  }

  return (
    <div className="mt-4">
      {error && (
        <div className="mb-3 flex items-center gap-2 rounded-lg bg-error/10 px-3 py-2 text-[13px] text-error">
          <svg className="h-4 w-4 shrink-0" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={2}>
            <path strokeLinecap="round" strokeLinejoin="round" d="M12 9v3.75m-9.303 3.376c-.866 1.5.217 3.374 1.948 3.374h14.71c1.73 0 2.813-1.874 1.948-3.374L13.949 3.378c-.866-1.5-3.032-1.5-3.898 0L2.697 16.126zM12 15.75h.007v.008H12v-.008z" />
          </svg>
          {error}
        </div>
      )}

      {loading ? (
        <div className="flex items-center gap-2 py-4 text-sm text-muted">
          <svg className="h-4 w-4 animate-spin" viewBox="0 0 24 24" fill="none">
            <circle className="opacity-25" cx="12" cy="12" r="10" stroke="currentColor" strokeWidth="4" />
            <path className="opacity-75" fill="currentColor" d="M4 12a8 8 0 018-8V0C5.373 0 0 5.373 0 12h4z" />
          </svg>
          Loading permissions…
        </div>
      ) : (
        <div className="space-y-2">
          {users.map((u) => {
            const isOwner = doc.ownerId === u.id;
            const level = levelFor(u.id);
            const levelConfig = LEVELS.find((l) => l.value === level) ?? LEVELS[0];

            return (
              <div
                key={u.id}
                className="flex items-center justify-between rounded-xl border border-border/60 bg-page-bg/50 px-4 py-3 transition-colors hover:border-border"
              >
                <div className="flex items-center gap-3">
                  <div className="flex h-8 w-8 items-center justify-center rounded-full bg-lavender text-[11px] font-bold text-navy">
                    {u.name
                      .split(" ")
                      .map((w) => w[0])
                      .join("")
                      .toUpperCase()
                      .slice(0, 2)}
                  </div>
                  <div>
                    <p className="text-sm font-medium text-navy">{u.name}</p>
                    <p className="text-[11px] text-muted">{u.id}</p>
                  </div>
                </div>

                {isOwner ? (
                  <span className="badge badge-owner">
                    <svg className="mr-1 h-3 w-3" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={2}>
                      <path strokeLinecap="round" strokeLinejoin="round" d="M11.48 3.499a.562.562 0 011.04 0l2.125 5.111a.563.563 0 00.475.345l5.518.442c.499.04.701.663.321.988l-4.204 3.602a.563.563 0 00-.182.557l1.285 5.385a.562.562 0 01-.84.61l-4.725-2.885a.563.563 0 00-.586 0L6.982 20.54a.562.562 0 01-.84-.61l1.285-5.386a.562.562 0 00-.182-.557l-4.204-3.602a.563.563 0 01.321-.988l5.518-.442a.563.563 0 00.475-.345L11.48 3.5z" />
                    </svg>
                    Document Owner
                  </span>
                ) : (
                  <select
                    value={level}
                    onChange={(e) => change(u.id, e.target.value)}
                    className={`rounded-lg border border-border bg-card px-3 py-1.5 text-[13px] font-medium outline-none transition-all focus:border-purple focus:ring-2 focus:ring-purple/10 ${levelConfig.badgeClass}`}
                  >
                    {LEVELS.map((l) => (
                      <option key={l.value} value={l.value}>
                        {l.label}
                      </option>
                    ))}
                  </select>
                )}
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
