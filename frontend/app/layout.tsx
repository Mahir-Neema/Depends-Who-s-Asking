import type { Metadata } from "next";
import "./globals.css";

export const metadata: Metadata = {
  title: "SecureRAG — Permissions-Aware AI Retrieval",
  description: "The AI only sees what you're allowed to see. Permissions-aware RAG platform with document-level authorization.",
};

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html lang="en" className="scroll-smooth">
      <head>
        <link
          href="https://fonts.googleapis.com/css2?family=Inter:wght@300;400;500;600;700;750;800;900&display=swap"
          rel="stylesheet"
        />
      </head>
      <body className="bg-page-bg text-navy antialiased font-sans">
        {children}
      </body>
    </html>
  );
}
