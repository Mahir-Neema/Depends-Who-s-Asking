"use client";
import Link from "next/link";
import { usePathname } from "next/navigation";
import UserSwitcher from "./UserSwitcher";

export default function Navbar() {
  const pathname = usePathname();

  const links = [
    { href: "/chat", label: "Chat" },
    { href: "/admin", label: "Admin" },
  ];

  return (
    <nav className="sticky top-0 z-30 border-b border-border/70 bg-card/80 backdrop-blur-xl">
      <div className="mx-auto flex max-w-[1240px] items-center justify-between px-7 py-3">
        <div className="flex items-center gap-8">
          <Link href="/" className="flex items-center gap-2.5 group">
            <div className="flex h-8 w-8 items-center justify-center rounded-lg gradient-purple text-white text-sm font-bold shadow-sm">
              S
            </div>
            <span className="text-lg font-bold tracking-tight text-navy">
              SecureRAG
            </span>
          </Link>
          <div className="hidden items-center gap-1 sm:flex">
            {links.map((link) => {
              const active = pathname === link.href;
              return (
                <Link
                  key={link.href}
                  href={link.href}
                  className={`rounded-full px-4 py-1.5 text-[13px] font-medium transition-all ${
                    active
                      ? "bg-navy text-white"
                      : "text-muted hover:bg-lavender hover:text-navy"
                  }`}
                >
                  {link.label}
                </Link>
              );
            })}
          </div>
        </div>
        <UserSwitcher />
      </div>
    </nav>
  );
}
