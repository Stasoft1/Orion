"use client";

import { Eye, EyeOff, Lock, Mail, User } from "lucide-react";
import { useRouter } from "next/navigation";
import { useState } from "react";

import { Button, inputClass, labelClass } from "@/components/ui";

export function AuthForm({ initialMode = "login" }: { initialMode?: "login" | "signup" }) {
  const router = useRouter();
  const [mode, setMode] = useState<"login" | "signup">(initialMode);
  const [name, setName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [showPassword, setShowPassword] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  function switchMode(next: "login" | "signup") {
    setMode(next);
    setError(null);
  }

  async function submit(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError(null);
    setLoading(true);
    try {
      const response = await fetch(`/api/auth/${mode === "signup" ? "signup" : "login"}`, {
        method: "POST",
        headers: { "content-type": "application/json" },
        body: JSON.stringify(mode === "signup" ? { name, email, password } : { email, password }),
      });
      const data = await response.json().catch(() => ({}));
      if (!response.ok) {
        setError(data?.error ?? "Что-то пошло не так. Попробуйте ещё раз.");
        return;
      }
      router.push("/dashboard");
      router.refresh();
    } catch {
      setError("Не удалось связаться с сервером.");
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="w-full max-w-md">
      <div className="glass rounded-3xl p-6 sm:p-8">
        <div className="mb-6 grid grid-cols-2 gap-1 rounded-xl border border-white/10 bg-black/30 p-1">
          {[
            { key: "login" as const, label: "Вход" },
            { key: "signup" as const, label: "Регистрация" },
          ].map((tab) => (
            <button
              key={tab.key}
              type="button"
              onClick={() => switchMode(tab.key)}
              className={`rounded-lg px-3 py-2 text-sm font-semibold transition ${
                mode === tab.key ? "bg-white/[0.09] text-white" : "text-mist hover:text-white"
              }`}
            >
              {tab.label}
            </button>
          ))}
        </div>

        <h1 className="text-2xl font-extrabold tracking-tight text-white">
          {mode === "signup" ? "Создайте свой помощник" : "С возвращением"}
        </h1>
        <p className="mt-1.5 text-sm text-mist">
          {mode === "signup"
            ? "Аккаунт, команды и API-ключ появятся сразу после регистрации."
            : "Войдите, чтобы управлять командами, памятью и API-ключами."}
        </p>

        <form onSubmit={submit} className="mt-6 space-y-4">
          {mode === "signup" && (
            <div>
              <label htmlFor="name" className={labelClass}>
                Имя
              </label>
              <div className="relative">
                <User size={16} className="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-white/30" />
                <input
                  id="name"
                  className={`${inputClass} pl-10`}
                  placeholder="Как обращаться к вам"
                  value={name}
                  onChange={(event) => setName(event.target.value)}
                  required
                  minLength={2}
                  autoComplete="name"
                />
              </div>
            </div>
          )}

          <div>
            <label htmlFor="email" className={labelClass}>
              Email
            </label>
            <div className="relative">
              <Mail size={16} className="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-white/30" />
              <input
                id="email"
                type="email"
                className={`${inputClass} pl-10`}
                placeholder="you@example.com"
                value={email}
                onChange={(event) => setEmail(event.target.value)}
                required
                autoComplete="email"
              />
            </div>
          </div>

          <div>
            <label htmlFor="password" className={labelClass}>
              Пароль
            </label>
            <div className="relative">
              <Lock size={16} className="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-white/30" />
              <input
                id="password"
                type={showPassword ? "text" : "password"}
                className={`${inputClass} pl-10 pr-11`}
                placeholder={mode === "signup" ? "Минимум 6 символов" : "Ваш пароль"}
                value={password}
                onChange={(event) => setPassword(event.target.value)}
                required
                minLength={6}
                autoComplete={mode === "signup" ? "new-password" : "current-password"}
              />
              <button
                type="button"
                onClick={() => setShowPassword((value) => !value)}
                className="absolute right-3 top-1/2 -translate-y-1/2 rounded p-1 text-white/40 transition hover:text-white"
                aria-label={showPassword ? "Скрыть пароль" : "Показать пароль"}
              >
                {showPassword ? <EyeOff size={16} /> : <Eye size={16} />}
              </button>
            </div>
          </div>

          {error && (
            <div className="rounded-xl border border-rose-500/30 bg-rose-500/10 px-3.5 py-2.5 text-sm text-rose-200">
              {error}
            </div>
          )}

          <Button type="submit" className="w-full" disabled={loading}>
            {loading ? "Подождите…" : mode === "signup" ? "Создать аккаунт" : "Войти"}
          </Button>
        </form>

        <p className="mt-5 text-center text-xs text-white/35">
          {mode === "signup" ? "Уже есть аккаунт?" : "Ещё нет аккаунта?"}{" "}
          <button
            type="button"
            onClick={() => switchMode(mode === "signup" ? "login" : "signup")}
            className="font-semibold text-violet-300 transition hover:text-violet-200"
          >
            {mode === "signup" ? "Войти" : "Создать"}
          </button>
        </p>
      </div>

      <p className="mt-4 text-center text-[11px] leading-relaxed text-white/30">
        Данные хранятся в PostgreSQL. Пароль хешируется bcrypt — в открытом виде не сохраняется.
      </p>
    </div>
  );
}
