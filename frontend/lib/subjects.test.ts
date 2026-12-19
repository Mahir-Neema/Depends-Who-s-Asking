import { describe, it, expect } from "vitest";
import { containerSubject, parseSubject, subjectLabel } from "./subjects";

describe("subjects", () => {
  it("parses users, groups and projects", () => {
    expect(parseSubject("user:alice")).toEqual({ kind: "user", id: "alice" });
    expect(parseSubject("group:finance#member")).toEqual({ kind: "group", id: "finance" });
    expect(parseSubject("project:apollo#member")).toEqual({ kind: "project", id: "apollo" });
  });

  it("rejects malformed subjects", () => {
    expect(parseSubject("group:finance")).toBeNull();
    expect(parseSubject("user:alice#member")).toBeNull();
    expect(parseSubject("document:x")).toBeNull();
  });

  it("labels and builds subjects", () => {
    expect(subjectLabel("group:finance#member")).toBe("Group finance (members)");
    expect(subjectLabel("user:alice")).toBe("alice");
    expect(containerSubject("project", "apollo")).toBe("project:apollo#member");
  });
});
