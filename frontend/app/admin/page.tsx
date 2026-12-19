"use client";
import { useCallback, useEffect, useState } from "react";
import { api, Doc, getCurrentUserId, User } from "@/lib/api";
import Navbar from "@/components/Navbar";
import PermissionsGrid from "@/components/PermissionsGrid";
import UploadForm from "@/components/UploadForm";
import TeamAccess from "@/components/TeamAccess";
import GroupMembers from "@/components/GroupMembers";

const SEED_DOCS = ["q3-financials.txt", "engineering-roadmap.txt"];

export default function AdminPage() {
  const [docs, setDocs] = useState<Doc[]>([]);
  const [users, setUsers] = useState<User[]>([]);
  const [currentUserId, setCurrentUserId] = useState("");
  const [error, setError] = useState("");
  const [deleting, setDeleting] = useState<string | null>(null);

  // User form state
  const [newUserId, setNewUserId] = useState("");
  const [newUserName, setNewUserName] = useState("");
  const [newUserEmail, setNewUserEmail] = useState("");
  const [newUserRole, setNewUserRole] = useState("USER");
  const [creatingUser, setCreatingUser] = useState(false);
  const [userMsg, setUserMsg] = useState<{ type: "ok" | "err"; text: string } | null>(null);

  const refresh = useCallback(async () => {
    const uid = getCurrentUserId();
    setCurrentUserId(uid);
    if (!uid) {
      try {
        setUsers(await api.users());
      } catch {
        // wait for UserSwitcher to initialize default user
      }
      return;
    }
    try {
      const [d, u] = await Promise.all([api.documents(), api.users()]);
      setDocs(d);
      setUsers(u);
      setError("");
    } catch (e) {
      setError(String(e));
    }
  }, []);

  useEffect(() => {
    refresh();
    window.addEventListener("securerag-user-changed", refresh);
    return () => window.removeEventListener("securerag-user-changed", refresh);
  }, [refresh]);

  const currentUser = users.find((u) => u.id === currentUserId);
  const isAdmin = currentUser?.role?.toUpperCase() === "ADMIN";

  async function handleDelete(docId: string) {
    if (!confirm("Delete this document? This cannot be undone.")) return;
    setDeleting(docId);
    try {
      await api.deleteDocument(docId);
      await refresh();
    } catch (e) {
      setError(String(e));
    } finally {
      setDeleting(null);
    }
  }

  async function handleCreateUser(e: React.FormEvent) {
    e.preventDefault();
    if (!newUserId.trim() || !newUserName.trim()) return;
    setCreatingUser(true);
    setUserMsg(null);
    try {
      await api.createUser(newUserId.trim(), newUserName.trim(), newUserEmail.trim() || undefined, newUserRole);
      setUserMsg({ type: "ok", text: `User "${newUserName.trim()}" created.` });
      setNewUserId("");
      setNewUserName("");
      setNewUserEmail("");
      setNewUserRole("USER");
      await refresh();
    } catch (e) {
      setUserMsg({ type: "err", text: String(e) });
    } finally {
      setCreatingUser(false);
    }
  }

  function statusBadge(status: string) {
    if (status === "READY")
      return (
        <span className="badge badge-allowed text-[10px]">
          <span className="mr-1 inline-block h-1.5 w-1.5 rounded-full bg-success" />
          Ready
        </span>
      );
    if (status === "FAILED")
      return (
        <span className="badge badge-blocked text-[10px]">
          <span className="mr-1 inline-block h-1.5 w-1.5 rounded-full bg-error" />
          Failed
        </span>
      );
    return (
      <span className="badge bg-lavender text-[10px] text-navy">
        {status}
      </span>
    );
  }

  return (
    <div className="min-h-screen bg-page-bg">
      <Navbar />

      <div className="mx-auto max-w-[1000px] px-5 py-8">
        {/* Header */}
        <div className="mb-8">
          <h1 className="text-[32px] font-[800] leading-[0.95] tracking-[-0.065em] text-navy">
            Document Admin
          </h1>
          <p className="mt-2 text-[14px] text-muted">
            Upload documents, manage access, and add users.
          </p>
        </div>

        {/* Error */}
        {error && (
          <div className="mb-6 flex items-center gap-3 rounded-xl border border-error/20 bg-error/5 px-5 py-3 text-[13px] text-error">
            <svg className="h-5 w-5 shrink-0" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={2}>
              <path strokeLinecap="round" strokeLinejoin="round" d="M12 9v3.75m-9.303 3.376c-.866 1.5.217 3.374 1.948 3.374h14.71c1.73 0 2.813-1.874 1.948-3.374L13.949 3.378c-.866-1.5-3.032-1.5-3.898 0L2.697 16.126zM12 15.75h.007v.008H12v-.008z" />
            </svg>
            {error}
          </div>
        )}

        <div className="grid gap-8 lg:grid-cols-[1fr_320px]">
          {/* Left column: Upload + Documents */}
          <div>
            <UploadForm onUploaded={refresh} />
            {isAdmin ? (
              <GroupMembers users={users} />
            ) : (
              <section className="mt-8 rounded-2xl border border-border bg-card p-6 text-sm">
                <h2 className="text-[18px] font-bold tracking-tight text-navy">Groups &amp; Projects</h2>
                <p className="mt-1 text-[13px] text-muted">
                  Admin role required to manage ReBAC group and project memberships. Switch to <span className="font-semibold text-navy">Admin</span> in the top-right menu.
                </p>
              </section>
            )}

            {/* Documents */}
            <div className="mt-8">
              <div className="mb-4 flex items-center justify-between">
                <p className="kicker">Documents</p>
                <span className="text-[12px] text-muted">
                  {docs.length} document{docs.length !== 1 ? "s" : ""}
                </span>
              </div>

              {docs.length === 0 ? (
                <div className="rounded-2xl border border-dashed border-border py-16 text-center">
                  <svg className="mx-auto h-10 w-10 text-border" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={1}>
                    <path strokeLinecap="round" strokeLinejoin="round" d="M19.5 14.25v-2.625a3.375 3.375 0 00-3.375-3.375h-1.5A1.125 1.125 0 0113.5 7.125v-1.5a3.375 3.375 0 00-3.375-3.375H8.25m2.25 0H5.625c-.621 0-1.125.504-1.125 1.125v17.25c0 .621.504 1.125 1.125 1.125h12.75c.621 0 1.125-.504 1.125-1.125V11.25a9 9 0 00-9-9z" />
                  </svg>
                  <p className="mt-3 text-sm text-muted">
                    No documents yet. Upload your first document above.
                  </p>
                </div>
              ) : (
                <div className="space-y-5">
                  {docs.map((doc) => {
                    const owner = users.find((u) => u.id === doc.ownerId);
                    const isSeed = SEED_DOCS.includes(doc.name);
                    return (
                      <div
                        key={doc.id}
                        className="overflow-hidden rounded-2xl border border-border bg-card transition-all hover:shadow-md hover:shadow-purple/5"
                      >
                        {/* Document header */}
                        <div className="flex items-center gap-4 border-b border-border/60 bg-page-bg/50 px-6 py-4">
                          <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-lavender">
                            <svg className="h-5 w-5 text-purple" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={1.5}>
                              <path strokeLinecap="round" strokeLinejoin="round" d="M19.5 14.25v-2.625a3.375 3.375 0 00-3.375-3.375h-1.5A1.125 1.125 0 0113.5 7.125v-1.5a3.375 3.375 0 00-3.375-3.375H8.25m2.25 0H5.625c-.621 0-1.125.504-1.125 1.125v17.25c0 .621.504 1.125 1.125 1.125h12.75c.621 0 1.125-.504 1.125-1.125V11.25a9 9 0 00-9-9z" />
                            </svg>
                          </div>
                          <div className="flex-1 min-w-0">
                            <div className="flex items-center gap-2">
                              <h2 className="text-[16px] font-bold tracking-tight text-navy truncate">
                                {doc.name}
                              </h2>
                              {statusBadge(doc.status)}
                              {isSeed && (
                                <span className="badge bg-purple/10 text-[10px] text-purple">Sample</span>
                              )}
                            </div>
                            {owner && (
                              <p className="mt-0.5 text-[12px] text-muted">
                                Uploaded by {owner.name}
                              </p>
                            )}
                          </div>
                          {!isSeed && (
                            <button
                              onClick={() => handleDelete(doc.id)}
                              disabled={deleting === doc.id}
                              className="rounded-lg px-3 py-1.5 text-[12px] font-medium text-error/70 transition-colors hover:bg-error/10 hover:text-error disabled:opacity-50"
                            >
                              {deleting === doc.id ? "Deleting…" : "Delete"}
                            </button>
                          )}
                        </div>

                        {/* Permissions */}
                        <div className="px-6 py-4">
                          <p className="kicker mb-1">Access Control</p>
                          {isAdmin || currentUser?.id === doc.ownerId ? (
                            <>
                              <PermissionsGrid doc={doc} users={users} />
                              <TeamAccess doc={doc} />
                            </>
                          ) : (
                            <p className="mt-2 text-[13px] text-muted">
                              View-only access — only admins or the document owner can manage permissions for this document.
                            </p>
                          )}
                        </div>
                      </div>
                    );
                  })}
                </div>
              )}
            </div>
          </div>

          {/* Right column: User Management */}
          <div>
            <div className="sticky top-24 rounded-2xl border border-border bg-card p-6">
              <p className="kicker mb-4">Add User</p>
              <form onSubmit={handleCreateUser} className="flex flex-col gap-3">
                <div>
                  <label className="mb-1 block text-[11px] font-medium text-muted">User ID</label>
                  <input
                    value={newUserId}
                    onChange={(e) => setNewUserId(e.target.value)}
                    placeholder="e.g. dave"
                    className="w-full rounded-xl border border-border bg-page-bg px-3 py-2 text-[13px] text-navy outline-none transition-colors focus:border-purple"
                  />
                </div>
                <div>
                  <label className="mb-1 block text-[11px] font-medium text-muted">Name</label>
                  <input
                    value={newUserName}
                    onChange={(e) => setNewUserName(e.target.value)}
                    placeholder="e.g. Dave"
                    className="w-full rounded-xl border border-border bg-page-bg px-3 py-2 text-[13px] text-navy outline-none transition-colors focus:border-purple"
                  />
                </div>
                <div>
                  <label className="mb-1 block text-[11px] font-medium text-muted">Email (optional)</label>
                  <input
                    value={newUserEmail}
                    onChange={(e) => setNewUserEmail(e.target.value)}
                    placeholder="dave@example.com"
                    className="w-full rounded-xl border border-border bg-page-bg px-3 py-2 text-[13px] text-navy outline-none transition-colors focus:border-purple"
                  />
                </div>
                <div>
                  <label className="mb-1 block text-[11px] font-medium text-muted">Role</label>
                  <select
                    value={newUserRole}
                    onChange={(e) => setNewUserRole(e.target.value)}
                    className="w-full rounded-xl border border-border bg-page-bg px-3 py-2 text-[13px] text-navy outline-none transition-colors focus:border-purple"
                  >
                    <option value="USER">User</option>
                    <option value="ADMIN">Admin</option>
                  </select>
                </div>
                <button
                  type="submit"
                  disabled={creatingUser || !newUserId.trim() || !newUserName.trim()}
                  className="btn-primary mt-1 w-full justify-center text-[13px]"
                >
                  {creatingUser ? "Creating…" : "Add User"}
                </button>
              </form>
              {userMsg && (
                <p className={`mt-3 text-[12px] ${userMsg.type === "ok" ? "text-success" : "text-error"}`}>
                  {userMsg.text}
                </p>
              )}

              {/* Current users list */}
              <div className="mt-6 border-t border-border pt-4">
                <p className="kicker mb-3">Current Users</p>
                <div className="space-y-2">
                  {users.map((u) => (
                    <div key={u.id} className="flex items-center justify-between rounded-xl bg-page-bg px-3 py-2">
                      <div>
                        <p className="text-[13px] font-medium text-navy">{u.name}</p>
                        <p className="text-[11px] text-muted">{u.id}</p>
                      </div>
                      <span className={`badge text-[10px] py-0.5 px-2 ${u.role === "ADMIN" ? "badge-auth" : "badge-allowed"}`}>
                        {u.role}
                      </span>
                    </div>
                  ))}
                </div>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
