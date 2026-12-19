"use client";
import { useEffect, useState } from "react";
import { api, User, getCurrentUserId, setCurrentUserId } from "@/lib/api";

function UserAvatar({ name, role }: { name: string; role: string }) {
  const initials = name
    .split(" ")
    .map((w) => w[0])
    .join("")
    .toUpperCase()
    .slice(0, 2);
  const isAdmin = role.toUpperCase() === "ADMIN";
  return (
    <div
      className={`flex h-7 w-7 items-center justify-center rounded-full text-[11px] font-bold ${
        isAdmin ? "bg-purple text-white" : "bg-lavender text-navy"
      }`}
    >
      {initials}
    </div>
  );
}

type AccessMap = Record<string, { docName: string; perm: string; isOwner: boolean }[]>;

export default function UserSwitcher() {
  const [users, setUsers] = useState<User[]>([]);
  const [current, setCurrent] = useState("");
  const [open, setOpen] = useState(false);
  const [accessMap, setAccessMap] = useState<AccessMap>({});

  useEffect(() => {
    const stored = getCurrentUserId();
    setCurrent(stored);
    api
      .users()
      .then((list) => {
        setUsers(list);
        if (list.length > 0 && (!stored || !list.some((u) => u.id === stored))) {
          const fallback = list.find((u) => u.id === "alice")?.id ?? list[0].id;
          setCurrentUserId(fallback);
          setCurrent(fallback);
          window.dispatchEvent(new Event("securerag-user-changed"));
        }
      })
      .catch(() => setUsers([]));
    api.userAccessSummary().then(setAccessMap).catch(() => {});
  }, []);

  const currentUser = users.find((u) => u.id === current);

  function select(id: string) {
    setCurrentUserId(id);
    setOpen(false);
    window.location.reload();
  }

  return (
    <div className="relative">
      <button
        onClick={() => setOpen((o) => !o)}
        className="flex items-center gap-2.5 rounded-full border border-border bg-card px-3 py-1.5 text-sm font-medium transition-all hover:border-purple-light hover:shadow-sm"
      >
        {currentUser ? (
          <>
            <UserAvatar name={currentUser.name} role={currentUser.role} />
            <span className="text-navy">{currentUser.name}</span>
            <span className="badge badge-auth text-[10px] py-0.5 px-2">
              {currentUser.role}
            </span>
          </>
        ) : (
          <span className="text-muted">Select user…</span>
        )}
        <svg
          className={`ml-1 h-3.5 w-3.5 text-muted transition-transform ${open ? "rotate-180" : ""}`}
          fill="none"
          viewBox="0 0 24 24"
          stroke="currentColor"
          strokeWidth={2.5}
        >
          <path strokeLinecap="round" strokeLinejoin="round" d="M19 9l-7 7-7-7" />
        </svg>
      </button>

      {open && (
        <>
          <div className="fixed inset-0 z-40" onClick={() => setOpen(false)} />
          <div className="absolute right-0 z-50 mt-2 w-72 overflow-hidden rounded-2xl border border-border bg-card shadow-lg">
            <div className="px-4 py-2.5">
              <p className="kicker">Switch Identity</p>
            </div>
            {users.map((u) => {
              const docs = accessMap[u.id] ?? [];
              return (
                <button
                  key={u.id}
                  onClick={() => select(u.id)}
                  className={`flex w-full flex-col px-4 py-2.5 text-left transition-colors hover:bg-lavender ${
                    u.id === current ? "bg-lavender/50" : ""
                  }`}
                >
                  <div className="flex items-center gap-3">
                    <UserAvatar name={u.name} role={u.role} />
                    <div className="flex-1">
                      <p className="font-medium text-navy">{u.name}</p>
                      <p className="text-[11px] text-muted">{u.id}</p>
                    </div>
                    <span
                      className={`badge text-[10px] py-0.5 px-2 ${
                        u.role.toUpperCase() === "ADMIN" ? "badge-auth" : "badge-allowed"
                      }`}
                    >
                      {u.role}
                    </span>
                  </div>
                  {/* <div className="ml-10 mt-1.5 flex flex-wrap gap-1">
                    {docs.length === 0 ? (
                      <span className="text-[10px] text-muted italic">No access</span>
                    ) : (
                      
                      docs.map((d, i) => (
                        <span
                          key={`${d.docName}-${d.perm}-${i}`}
                          className={`inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[10px] font-medium ${
                            d.isOwner
                              ? "bg-purple/10 text-purple"
                              : "bg-allowed/10 text-allowed"
                          }`}
                        >
                          {d.docName}
                          <span className="opacity-60">{d.perm}</span>
                        </span>
                      ))
                    )}
                  </div> */}
                  <div className="ml-10 mt-1.5 flex flex-wrap gap-1">
                    {docs.length === 0 ? (
                      <span className="text-[10px] text-muted italic">No access</span>
                    ) : (
                      docs.map((d, i) => (
                        <span
                          key={`${d.docName}-${d.perm}-${i}`}
                          className={`inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[10px] font-medium ${
                            d.isOwner
                              ? "bg-purple/10 text-purple"
                              : "bg-allowed/10 text-allowed"
                          }`}
                        >
                          {d.docName.length > 28
                            ? `${d.docName.slice(0, 25)}...`
                            : d.docName}

                          <span className="opacity-60">{d.perm}</span>
                        </span>
                      ))
                    )}
                  </div>
                </button>
              );
            })}
          </div>
        </>
      )}
    </div>
  );
}
