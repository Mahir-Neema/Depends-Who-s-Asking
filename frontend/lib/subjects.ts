export type SubjectKind = "user" | "group" | "project";
export interface ParsedSubject {
  kind: SubjectKind;
  id: string;
}

export function parseSubject(subject: string): ParsedSubject | null {
  const m = /^(user|group|project):([A-Za-z0-9_.@-]+)(#member)?$/.exec(subject);
  if (!m) return null;
  const kind = m[1] as SubjectKind;
  if (kind === "user" && m[3]) return null;
  if (kind !== "user" && !m[3]) return null;
  return { kind, id: m[2] };
}

export function subjectLabel(subject: string): string {
  const parsed = parseSubject(subject);
  if (!parsed) return subject;
  if (parsed.kind === "user") return parsed.id;
  return `${parsed.kind === "group" ? "Group" : "Project"} ${parsed.id} (members)`;
}

export function containerSubject(kind: "group" | "project", id: string): string {
  return `${kind}:${id}#member`;
}
