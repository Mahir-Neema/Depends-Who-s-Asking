"use client";
import { useCallback, useEffect, useState } from "react";
import { api, Doc, User } from "@/lib/api";
import UserSwitcher from "@/components/UserSwitcher";
import PermissionsGrid from "@/components/PermissionsGrid";
import UploadForm from "@/components/UploadForm";

export default function AdminPage() {
  const [docs, setDocs] = useState<Doc[]>([]);
  const [users, setUsers] = useState<User[]>([]);
  const [error, setError] = useState("");

  const refresh = useCallback(async () => {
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
  }, [refresh]);

  return (
    <main className="mx-auto max-w-4xl p-6">
      <div className="mb-6 flex items-center justify-between">
        <h1 className="text-xl font-semibold">
          <a href="/" className="text-blue-600 underline">
            SecureRAG
          </a>{" "}
          · Admin
        </h1>
        <UserSwitcher />
      </div>
      {error && (
        <p className="mb-4 text-sm text-red-600">
          {error} — permission management requires an admin or document-owner user.
        </p>
      )}
      <UploadForm onUploaded={refresh} />
      <div className="mt-6 space-y-6">
        {docs.map((doc) => (
          <section key={doc.id} className="rounded border p-4">
            <h2 className="font-medium">
              {doc.name}{" "}
              <span className="text-xs text-gray-500">({doc.status})</span>
            </h2>
            <PermissionsGrid doc={doc} users={users} />
          </section>
        ))}
      </div>
    </main>
  );
}
