const BASE = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080";
const USER_KEY = "securerag.userId";

export function getCurrentUserId(): string {
  if (typeof window === "undefined") return "";
  try {
    return localStorage.getItem(USER_KEY) ?? "";
  } catch {
    return "";
  }
}

export function setCurrentUserId(id: string): void {
  try {
    localStorage.setItem(USER_KEY, id);
  } catch {
    // storage unavailable — user selection just won't persist
  }
}

async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const res = await fetch(`${BASE}${path}`, {
    ...init,
    headers: {
      ...((init.headers as Record<string, string>) ?? {}),
      "X-User-Id": getCurrentUserId(),
    },
  });
  if (!res.ok) {
    throw new Error(`${res.status}: ${await res.text()}`);
  }
  const text = await res.text();
  return (text ? JSON.parse(text) : undefined) as T;
}

export interface User {
  id: string;
  name: string;
  role: string;
}
export interface Doc {
  id: string;
  name: string;
  ownerId: string;
  status: string;
}
export interface Source {
  documentId: string;
  documentName: string;
}
export interface QueryDebug {
  requestId: string;
  candidateChunks: number;
  authorizedChunks: number;
  retrievalMillis: number;
  llmMillis: number;
  cached?: boolean;
}
export interface QueryResult {
  answer: string;
  sources: Source[];
  debug: QueryDebug;
}
export interface ChatTurn {
  question: string;
  answer: string;
}
export interface PermissionRow {
  subject: string;
  userId: string | null;
  permission: string;
}
export type ContainerKind = "groups" | "projects";

export const api = {
  users: () => request<User[]>("/api/users"),
  documents: () => request<Doc[]>("/api/documents"),
  query: (question: string, history?: ChatTurn[]) =>
    request<QueryResult>("/api/query", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(
        history && history.length > 0 ? { question, history } : { question },
      ),
    }),
  permissionsFor: (docId: string) =>
    request<PermissionRow[]>(`/api/documents/${docId}/permissions`),
  grant: (docId: string, userId: string, permission: string) =>
    request<void>(`/api/documents/${docId}/permissions`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ userId, permission }),
    }),
  revoke: (docId: string, userId: string) =>
    request<void>(`/api/documents/${docId}/permissions/${userId}`, {
      method: "DELETE",
    }),
  grantSubject: (docId: string, subject: string, permission: string) =>
    request<void>(`/api/documents/${docId}/permissions`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ subject, permission }),
    }),
  revokeSubject: (docId: string, subject: string) =>
    request<void>(
      `/api/documents/${docId}/permissions?subject=${encodeURIComponent(subject)}`,
      { method: "DELETE" },
    ),
  members: (kind: ContainerKind, id: string) =>
    request<string[]>(`/api/${kind}/${id}/members`),
  addMember: (kind: ContainerKind, id: string, subject: string) =>
    request<void>(`/api/${kind}/${id}/members`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ subject }),
    }),
  removeMember: (kind: ContainerKind, id: string, subject: string) =>
    request<void>(
      `/api/${kind}/${id}/members?subject=${encodeURIComponent(subject)}`,
      { method: "DELETE" },
    ),
  userAccessSummary: async (): Promise<Record<string, { docName: string; perm: string; isOwner: boolean }[]>> => {
    const data = await request<{ userId: string; documents: { documentName: string; permission: string; isOwner: boolean }[] }[]>("/api/user-access");
    const map: Record<string, { docName: string; perm: string; isOwner: boolean }[]> = {};
    for (const row of data) {
      map[row.userId] = row.documents.map((d) => ({
        docName: d.documentName,
        perm: d.permission,
        isOwner: d.isOwner,
      }));
    }
    return map;
  },
  upload: (file: File) => {
    const form = new FormData();
    form.append("file", file);
    return request<Doc>("/api/documents", { method: "POST", body: form });
  },
  document: (id: string) => request<Doc>(`/api/documents/${id}`),
  deleteDocument: (docId: string) =>
    request<void>(`/api/documents/${docId}`, { method: "DELETE" }),
  createUser: (id: string, name: string, email?: string, role?: string) =>
    request<User>("/api/users", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ id, name, email, role }),
    }),
};
