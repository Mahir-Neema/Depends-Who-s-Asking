import { describe, it, expect, vi, beforeEach } from "vitest";
import { api, setCurrentUserId } from "./api";

describe("api client", () => {
  beforeEach(() => {
    const store: Record<string, string> = {};
    vi.stubGlobal("localStorage", {
      getItem: (k: string) => store[k] ?? null,
      setItem: (k: string, v: string) => {
        store[k] = v;
      },
    });
    vi.stubGlobal("window", {});
  });

  it("sends the X-User-Id header from the selected user", async () => {
    setCurrentUserId("alice");
    const fetchMock = vi
      .fn()
      .mockResolvedValue(new Response(JSON.stringify([]), { status: 200 }));
    vi.stubGlobal("fetch", fetchMock);

    await api.users();

    const [, init] = fetchMock.mock.calls[0];
    expect((init.headers as Record<string, string>)["X-User-Id"]).toBe("alice");
  });

  it("throws with the status code on non-2xx responses", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn().mockResolvedValue(new Response("Unknown user", { status: 401 })),
    );
    await expect(api.users()).rejects.toThrow("401");
  });

  it("tolerates empty response bodies", async () => {
    setCurrentUserId("admin");
    vi.stubGlobal(
      "fetch",
      vi.fn().mockResolvedValue(new Response("", { status: 200 })),
    );
    await expect(api.grant("doc_1", "alice", "VIEWER")).resolves.toBeUndefined();
  });
});
