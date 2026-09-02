"use client";
import { useEffect, useState } from "react";
import { api, User, getCurrentUserId, setCurrentUserId } from "@/lib/api";

export default function UserSwitcher() {
  const [users, setUsers] = useState<User[]>([]);
  const [current, setCurrent] = useState("");

  useEffect(() => {
    setCurrent(getCurrentUserId());
    api.users().then(setUsers).catch(() => setUsers([]));
  }, []);

  return (
    <label className="flex items-center gap-2 text-sm">
      Current user:
      <select
        value={current}
        onChange={(e) => {
          setCurrentUserId(e.target.value);
          window.location.reload();
        }}
        className="rounded border px-2 py-1"
      >
        <option value="" disabled>
          Select user…
        </option>
        {users.map((u) => (
          <option key={u.id} value={u.id}>
            {u.name} ({u.role})
          </option>
        ))}
      </select>
    </label>
  );
}
