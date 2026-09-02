"use client";
import { useCallback, useEffect, useState } from "react";
import { api, Doc, User, PermissionRow } from "@/lib/api";

const LEVELS = ["NONE", "VIEWER", "EDITOR", "OWNER"] as const;

export default function PermissionsGrid({ doc, users }: { doc: Doc; users: User[] }) {
  const [rows, setRows] = useState<PermissionRow[]>([]);
  const [error, setError] = useState("");

  const refresh = useCallback(() => {
    api
      .permissionsFor(doc.id)
      .then((r) => {
        setRows(r);
        setError("");
      })
      .catch((e) => setError(String(e)));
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
    <div className="mt-3">
      {error && <p className="mb-2 text-sm text-red-600">{error}</p>}
      <table className="text-sm">
        <tbody>
          {users.map((u) => (
            <tr key={u.id}>
              <td className="py-1 pr-6">{u.name}</td>
              <td>
                {doc.ownerId === u.id ? (
                  <span className="text-gray-500">Owner (uploaded this document)</span>
                ) : (
                  <select
                    value={levelFor(u.id)}
                    onChange={(e) => change(u.id, e.target.value)}
                    className="rounded border px-2 py-1"
                  >
                    {LEVELS.map((l) => (
                      <option key={l} value={l}>
                        {l === "NONE" ? "No access" : l}
                      </option>
                    ))}
                  </select>
                )}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
