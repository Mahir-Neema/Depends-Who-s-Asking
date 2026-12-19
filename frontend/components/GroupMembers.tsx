"use client";
import { useState } from "react";
import { api, ContainerKind, User } from "@/lib/api";

export default function GroupMembers({ users }: { users: User[] }) {
  const [kind, setKind] = useState<ContainerKind>("groups");
  const [id, setId] = useState("finance");
  const [members, setMembers] = useState<string[] | null>(null);
  const [newMember, setNewMember] = useState("");
  const [error, setError] = useState("");

  async function load(e?: React.FormEvent) {
    e?.preventDefault();
    if (!id.trim()) return;
    try {
      setMembers(await api.members(kind, id.trim()));
      setError("");
    } catch (err) {
      setError(String(err));
      setMembers(null);
    }
  }

  async function add() {
    if (!newMember) return;
    try {
      await api.addMember(kind, id.trim(), `user:${newMember}`);
      setNewMember("");
      await load();
    } catch (err) {
      setError(String(err));
    }
  }

  async function remove(subject: string) {
    try {
      await api.removeMember(kind, id.trim(), subject);
      await load();
    } catch (err) {
      setError(String(err));
    }
  }

  return (
    <section className="mt-8 rounded-2xl border border-border bg-card p-6 text-sm">
      <div className="mb-4">
        <h2 className="text-[18px] font-bold tracking-tight text-navy">Groups &amp; Projects</h2>
        <p className="mt-0.5 text-[12px] text-muted">
          Manage relationship memberships for ReBAC access control.
        </p>
      </div>
      <form onSubmit={load} className="flex flex-wrap items-center gap-2">
        <select
          value={kind}
          onChange={(e) => setKind(e.target.value as ContainerKind)}
          className="rounded-xl border border-border bg-page-bg px-3 py-2 text-[13px] text-navy outline-none focus:border-purple"
        >
          <option value="groups">Group</option>
          <option value="projects">Project</option>
        </select>
        <input
          value={id}
          onChange={(e) => setId(e.target.value)}
          placeholder="e.g. finance"
          className="rounded-xl border border-border bg-page-bg px-3 py-2 text-[13px] text-navy outline-none focus:border-purple"
        />
        <button
          type="submit"
          className="btn-primary text-[13px]"
        >
          Load Members
        </button>
      </form>
      {error && <p className="mt-3 text-[12px] text-error">{error}</p>}
      {members !== null && (
        <div className="mt-4 border-t border-border/60 pt-3">
          {members.length === 0 ? (
            <p className="text-[12px] text-muted">No members yet.</p>
          ) : (
            <ul className="space-y-1.5">
              {members.map((m) => (
                <li
                  key={m}
                  className="flex items-center justify-between rounded-xl border border-border/60 bg-page-bg/50 px-3 py-2 text-[13px]"
                >
                  <span className="font-medium text-navy">{m}</span>
                  <button
                    onClick={() => remove(m)}
                    className="text-[12px] font-medium text-error hover:underline"
                  >
                    remove
                  </button>
                </li>
              ))}
            </ul>
          )}
          <div className="mt-3 flex items-center gap-2">
            <select
              value={newMember}
              onChange={(e) => setNewMember(e.target.value)}
              className="rounded-xl border border-border bg-page-bg px-3 py-2 text-[13px] text-navy outline-none focus:border-purple"
            >
              <option value="">Add user…</option>
              {users.map((u) => (
                <option key={u.id} value={u.id}>
                  {u.name} ({u.id})
                </option>
              ))}
            </select>
            <button
              onClick={add}
              disabled={!newMember}
              className="btn-primary text-[13px] disabled:opacity-50"
            >
              Add Member
            </button>
          </div>
        </div>
      )}
    </section>
  );
}
