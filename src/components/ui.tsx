import Link from "next/link";
import type { ReactNode } from "react";
import { BRAND } from "@/lib/brand";

export const inputClass =
  "w-full rounded-xl border border-white/10 bg-white/[0.04] px-3.5 py-2.5 text-sm text-white outline-none transition placeholder:text-white/30 focus:border-violet-400/60 focus:bg-white/[0.06] focus:ring-2 focus:ring-violet-500/20";

export const labelClass = "mb-1.5 block text-[11px] font-semibold uppercase tracking-[0.14em] text-mist";

export function Logo({ href = "/", compact = false }: { href?: string; compact?: boolean }) {
  return (
    <Link href={href} className="group inline-flex items-center gap-2.5" aria-label={`${BRAND.name} — на главную`}>
      <span className="orb-core relative flex h-8 w-8 items-center justify-center rounded-full transition group-hover:scale-105">
        <span className="h-1.5 w-1.5 rounded-full bg-white/95" />
      </span>
      {!compact && (
        <span className="text-[17px] font-extrabold tracking-tight text-white">
          {BRAND.wordmark}<span className="text-violet-400">.</span>
        </span>
      )}
    </Link>
  );
}

type ButtonVariant = "primary" | "secondary" | "ghost" | "danger";

const buttonVariants: Record<ButtonVariant, string> = {
  primary:
    "bg-gradient-to-r from-violet-500 via-indigo-500 to-cyan-500 text-white shadow-[0_10px_30px_-10px_rgba(139,92,246,0.8)] hover:brightness-110",
  secondary:
    "border border-white/12 bg-white/[0.05] text-white hover:border-white/25 hover:bg-white/[0.09]",
  ghost: "text-mist hover:bg-white/[0.06] hover:text-white",
  danger:
    "border border-rose-500/30 bg-rose-500/10 text-rose-200 hover:border-rose-400/50 hover:bg-rose-500/20",
};

const buttonBase =
  "inline-flex items-center justify-center gap-2 rounded-xl px-4 py-2.5 text-sm font-semibold transition disabled:cursor-not-allowed disabled:opacity-50";

export function Button({
  variant = "primary",
  className = "",
  children,
  ...props
}: React.ButtonHTMLAttributes<HTMLButtonElement> & { variant?: ButtonVariant }) {
  return (
    <button className={`${buttonBase} ${buttonVariants[variant]} ${className}`} {...props}>
      {children}
    </button>
  );
}

export function ButtonLink({
  href,
  variant = "primary",
  className = "",
  children,
}: {
  href: string;
  variant?: ButtonVariant;
  className?: string;
  children: ReactNode;
}) {
  return (
    <Link href={href} className={`${buttonBase} ${buttonVariants[variant]} ${className}`}>
      {children}
    </Link>
  );
}

export function Card({ className = "", children }: { className?: string; children: ReactNode }) {
  return <div className={`glass rounded-2xl ${className}`}>{children}</div>;
}

const badgeTones: Record<string, string> = {
  violet: "border-violet-400/30 bg-violet-500/12 text-violet-200",
  cyan: "border-cyan-400/30 bg-cyan-500/12 text-cyan-200",
  emerald: "border-emerald-400/30 bg-emerald-500/12 text-emerald-200",
  amber: "border-amber-400/30 bg-amber-500/12 text-amber-200",
  rose: "border-rose-400/30 bg-rose-500/12 text-rose-200",
  neutral: "border-white/12 bg-white/[0.06] text-white/70",
};

export function Badge({
  children,
  tone = "neutral",
  className = "",
}: {
  children: ReactNode;
  tone?: keyof typeof badgeTones;
  className?: string;
}) {
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-[11px] font-semibold ${badgeTones[tone]} ${className}`}
    >
      {children}
    </span>
  );
}

export function Field({
  label,
  hint,
  children,
  htmlFor,
}: {
  label: string;
  hint?: string;
  children: ReactNode;
  htmlFor?: string;
}) {
  return (
    <div>
      <label htmlFor={htmlFor} className={labelClass}>
        {label}
      </label>
      {children}
      {hint && <p className="mt-1.5 text-xs text-white/35">{hint}</p>}
    </div>
  );
}

export function SectionHeading({
  eyebrow,
  title,
  description,
  action,
}: {
  eyebrow?: string;
  title: string;
  description?: string;
  action?: ReactNode;
}) {
  return (
    <div className="mb-6 flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
      <div>
        {eyebrow && (
          <p className="mb-2 text-[11px] font-bold uppercase tracking-[0.22em] text-violet-300/80">{eyebrow}</p>
        )}
        <h1 className="text-2xl font-extrabold tracking-tight text-white sm:text-3xl">{title}</h1>
        {description && <p className="mt-2 max-w-2xl text-sm leading-relaxed text-mist">{description}</p>}
      </div>
      {action && <div className="shrink-0">{action}</div>}
    </div>
  );
}

export function StatCard({
  label,
  value,
  hint,
  icon,
}: {
  label: string;
  value: ReactNode;
  hint?: string;
  icon?: ReactNode;
}) {
  return (
    <Card className="p-4 sm:p-5">
      <div className="flex items-start justify-between gap-3">
        <p className="text-[11px] font-semibold uppercase tracking-[0.14em] text-mist">{label}</p>
        {icon && <span className="text-violet-300/70">{icon}</span>}
      </div>
      <p className="mt-3 text-2xl font-extrabold tracking-tight text-white">{value}</p>
      {hint && <p className="mt-1 text-xs text-white/40">{hint}</p>}
    </Card>
  );
}

export function EmptyState({
  icon,
  title,
  description,
  action,
}: {
  icon?: ReactNode;
  title: string;
  description: string;
  action?: ReactNode;
}) {
  return (
    <Card className="flex flex-col items-center justify-center px-6 py-14 text-center">
      {icon && (
        <div className="mb-4 flex h-12 w-12 items-center justify-center rounded-2xl border border-white/10 bg-white/[0.04] text-violet-300">
          {icon}
        </div>
      )}
      <p className="text-base font-bold text-white">{title}</p>
      <p className="mt-1.5 max-w-sm text-sm text-mist">{description}</p>
      {action && <div className="mt-5">{action}</div>}
    </Card>
  );
}

export function PageBackground() {
  return (
    <div aria-hidden className="pointer-events-none fixed inset-0 overflow-hidden">
      <div className="absolute inset-0 grid-lines opacity-70" />
      <div className="absolute -left-32 top-[-10rem] h-[28rem] w-[28rem] rounded-full bg-violet-600/20 blur-[120px]" />
      <div className="absolute right-[-8rem] top-1/3 h-[26rem] w-[26rem] rounded-full bg-cyan-500/12 blur-[130px]" />
      <div className="absolute bottom-[-10rem] left-1/3 h-[24rem] w-[24rem] rounded-full bg-fuchsia-600/10 blur-[130px]" />
    </div>
  );
}
