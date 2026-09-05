import Link from "next/link";

export default function LandingPage() {
  return (
    <div className="min-h-screen">
      {/* ─── Hero ─── */}
      <section className="relative overflow-hidden">
        {/* Background gradient */}
        <div className="absolute inset-0 bg-gradient-to-b from-lavender/60 via-page-bg to-page-bg" />
        <div className="absolute left-1/2 top-0 -translate-x-1/2 h-[600px] w-[900px] rounded-full bg-purple/5 blur-3xl" />

        <div className="relative mx-auto max-w-[1240px] px-7 pb-24 pt-8">
          {/* Top nav */}
          <nav className="flex items-center justify-between py-5">
            <div className="flex items-center gap-2.5">
              <div className="flex h-9 w-9 items-center justify-center rounded-xl gradient-purple text-white text-sm font-bold">
                S
              </div>
              <span className="text-xl font-bold tracking-tight text-navy">
                SecureRAG
              </span>
            </div>
            <div className="flex items-center gap-3">
              <Link href="/chat" className="btn-ghost">
                Open App
              </Link>
              <Link href="/chat" className="btn-primary">
                Try the Demo
              </Link>
            </div>
          </nav>

          {/* Hero content */}
          <div className="mt-24 grid items-center gap-16 lg:grid-cols-2">
            <div>
              <p className="kicker mb-4">Permissions-Aware AI</p>
              <h1 className="text-[56px] font-[800] leading-[0.93] tracking-[-0.07em] text-navy lg:text-[68px]">
                The AI only sees
                <br />
                <span className="text-purple">what you can.</span>
              </h1>
              <p className="mt-6 max-w-md text-[17px] leading-[1.65] text-muted">
                SecureRAG pre-filters vector search by document-level
                authorization. Unauthorized content never reaches the LLM
                prompt — not even as retrieval context.
              </p>
              <div className="mt-8 flex flex-wrap gap-3">
                <Link href="/chat" className="btn-primary">
                  <svg className="h-4 w-4" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={2}>
                    <path strokeLinecap="round" strokeLinejoin="round" d="M5.25 5.653c0-.856.917-1.398 1.667-.986l11.54 6.348a1.125 1.125 0 010 1.971l-11.54 6.347a1.125 1.125 0 01-1.667-.985V5.653z" />
                  </svg>
                  Try Live Demo
                </Link>
                <Link href="/admin" className="btn-secondary">
                  <svg className="h-4 w-4" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={2}>
                    <path strokeLinecap="round" strokeLinejoin="round" d="M10.5 6h9.75M10.5 6a1.5 1.5 0 11-3 0m3 0a1.5 1.5 0 10-3 0M3.75 6H7.5m3 12h9.75m-9.75 0a1.5 1.5 0 01-3 0m3 0a1.5 1.5 0 00-3 0m-3.75 0H7.5m9-6h3.75m-3.75 0a1.5 1.5 0 01-3 0m3 0a1.5 1.5 0 00-3 0m-9.75 0h9.75" />
                  </svg>
                  Manage Permissions
                </Link>
              </div>
            </div>

            {/* Hero visual: floating auth card */}
            <div className="relative hidden lg:block">
              <div className="absolute -left-8 top-12 h-72 w-72 rounded-full bg-purple/10 blur-3xl" />
              <div className="relative rotate-1 transform">
                {/* Main card */}
                <div className="rounded-3xl border border-border bg-card p-6 shadow-2xl shadow-purple/5">
                  <div className="flex items-center gap-3 mb-5">
                    <div className="flex h-9 w-9 items-center justify-center rounded-full bg-lavender text-xs font-bold text-navy">
                      AB
                    </div>
                    <div>
                      <p className="text-sm font-semibold text-navy">Alice Brown</p>
                      <p className="text-[11px] text-muted">viewer</p>
                    </div>
                    <span className="badge badge-allowed ml-auto">AUTHORIZED</span>
                  </div>

                  <div className="rounded-2xl bg-page-bg p-4 mb-4">
                    <p className="text-[13px] font-medium text-navy mb-2">Q: What is our Q3 revenue?</p>
                    <p className="text-[13px] leading-relaxed text-muted">
                      Based on the confidential Q3 financial report, total revenue reached
                      <span className="font-semibold text-navy"> $42M</span>,
                      representing a 12% increase…
                    </p>
                  </div>

                  <div className="flex items-center gap-2 mb-3">
                    <span className="badge badge-allowed text-[10px]">
                      <span className="mr-1 inline-block h-1.5 w-1.5 rounded-full bg-success" />
                      2 chunks retrieved
                    </span>
                    <span className="badge badge-blocked text-[10px]">
                      <span className="mr-1 inline-block h-1.5 w-1.5 rounded-full bg-error" />
                      3 chunks blocked
                    </span>
                  </div>

                  <div className="flex gap-2">
                    <span className="rounded-lg bg-lavender px-2.5 py-1 text-[11px] font-medium text-navy">
                      q3-financials.pdf
                    </span>
                  </div>
                </div>

                {/* Floating security badge */}
                <div className="absolute -right-4 -top-4 rounded-2xl border border-border bg-card px-4 py-3 shadow-lg">
                  <div className="flex items-center gap-2">
                    <svg className="h-5 w-5 text-success" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={2}>
                      <path strokeLinecap="round" strokeLinejoin="round" d="M9 12l2 2 4-4m5.618-4.016A11.955 11.955 0 0112 2.944a11.955 11.955 0 01-8.618 3.04A12.02 12.02 0 003 9c0 5.591 3.824 10.29 9 11.622 5.176-1.332 9-6.03 9-11.622 0-1.042-.133-2.052-.382-3.016z" />
                    </svg>
                    <span className="text-[12px] font-semibold text-navy">Zero data leak</span>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </div>
      </section>

      {/* ─── Problem ─── */}
      <section className="section-spacing">
        <div className="mx-auto max-w-[1240px] px-7">
          <div className="mx-auto max-w-2xl text-center">
            <p className="kicker mb-4">The Problem</p>
            <h2 className="text-[40px] font-[800] leading-[0.95] tracking-[-0.065em] text-navy lg:text-[52px]">
              Relevant data isn&apos;t
              <br />
              <span className="text-error">accessible</span> data.
            </h2>
            <p className="mt-5 text-[16px] leading-[1.7] text-muted">
              Traditional RAG retrieves by semantic similarity — not by authorization.
              If your vector store contains confidential documents, any user&apos;s query
              can surface content they were never meant to see.
            </p>
          </div>

          {/* Visual story */}
          <div className="mt-16 grid gap-8 lg:grid-cols-[280px_1fr_280px]">
            {/* Left: Company Documents */}
            <div className="rounded-2xl border border-border bg-card p-6">
              <p className="kicker mb-4">Company Documents</p>
              <div className="space-y-3">
                {[
                  { name: "Q3 Financial Report", locked: true, dept: "Finance" },
                  { name: "Engineering Roadmap", locked: true, dept: "Engineering" },
                  { name: "HR Policies", locked: true, dept: "HR" },
                  { name: "Public Product Docs", locked: false, dept: "Everyone" },
                ].map((doc, i) => (
                  <div key={i} className="flex items-center gap-3 rounded-xl bg-page-bg px-3 py-2.5">
                    {doc.locked ? (
                      <svg className="h-4 w-4 shrink-0 text-muted" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={2}>
                        <path strokeLinecap="round" strokeLinejoin="round" d="M16.5 10.5V6.75a4.5 4.5 0 10-9 0v3.75m-.75 11.25h10.5a2.25 2.25 0 002.25-2.25v-6.75a2.25 2.25 0 00-2.25-2.25H6.75a2.25 2.25 0 00-2.25 2.25v6.75a2.25 2.25 0 002.25 2.25z" />
                      </svg>
                    ) : (
                      <svg className="h-4 w-4 shrink-0 text-success" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={2}>
                        <path strokeLinecap="round" strokeLinejoin="round" d="M3.75 12h16.5m-16.5 3.75h16.5M3.75 19.5h16.5M5.625 4.5h12.75a1.875 1.875 0 010 3.75H5.625a1.875 1.875 0 010-3.75z" />
                      </svg>
                    )}
                    <div className="flex-1 min-w-0">
                      <p className="text-[13px] font-medium text-navy truncate">{doc.name}</p>
                      <p className="text-[11px] text-muted">{doc.dept}</p>
                    </div>
                  </div>
                ))}
              </div>
            </div>

            {/* Center: The vulnerable pipeline */}
            <div className="flex flex-col items-center justify-center">
              {/* Employees */}
              <div className="mb-8 flex items-center gap-6">
                <div className="text-center">
                  <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-full bg-lavender text-sm font-bold text-navy">
                    AB
                  </div>
                  <p className="mt-2 text-[13px] font-semibold text-navy">Alice</p>
                  <p className="text-[11px] text-muted">Finance</p>
                </div>
                <div className="text-center">
                  <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-full bg-lavender text-sm font-bold text-navy">
                    BJ
                  </div>
                  <p className="mt-2 text-[13px] font-semibold text-navy">Bob</p>
                  <p className="text-[11px] text-muted">Engineering</p>
                </div>
              </div>

              <p className="kicker mb-4">Both ask the same question</p>
              <div className="w-full rounded-2xl border border-border bg-page-bg p-5 text-center">
                <p className="text-[15px] font-semibold text-navy">
                  &ldquo;What were our Q3 results?&rdquo;
                </p>
              </div>

              {/* Normal RAG flow */}
              <div className="mt-8 w-full">
                <div className="rounded-2xl border border-error/30 bg-error/5 p-5">
                  <p className="kicker !text-error mb-3">Normal RAG (Vulnerable)</p>
                  <div className="space-y-2">
                    {[
                      "Convert question to embedding",
                      "Vector Search — finds Q3 Financial Report",
                      "Send it to LLM",
                      "LLM answers with $42M revenue",
                    ].map((step, i) => (
                      <div key={i} className="flex items-center gap-3 text-[13px]">
                        <span className={`flex h-6 w-6 shrink-0 items-center justify-center rounded-full text-[11px] font-bold ${
                          i === 1 ? "bg-error text-white" : "bg-error/10 text-error"
                        }`}>
                          {i + 1}
                        </span>
                        <span className={i === 1 ? "font-semibold text-error" : "text-muted"}>
                          {step}
                        </span>
                      </div>
                    ))}
                  </div>
                  <div className="mt-4 rounded-xl bg-error/10 p-3">
                    <p className="text-[13px] font-semibold text-error">
                      Problem: Bob (Engineering) should NOT see Q3 Financials.
                    </p>
                    <p className="mt-1 text-[12px] text-error/70">
                      But the LLM already received the confidential data.
                    </p>
                  </div>
                </div>
              </div>
            </div>

            {/* Right: SecureRAG solution */}
            <div className="flex flex-col justify-center">
              <div className="rounded-2xl border border-success/30 bg-success/5 p-6">
                <p className="kicker !text-success mb-3">SecureRAG (Safe)</p>
                <div className="space-y-2">
                  {[
                    "Resolve: Alice → Finance docs only",
                    "Vector Search constrained to allowed docs",
                    "Bob gets 0 chunks — blocked at DB level",
                    "LLM never sees unauthorized data",
                  ].map((step, i) => (
                    <div key={i} className="flex items-center gap-3 text-[13px]">
                      <span className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-success/10 text-[11px] font-bold text-success">
                        {i + 1}
                      </span>
                      <span className="text-muted">{step}</span>
                    </div>
                  ))}
                </div>
                <div className="mt-4 rounded-xl bg-success/10 p-3">
                  <p className="text-[13px] font-semibold text-success">
                    Result: Authorization enforced at the database level.
                  </p>
                  <p className="mt-1 text-[12px] text-success/70">
                    Unauthorized content never enters the prompt.
                  </p>
                </div>
              </div>
            </div>
          </div>

          {/* Key insight */}
          <div className="mt-12 mx-auto max-w-3xl rounded-2xl border border-border bg-navy-dark p-6 text-center">
            <p className="text-[16px] font-semibold text-white">
              The vulnerability isn&apos;t in the LLM — it&apos;s in the retrieval.
            </p>
            <p className="mt-2 text-[14px] text-white/50">
              If vector search can return it, the LLM will see it. SecureRAG ensures
              unauthorized content never reaches the vector search results in the first place.
            </p>
          </div>
        </div>
      </section>

      {/* ─── Why RAG Is Dangerous ─── */}
      <section className="section-spacing bg-lavender/40">
        <div className="mx-auto max-w-[1240px] px-7">
          <div className="mx-auto max-w-2xl text-center">
            <p className="kicker mb-4">Why Normal RAG Is Dangerous</p>
            <h2 className="text-[40px] font-[800] leading-[0.95] tracking-[-0.065em] text-navy lg:text-[52px]">
              Vector search doesn&apos;t
              <br />
              <span className="text-error">understand</span> permissions.
            </h2>
            <p className="mt-5 text-[16px] leading-[1.7] text-muted">
              Embeddings measure semantic similarity, not authorization.
              A document can be highly relevant to a query without the
              user being allowed to read it.
            </p>
          </div>

          <div className="mt-16 grid items-start gap-8 lg:grid-cols-2">
            {/* Left: The vulnerability explanation */}
            <div className="space-y-6">
              <div className="rounded-2xl border border-border bg-card p-7">
                <h3 className="text-[18px] font-bold tracking-tight text-navy">
                  Similarity doesn&apos;t mean access
                </h3>
                <p className="mt-3 text-[14px] leading-[1.7] text-muted">
                  Suppose <span className="font-semibold text-navy">&ldquo;Q3 Financial Report&rdquo;</span> is
                  highly semantically similar to <span className="font-semibold text-navy">&ldquo;What was our Q3 revenue?&rdquo;</span>
                </p>
                <p className="mt-3 text-[14px] leading-[1.7] text-muted">
                  Vector search says: <span className="font-semibold text-navy">&ldquo;This document is extremely relevant.&rdquo;</span>
                </p>
                <p className="mt-3 text-[14px] leading-[1.7] text-muted">
                  It does <span className="font-semibold text-error">not</span> say: &ldquo;Is Bob allowed to see this?&rdquo;
                </p>
                <p className="mt-4 text-[14px] leading-[1.7] text-muted">
                  In a naive architecture, the confidential document flows straight
                  into the LLM prompt. Once that happens, the security boundary is
                  already breached — the model has the data and will use it in the
                  response.
                </p>
              </div>

              <div className="rounded-2xl border-2 border-error/20 bg-error/5 p-7">
                <div className="flex items-start gap-3">
                  <svg className="mt-0.5 h-6 w-6 shrink-0 text-error" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={2}>
                    <path strokeLinecap="round" strokeLinejoin="round" d="M12 9v3.75m-9.303 3.376c-.866 1.5.217 3.374 1.948 3.374h14.71c1.73 0 2.813-1.874 1.948-3.374L13.949 3.378c-.866-1.5-3.032-1.5-3.898 0L2.697 16.126zM12 15.75h.007v.008H12v-.008z" />
                  </svg>
                  <div>
                    <p className="text-[15px] font-bold text-error">
                      The critical rule
                    </p>
                    <p className="mt-2 text-[14px] leading-[1.7] text-error/80">
                      Unauthorized content must <span className="font-bold">never</span> be included
                      in the LLM prompt. Not &ldquo;try not to leak&rdquo; — never included.
                      Structurally impossible. By construction.
                    </p>
                  </div>
                </div>
              </div>
            </div>

            {/* Right: Vulnerable pipeline diagram */}
            <div className="rounded-2xl border border-border bg-card p-7">
              <p className="kicker mb-6">Naive RAG Pipeline</p>
              <div className="flex flex-col items-center gap-0">
                {[
                  { label: "Question", sub: "\"What was our Q3 revenue?\"", color: "border-border bg-page-bg text-navy" },
                  { label: "Embedding", sub: "Convert to vector", color: "border-border bg-page-bg text-navy" },
                  { label: "Vector Search", sub: "Find most similar documents", color: "border-border bg-page-bg text-navy" },
                  { label: "Q3 Financial Report", sub: "Confidential — $42M revenue", color: "border-error/30 bg-error/10 text-error", highlight: true },
                  { label: "LLM", sub: "Receives confidential data", color: "border-error/30 bg-error/5 text-error" },
                ].map((step, i) => (
                  <div key={i} className="flex flex-col items-center w-full">
                    <div className={`w-full rounded-xl border-2 ${step.color} px-5 py-3.5 ${
                      step.highlight ? "ring-2 ring-error/20" : ""
                    }`}>
                      <div className="flex items-center justify-between">
                        <div>
                          <p className={`text-[14px] font-semibold ${step.highlight ? "text-error" : "text-navy"}`}>
                            {step.label}
                          </p>
                          <p className={`text-[12px] ${step.highlight ? "text-error/70" : "text-muted"}`}>
                            {step.sub}
                          </p>
                        </div>
                        {step.highlight && (
                          <span className="badge badge-blocked text-[10px] shrink-0">LEAKED</span>
                        )}
                      </div>
                    </div>
                    {i < 4 && (
                      <svg className="my-1.5 h-6 w-6 text-border" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={2}>
                        <path strokeLinecap="round" strokeLinejoin="round" d="M12 4.5v15m0 0l6.75-6.75M12 19.5l-6.75-6.75" />
                      </svg>
                    )}
                  </div>
                ))}
              </div>
              <div className="mt-6 rounded-xl border border-error/20 bg-error/5 px-5 py-3.5 text-center">
                <p className="text-[13px] font-semibold text-error">
                  Security boundary breached.
                </p>
                <p className="mt-1 text-[12px] text-error/70">
                  The LLM now has the confidential data and will use it to answer Bob.
                </p>
              </div>
            </div>
          </div>
        </div>
      </section>

      {/* ─── Benefits ─── */}
      <section className="section-spacing bg-navy">
        <div className="mx-auto max-w-[1240px] px-7">
          <div className="mx-auto max-w-2xl text-center">
            <p className="kicker !text-purple-light mb-4">The Solution</p>
            <h2 className="text-[40px] font-[800] leading-[0.95] tracking-[-0.065em] text-white lg:text-[52px]">
              Authorization before
              <br />
              <span className="text-purple-light">retrieval.</span>
            </h2>
            <p className="mt-5 text-[16px] leading-[1.7] text-white/60">
              SecureRAG constrains vector search to only the documents each user is
              authorized to access. Unauthorized content never enters the prompt.
            </p>
          </div>

          <div className="mt-16 grid gap-5 md:grid-cols-2 lg:grid-cols-3">
            {[
              {
                title: "Pre-filtered Vector Search",
                desc: "WHERE document_id = ANY(?) in the pgvector query. The database itself enforces the boundary.",
                icon: "01",
              },
              {
                title: "Semantic Search + Auth",
                desc: "Embeddings find the most relevant chunks. Authorization ensures only permitted ones are returned.",
                icon: "02",
              },
              {
                title: "Safe LLM Context",
                desc: "Every chunk in the prompt is pre-authorized. The model never sees restricted data.",
                icon: "03",
              },
              {
                title: "Source Citations",
                desc: "Every answer cites the specific documents used. Full transparency on what was retrieved.",
                icon: "04",
              },
              {
                title: "Defense in Depth",
                desc: "Pre-filtering at query time plus per-chunk recheck after retrieval. Two layers of protection.",
                icon: "05",
              },
              {
                title: "Swappable Authorization",
                desc: "Clean interface seam. Start relational, evolve to ReBAC (OpenFGA, SpiceDB) without touching retrieval.",
                icon: "06",
              },
            ].map((card, i) => (
              <div
                key={i}
                className="rounded-2xl border border-white/10 bg-white/5 p-7 backdrop-blur-sm transition-all hover:border-purple/30 hover:bg-white/8"
              >
                <span className="text-[32px] font-[800] tracking-tight text-purple-light/40">
                  {card.icon}
                </span>
                <h3 className="mt-3 text-[17px] font-bold tracking-tight text-white">
                  {card.title}
                </h3>
                <p className="mt-2 text-[14px] leading-[1.65] text-white/50">
                  {card.desc}
                </p>
              </div>
            ))}
          </div>
        </div>
      </section>

      {/* ─── Interactive Demo CTA ─── */}
      <section className="section-spacing">
        <div className="mx-auto max-w-[1240px] px-7">
          <div className="mx-auto max-w-3xl text-center">
            <p className="kicker mb-4">See It In Action</p>
            <h2 className="text-[40px] font-[800] leading-[0.95] tracking-[-0.065em] text-navy lg:text-[52px]">
              Try the live
              <br />
              <span className="text-purple">permission demo.</span>
            </h2>
            <p className="mt-5 text-[16px] leading-[1.7] text-muted">
              Switch between users. Ask the same question. Watch the answer change
              based on who&apos;s asking — because the retrieval itself is filtered.
            </p>
          </div>

          <div className="mt-12 grid gap-6 md:grid-cols-2">
            {/* Alice card */}
            <div className="rounded-3xl border border-border bg-card p-7 transition-all hover:shadow-xl hover:shadow-success/5">
              <div className="flex items-center gap-3 mb-5">
                <div className="flex h-10 w-10 items-center justify-center rounded-full bg-lavender text-sm font-bold text-navy">
                  AB
                </div>
                <div>
                  <p className="font-semibold text-navy">Alice Brown</p>
                  <p className="text-[12px] text-muted">Viewer — Q3 Financials</p>
                </div>
                <span className="badge badge-allowed ml-auto">
                  <span className="mr-1 inline-block h-1.5 w-1.5 rounded-full bg-success" />
                  Authorized
                </span>
              </div>
              <div className="rounded-2xl bg-page-bg p-5 mb-4">
                <p className="text-[13px] font-medium text-navy mb-2">Q: What is our Q3 revenue?</p>
                <p className="text-[14px] leading-relaxed text-muted">
                  Total Q3 revenue reached <span className="font-semibold text-navy">$42M</span>, a 12% increase driven by enterprise expansion…
                </p>
              </div>
              <div className="flex flex-wrap gap-2">
                <span className="badge badge-allowed text-[10px]">2 chunks allowed</span>
                <span className="badge badge-blocked text-[10px]">3 chunks blocked</span>
              </div>
            </div>

            {/* Bob card */}
            <div className="rounded-3xl border border-border bg-card p-7 transition-all hover:shadow-xl hover:shadow-error/5">
              <div className="flex items-center gap-3 mb-5">
                <div className="flex h-10 w-10 items-center justify-center rounded-full bg-lavender text-sm font-bold text-navy">
                  BJ
                </div>
                <div>
                  <p className="font-semibold text-navy">Bob Johnson</p>
                  <p className="text-[12px] text-muted">Viewer — Engineering Roadmap</p>
                </div>
                <span className="badge badge-blocked ml-auto">
                  <span className="mr-1 inline-block h-1.5 w-1.5 rounded-full bg-error" />
                  No Access
                </span>
              </div>
              <div className="rounded-2xl bg-page-bg p-5 mb-4">
                <p className="text-[13px] font-medium text-navy mb-2">Q: What is our Q3 revenue?</p>
                <p className="text-[14px] leading-relaxed text-muted italic">
                  &ldquo;You don&apos;t have access to any documents containing this information.&rdquo;
                </p>
              </div>
              <div className="flex flex-wrap gap-2">
                <span className="badge badge-blocked text-[10px]">0 chunks allowed</span>
              </div>
            </div>
          </div>

          <div className="mt-10 text-center">
            <Link href="/chat" className="btn-primary">
              <svg className="h-4 w-4" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={2}>
                <path strokeLinecap="round" strokeLinejoin="round" d="M5.25 5.653c0-.856.917-1.398 1.667-.986l11.54 6.348a1.125 1.125 0 010 1.971l-11.54 6.347a1.125 1.125 0 01-1.667-.985V5.653z" />
              </svg>
              Open Interactive Demo
            </Link>
          </div>
        </div>
      </section>

      {/* ─── Architecture ─── */}
      <section className="section-spacing bg-lavender/40">
        <div className="mx-auto max-w-[1240px] px-7">
          <div className="mx-auto max-w-2xl text-center">
            <p className="kicker mb-4">Architecture</p>
            <h2 className="text-[40px] font-[800] leading-[0.95] tracking-[-0.065em] text-navy lg:text-[48px]">
              How it works.
            </h2>
          </div>

          <div className="mt-16 grid gap-5 md:grid-cols-4">
            {[
              {
                step: "1",
                title: "User Query",
                desc: "Question arrives with user identity header",
                color: "bg-navy text-white",
              },
              {
                step: "2",
                title: "Authorization",
                desc: "Resolve all document IDs this user can access",
                color: "gradient-purple text-white",
              },
              {
                step: "3",
                title: "Vector Search",
                desc: "pgvector similarity search constrained to allowed docs",
                color: "bg-navy text-white",
              },
              {
                step: "4",
                title: "LLM Response",
                desc: "Only authorized context reaches the model. Answer with citations.",
                color: "gradient-purple text-white",
              },
            ].map((item, i) => (
              <div key={i} className="relative">
                {i < 3 && (
                  <div className="absolute right-0 top-1/2 hidden h-px w-5 -translate-y-1/2 bg-border md:block" />
                )}
                <div className="rounded-2xl border border-border bg-card p-6 text-center">
                  <div
                    className={`mx-auto mb-4 flex h-10 w-10 items-center justify-center rounded-full text-sm font-bold ${item.color}`}
                  >
                    {item.step}
                  </div>
                  <h3 className="text-[15px] font-bold tracking-tight text-navy">
                    {item.title}
                  </h3>
                  <p className="mt-1.5 text-[13px] leading-[1.6] text-muted">
                    {item.desc}
                  </p>
                </div>
              </div>
            ))}
          </div>

          {/* SQL preview */}
          <div className="mt-10 mx-auto max-w-2xl">
            <div className="rounded-2xl border border-border bg-navy-dark p-5 font-mono text-[13px] leading-relaxed">
              <p className="text-purple-light/60 mb-1">-- The core security constraint:</p>
              <p>
                <span className="text-purple-light">SELECT</span>{" "}
                <span className="text-white/80">chunk_id, content,</span>{" "}
                <span className="text-success">embedding &lt;=&gt; $1</span>{" "}
                <span className="text-white/80">AS distance</span>
              </p>
              <p>
                <span className="text-purple-light">FROM</span>{" "}
                <span className="text-white/80">document_chunks</span>
              </p>
              <p>
                <span className="text-purple-light">WHERE</span>{" "}
                <span className="text-success">document_id = ANY($2)</span>{" "}
                <span className="text-purple-light/60">-- ← authorization boundary</span>
              </p>
              <p>
                <span className="text-purple-light">ORDER BY</span>{" "}
                <span className="text-white/80">distance</span>{" "}
                <span className="text-purple-light">LIMIT</span>{" "}
                <span className="text-white/80">$3</span>
              </p>
            </div>
          </div>
        </div>
      </section>

      {/* ─── Security Guarantees ─── */}
      <section className="section-spacing">
        <div className="mx-auto max-w-[1240px] px-7">
          <div className="grid items-center gap-16 lg:grid-cols-2">
            <div>
              <p className="kicker mb-4">Security Guarantees</p>
              <h2 className="text-[40px] font-[800] leading-[0.95] tracking-[-0.065em] text-navy lg:text-[48px]">
                Trust the
                <br />
                <span className="text-purple">architecture.</span>
              </h2>
              <p className="mt-5 text-[16px] leading-[1.7] text-muted">
                Security isn&apos;t a feature — it&apos;s a structural property.
                These guarantees are enforced by the retrieval pipeline, not by prompt instructions.
              </p>
            </div>

            <div className="space-y-4">
              {[
                {
                  label: "Authorization Boundary",
                  desc: "WHERE document_id = ANY(?) constrains the database query itself. The vector index never returns unauthorized rows.",
                  color: "border-l-purple",
                },
                {
                  label: "Defense in Depth",
                  desc: "Post-retrieval per-chunk recheck catches any edge case. Two independent authorization checks per query.",
                  color: "border-l-navy",
                },
                {
                  label: "Zero Prompt Injection",
                  desc: "Unauthorized content never enters the LLM context window. No prompt guardrails needed — the data simply isn't there.",
                  color: "border-l-success",
                },
                {
                  label: "Audit Trail",
                  desc: "Every query logs candidate chunks, authorized chunks, and timing. Full visibility into what the AI saw.",
                  color: "border-l-purple-light",
                },
              ].map((item, i) => (
                <div
                  key={i}
                  className={`rounded-xl border border-border border-l-4 ${item.color} bg-card p-5`}
                >
                  <h3 className="text-[15px] font-bold tracking-tight text-navy">
                    {item.label}
                  </h3>
                  <p className="mt-1 text-[13px] leading-[1.6] text-muted">
                    {item.desc}
                  </p>
                </div>
              ))}
            </div>
          </div>
        </div>
      </section>

      {/* ─── Roadmap ─── */}
      <section className="section-spacing bg-navy">
        <div className="mx-auto max-w-[1240px] px-7">
          <div className="mx-auto max-w-2xl text-center">
            <p className="kicker !text-purple-light mb-4">Evolution</p>
            <h2 className="text-[40px] font-[800] leading-[0.95] tracking-[-0.065em] text-white lg:text-[48px]">
              Built to scale.
            </h2>
          </div>

          <div className="mt-16 grid gap-5 md:grid-cols-3">
            {[
              {
                phase: "Phase 1",
                title: "MVP",
                status: "Shipped",
                items: [
                  "Document upload & ingestion",
                  "Token-based chunking",
                  "pgvector similarity search",
                  "Pre-filtered authorization",
                  "Per-chunk recheck",
                  "Interactive demo UI",
                ],
                current: true,
              },
              {
                phase: "Phase 2",
                title: "Scale",
                status: "Next",
                items: [
                  "Async ingestion via Kafka",
                  "Redis caching layer",
                  "Batch embedding pipeline",
                  "Document versioning",
                  "Usage analytics",
                ],
                current: false,
              },
              {
                phase: "Phase 3",
                title: "Enterprise",
                status: "Future",
                items: [
                  "ReBAC via OpenFGA/SpiceDB",
                  "SSO / SAML integration",
                  "Multi-tenant isolation",
                  "Compliance audit logs",
                  "Self-hosted deployment",
                ],
                current: false,
              },
            ].map((phase, i) => (
              <div
                key={i}
                className={`rounded-2xl border p-7 ${
                  phase.current
                    ? "border-purple/30 bg-white/10"
                    : "border-white/10 bg-white/5"
                }`}
              >
                <div className="flex items-center justify-between mb-4">
                  <p className="text-[11px] font-bold tracking-widest uppercase text-purple-light/70">
                    {phase.phase}
                  </p>
                  <span
                    className={`badge text-[10px] ${
                      phase.current
                        ? "bg-success/20 text-success"
                        : "bg-white/10 text-white/50"
                    }`}
                  >
                    {phase.status}
                  </span>
                </div>
                <h3 className="text-[22px] font-bold tracking-tight text-white">
                  {phase.title}
                </h3>
                <ul className="mt-4 space-y-2">
                  {phase.items.map((item, j) => (
                    <li
                      key={j}
                      className="flex items-start gap-2 text-[13px] text-white/60"
                    >
                      <svg
                        className={`mt-0.5 h-4 w-4 shrink-0 ${
                          phase.current ? "text-success" : "text-white/30"
                        }`}
                        fill="none"
                        viewBox="0 0 24 24"
                        stroke="currentColor"
                        strokeWidth={2}
                      >
                        <path
                          strokeLinecap="round"
                          strokeLinejoin="round"
                          d={
                            phase.current
                              ? "M9 12l2 2 4-4"
                              : "M12 6v12m6-6H6"
                          }
                        />
                      </svg>
                      {item}
                    </li>
                  ))}
                </ul>
              </div>
            ))}
          </div>
        </div>
      </section>

      {/* ─── CTA ─── */}
      <section className="py-32">
        <div className="mx-auto max-w-[1240px] px-7 text-center">
          <h2 className="text-[48px] font-[800] leading-[0.93] tracking-[-0.07em] text-navy lg:text-[60px]">
            Stop hoping the LLM
            <br />
            <span className="text-purple">forgets the secrets.</span>
          </h2>
          <p className="mx-auto mt-5 max-w-lg text-[17px] leading-[1.65] text-muted">
            SecureRAG guarantees it structurally. Unauthorized content never
            reaches the prompt — by construction, not by instruction.
          </p>
          <div className="mt-10 flex flex-wrap items-center justify-center gap-4">
            <Link href="/chat" className="btn-primary">
              <svg className="h-4 w-4" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={2}>
                <path strokeLinecap="round" strokeLinejoin="round" d="M5.25 5.653c0-.856.917-1.398 1.667-.986l11.54 6.348a1.125 1.125 0 010 1.971l-11.54 6.347a1.125 1.125 0 01-1.667-.985V5.653z" />
              </svg>
              Try the Demo
            </Link>
            <Link href="/admin" className="btn-secondary">
              Manage Documents & Permissions
            </Link>
          </div>
        </div>
      </section>

      {/* ─── Footer ─── */}
      <footer className="border-t border-border py-8">
        <div className="mx-auto max-w-[1240px] px-7 flex items-center justify-between">
          <div className="flex items-center gap-2">
            <div className="flex h-6 w-6 items-center justify-center rounded-md gradient-purple text-white text-[10px] font-bold">
              S
            </div>
            <span className="text-sm font-semibold text-navy">SecureRAG</span>
          </div>
          <p className="text-[12px] text-muted">
            Permissions-aware RAG platform
          </p>
        </div>
      </footer>
    </div>
  );
}
