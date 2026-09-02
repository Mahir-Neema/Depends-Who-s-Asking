"use client";
import { useRef, useState } from "react";
import { api } from "@/lib/api";

export default function UploadForm({ onUploaded }: { onUploaded: () => void }) {
  const input = useRef<HTMLInputElement>(null);
  const [status, setStatus] = useState("");

  async function upload(e: React.FormEvent) {
    e.preventDefault();
    const file = input.current?.files?.[0];
    if (!file) return;
    setStatus("Uploading…");
    try {
      await api.upload(file);
      setStatus("Uploaded and ingested.");
      if (input.current) input.current.value = "";
      onUploaded();
    } catch (err) {
      setStatus(String(err));
    }
  }

  return (
    <form onSubmit={upload} className="flex items-center gap-3 rounded border p-4">
      <input ref={input} type="file" accept=".pdf,.txt,.md,.docx" className="text-sm" />
      <button className="rounded bg-blue-600 px-3 py-1.5 text-sm text-white">
        Upload
      </button>
      <span className="text-sm text-gray-500">{status}</span>
    </form>
  );
}
