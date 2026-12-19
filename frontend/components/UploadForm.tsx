"use client";
import { useRef, useState } from "react";
import { api } from "@/lib/api";

export default function UploadForm({ onUploaded }: { onUploaded: () => void }) {
  const input = useRef<HTMLInputElement>(null);
  const [status, setStatus] = useState<"idle" | "uploading" | "done" | "error">(
    "idle"
  );
  const [message, setMessage] = useState("");
  const [fileName, setFileName] = useState("");

  async function upload(e: React.FormEvent) {
    e.preventDefault();
    const file = input.current?.files?.[0];
    if (!file) return;
    setFileName(file.name);
    setStatus("uploading");
    setMessage("Uploading file…");
    try {
      const doc = await api.upload(file);
      let current = doc.status;
      const deadline = Date.now() + 60_000;
      while (current === "PENDING" && Date.now() < deadline) {
        setMessage("Extracting text, chunking, and embedding…");
        await new Promise((r) => setTimeout(r, 1000));
        current = (await api.document(doc.id)).status;
      }
      if (current === "READY") {
        setStatus("done");
        setMessage("Document ingested and indexed successfully.");
      } else if (current === "PENDING") {
        setStatus("done");
        setMessage("Upload accepted. Still processing in background — refresh later.");
      } else {
        setStatus("error");
        setMessage("Ingestion failed — check file format or worker logs.");
      }
      if (input.current) input.current.value = "";
      setFileName("");
      onUploaded();
    } catch (err) {
      setStatus("error");
      setMessage(String(err));
    }
  }

  return (
    <div className="rounded-2xl border border-border bg-card p-6">
      <p className="kicker mb-3">Upload Document</p>
      <form onSubmit={upload} className="flex flex-col gap-4 sm:flex-row sm:items-end">
        <div className="flex-1">
          <label className="group flex cursor-pointer items-center gap-3 rounded-xl border-2 border-dashed border-border bg-page-bg px-4 py-3.5 transition-all hover:border-purple-light hover:bg-lavender/30">
            <svg
              className="h-5 w-5 text-muted group-hover:text-purple"
              fill="none"
              viewBox="0 0 24 24"
              stroke="currentColor"
              strokeWidth={1.5}
            >
              <path
                strokeLinecap="round"
                strokeLinejoin="round"
                d="M12 16.5V9.75m0 0l3 3m-3-3l-3 3M6.75 19.5a4.5 4.5 0 01-1.41-8.775 5.25 5.25 0 0110.233-2.33 3 3 0 013.758 3.848A3.752 3.752 0 0118 19.5H6.75z"
              />
            </svg>
            <span className="text-sm text-muted group-hover:text-navy">
              {fileName || "Choose PDF, DOCX, TXT, or MD…"}
            </span>
            <input
              ref={input}
              type="file"
              accept=".pdf,.txt,.md,.docx"
              className="hidden"
              onChange={(e) => setFileName(e.target.value?.split("\\").pop() ?? "")}
            />
          </label>
        </div>
        <button
          type="submit"
          disabled={status === "uploading"}
          className="btn-primary whitespace-nowrap"
        >
          {status === "uploading" ? (
            <>
              <svg className="h-4 w-4 animate-spin" viewBox="0 0 24 24" fill="none">
                <circle className="opacity-25" cx="12" cy="12" r="10" stroke="currentColor" strokeWidth="4" />
                <path className="opacity-75" fill="currentColor" d="M4 12a8 8 0 018-8V0C5.373 0 0 5.373 0 12h4z" />
              </svg>
              Ingesting…
            </>
          ) : (
            <>
              <svg className="h-4 w-4" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={2}>
                <path strokeLinecap="round" strokeLinejoin="round" d="M12 4.5v15m7.5-7.5h-15" />
              </svg>
              Upload & Ingest
            </>
          )}
        </button>
      </form>
      {message && (
        <div
          className={`mt-3 flex items-center gap-2 rounded-lg px-3 py-2 text-[13px] ${
            status === "done"
              ? "bg-success/10 text-success"
              : status === "error"
                ? "bg-error/10 text-error"
                : "bg-lavender text-navy"
          }`}
        >
          {status === "done" && (
            <svg className="h-4 w-4" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={2}>
              <path strokeLinecap="round" strokeLinejoin="round" d="M9 12l2 2 4-4" />
            </svg>
          )}
          {status === "error" && (
            <svg className="h-4 w-4" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={2}>
              <path strokeLinecap="round" strokeLinejoin="round" d="M12 9v3.75m9-.75a9 9 0 11-18 0 9 9 0 0118 0zm-9 3.75h.008v.008H12v-.008z" />
            </svg>
          )}
          {message}
        </div>
      )}
    </div>
  );
}
