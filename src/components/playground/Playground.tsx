"use client";

import { AudioLines, Brain, ChevronDown, Mic, Send, Sparkles, Volume2 } from "lucide-react";
import { useEffect, useRef, useState } from "react";

import { CopyButton } from "@/components/CopyButton";
import { Badge, Button, Card } from "@/components/ui";

type Entity = { type: string; value: string };

type Result = {
  input: string;
  response: string;
  matchedCommand: { name: string; wakeWord: string; category: string } | null;
  confidence: number;
  entities: Entity[];
  memory: { key: string; value: string } | null;
  suggestions: string[];
  timestamp: string;
};

type RecognitionResultEvent = {
  results: { [index: number]: { [index: number]: { transcript: string } }; length: number };
};

type Recognition = {
  lang: string;
  interimResults: boolean;
  continuous: boolean;
  onresult: ((event: RecognitionResultEvent) => void) | null;
  onerror: (() => void) | null;
  onend: (() => void) | null;
  start: () => void;
  stop: () => void;
};

type RecognitionCtor = new () => Recognition;

const defaultPhrases = ["какая погода", "напомни", "включи музыку", "имя"];

export function Playground({ phrases = [] }: { phrases?: string[] }) {
  const [text, setText] = useState("");
  const [result, setResult] = useState<Result | null>(null);
  const [loading, setLoading] = useState(false);
  const [listening, setListening] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [spoken, setSpoken] = useState(false);
  const recognition = useRef<Recognition | null>(null);

  const suggestions = phrases.length ? phrases : defaultPhrases;

  useEffect(() => {
    return () => {
      recognition.current?.stop();
      if (typeof window !== "undefined" && "speechSynthesis" in window) {
        window.speechSynthesis.cancel();
      }
    };
  }, []);

  function startListening() {
    const speechWindow = window as unknown as {
      SpeechRecognition?: RecognitionCtor;
      webkitSpeechRecognition?: RecognitionCtor;
    };
    const Ctor = speechWindow.SpeechRecognition ?? speechWindow.webkitSpeechRecognition;

    if (!Ctor) {
      setError("Голосовой ввод доступен в Chrome на Android. Можно просто ввести фразу ниже.");
      return;
    }

    const instance = new Ctor();
    instance.lang = "ru-RU";
    instance.interimResults = true;
    instance.continuous = false;
    instance.onresult = (event) => {
      let transcript = "";
      for (let index = 0; index < event.results.length; index += 1) {
        transcript += event.results[index][0].transcript;
      }
      setText(transcript.trim());
    };
    instance.onerror = () => {
      setListening(false);
      setError("Микрофон недоступен. Разрешите доступ к микрофону в браузере.");
    };
    instance.onend = () => {
      setListening(false);
      recognition.current = null;
    };

    instance.start();
    recognition.current = instance;
    setListening(true);
    setError(null);
  }

  function toggleMic() {
    if (listening) {
      recognition.current?.stop();
      setListening(false);
      return;
    }
    startListening();
  }

  async function send() {
    const value = text.trim();
    if (!value) return;
    setLoading(true);
    setError(null);
    try {
      const response = await fetch("/api/v1/respond", {
        method: "POST",
        headers: { "content-type": "application/json" },
        body: JSON.stringify({ text: value }),
      });
      const data = await response.json().catch(() => ({}));
      if (!response.ok) {
        setError(data?.message ?? "API вернул ошибку. Проверьте подключение.");
        return;
      }
      setResult(data as Result);
      if (data?.suggestions?.length) {
        setText("");
      }
    } catch {
      setError("Не удалось связаться с сервером.");
    } finally {
      setLoading(false);
    }
  }

  function speak(value: string) {
    if (!("speechSynthesis" in window)) {
      setError("Озвучивание не поддерживается этим браузером.");
      return;
    }
    window.speechSynthesis.cancel();
    const utterance = new SpeechSynthesisUtterance(value);
    utterance.lang = "ru-RU";
    utterance.rate = 1;
    window.speechSynthesis.speak(utterance);
    setSpoken(true);
    setTimeout(() => setSpoken(false), 2500);
  }

  return (
    <div className="grid gap-4 lg:grid-cols-[0.85fr_1.15fr]">
      <Card className="flex flex-col items-center p-5">
        <div className="relative my-2 flex items-center justify-center">
          {listening && (
            <>
              <span className="animate-pulse-ring absolute inset-0 rounded-full border border-violet-400/40" />
              <span
                className="animate-pulse-ring absolute inset-0 rounded-full border border-cyan-300/30"
                style={{ animationDelay: "1.2s" }}
              />
            </>
          )}
          <button
            type="button"
            onClick={toggleMic}
            aria-label={listening ? "Остановить запись" : "Говорить"}
            className={`orb-core relative flex h-24 w-24 items-center justify-center rounded-full transition ${
              listening ? "scale-105" : "hover:scale-105"
            }`}
          >
            <Mic size={28} className="text-white" />
          </button>
        </div>

        <p className="text-sm font-semibold text-white">{listening ? "Слушаю…" : "Нажмите, чтобы говорить"}</p>
        <p className="mt-1 text-center text-[11px] text-white/35">Chrome · Android · Web Speech API</p>

        <textarea
          value={text}
          onChange={(event) => setText(event.target.value)}
          rows={3}
          placeholder="«Какая сегодня погода?»"
          className="mt-4 w-full resize-none rounded-xl border border-white/10 bg-white/[0.04] px-3.5 py-2.5 text-sm text-white outline-none transition placeholder:text-white/30 focus:border-violet-400/60 focus:bg-white/[0.06]"
        />

        <Button className="mt-2 w-full" onClick={send} disabled={loading || !text.trim()}>
          {loading ? (
            "Отправляем…"
          ) : (
            <>
              <Send size={16} />
              Отправить помощнику
            </>
          )}
        </Button>

        {error && (
          <p className="mt-2 rounded-lg border border-rose-500/30 bg-rose-500/10 px-3 py-2 text-xs text-rose-200">
            {error}
          </p>
        )}

        <div className="mt-5 w-full">
          <p className="text-[10px] font-semibold uppercase tracking-[0.16em] text-white/30">Быстрые фразы</p>
          <div className="mt-2 flex flex-wrap gap-1.5">
            {suggestions.map((phrase) => (
              <button
                key={phrase}
                type="button"
                onClick={() => setText(phrase)}
                className="rounded-full border border-white/10 bg-white/[0.04] px-2.5 py-1 font-mono text-[10px] text-white/55 transition hover:border-violet-400/40 hover:text-white"
              >
                {phrase}
              </button>
            ))}
          </div>
        </div>
      </Card>

      <div className="space-y-4">
        {result ? (
          <Card className="p-5">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <Badge tone={result.matchedCommand ? "emerald" : "neutral"}>
                <Sparkles size={11} />
                {result.matchedCommand ? "Команда найдена" : "Ответ из памяти"}
              </Badge>
              <span className="font-mono text-[10px] text-white/35">{result.confidence}% уверенность</span>
            </div>

            <p className="mt-3 text-[10px] uppercase tracking-[0.16em] text-white/30">Вы сказали</p>
            <p className="mt-1 text-sm text-white/80">«{result.input}»</p>

            <div className="mt-3 rounded-xl border border-violet-400/25 bg-violet-500/10 p-3.5">
              <p className="text-[10px] uppercase tracking-[0.16em] text-violet-300/70">Ответ ассистента</p>
              <p className="mt-1.5 text-base font-semibold leading-relaxed text-white">{result.response}</p>
            </div>

            <div className="mt-3 h-1.5 w-full overflow-hidden rounded-full bg-white/10">
              <div
                className="h-full rounded-full bg-gradient-to-r from-violet-400 via-fuchsia-400 to-cyan-300 transition-all"
                style={{ width: `${result.confidence}%` }}
              />
            </div>

            <div className="mt-3 flex flex-wrap gap-1.5">
              {result.matchedCommand && (
                <span className="rounded-md border border-white/10 bg-white/[0.05] px-2 py-1 text-[10px] text-white/60">
                  {result.matchedCommand.name} · {result.matchedCommand.category}
                </span>
              )}
              {result.memory && (
                <span className="inline-flex items-center gap-1 rounded-md border border-cyan-400/25 bg-cyan-500/10 px-2 py-1 text-[10px] text-cyan-200">
                  <Brain size={11} />
                  {result.memory.key}: {result.memory.value}
                </span>
              )}
              {result.entities.map((entity, index) => (
                <span
                  key={`${entity.type}-${index}`}
                  className="rounded-md border border-white/10 bg-white/[0.05] px-2 py-1 font-mono text-[10px] text-white/45"
                >
                  {entity.type}: {entity.value}
                </span>
              ))}
            </div>

            <div className="mt-4 flex flex-wrap items-center gap-2">
              <Button type="button" variant="secondary" onClick={() => speak(result.response)}>
                <Volume2 size={16} />
                {spoken ? "Озвучиваем…" : "Озвучить"}
              </Button>
              <CopyButton value={result.response} label="Копировать ответ" />
            </div>

            <details className="mt-4 rounded-xl border border-white/8 bg-black/30">
              <summary className="flex cursor-pointer items-center gap-1.5 px-3 py-2 text-[11px] font-semibold text-mist">
                <ChevronDown size={13} />
                Сырой JSON ответа
              </summary>
              <pre className="overflow-x-auto border-t border-white/8 p-3 font-mono text-[10.5px] leading-relaxed text-white/55">
                <code>{JSON.stringify(result, null, 2)}</code>
              </pre>
            </details>
          </Card>
        ) : (
          <Card className="flex flex-col items-center justify-center px-6 py-14 text-center">
            <span className="flex h-12 w-12 items-center justify-center rounded-2xl border border-violet-400/20 bg-violet-500/10 text-violet-300">
              <AudioLines size={22} />
            </span>
            <p className="mt-4 text-base font-bold text-white">Консоль готова к работе</p>
            <p className="mt-1.5 max-w-sm text-sm leading-relaxed text-mist">
              Скажите фразу через микрофон или введите её в поле слева. Помощник найдёт команду и ответит — можно
              озвучить результат.
            </p>
            <div className="mt-4 flex flex-wrap justify-center gap-1.5">
              {suggestions.slice(0, 3).map((phrase) => (
                <button
                  key={phrase}
                  type="button"
                  onClick={() => setText(phrase)}
                  className="rounded-full border border-white/10 bg-white/[0.04] px-2.5 py-1 font-mono text-[10px] text-white/55 transition hover:border-violet-400/40 hover:text-white"
                >
                  {phrase}
                </button>
              ))}
            </div>
          </Card>
        )}

        <Card className="p-4">
          <p className="text-[11px] font-semibold uppercase tracking-[0.14em] text-mist">Для других приложений</p>
          <p className="mt-2 text-xs leading-relaxed text-white/45">
            Консоль использует тот же публичный API, что и Android-приложения:{" "}
            <code className="font-mono text-white/70">POST /api/v1/respond</code>. Ключ передаётся в заголовке
            Authorization.
          </p>
        </Card>
      </div>
    </div>
  );
}
