export function VoiceOrb({ size = 220, className = "" }: { size?: number; className?: string }) {
  const bars = [0, 1, 2, 3, 4, 5, 6];

  return (
    <div className={`relative flex items-center justify-center ${className}`} style={{ width: size, height: size }}>
      <span className="animate-pulse-ring absolute inset-6 rounded-full border border-violet-400/30" />
      <span
        className="animate-pulse-ring absolute inset-1 rounded-full border border-cyan-300/20"
        style={{ animationDelay: "1.4s" }}
      />
      <span className="animate-spin-slow absolute inset-0 rounded-full border border-dashed border-white/10" />
      <span className="animate-float orb-core absolute inset-10 rounded-full" />
      <div className="relative z-10 flex h-14 items-end gap-1">
        {bars.map((bar) => (
          <span
            key={bar}
            className="animate-wave w-1 rounded-full bg-white/90"
            style={{
              height: `${18 + (bar % 3) * 12}px`,
              animationDelay: `${bar * 0.11}s`,
              animationDuration: `${1 + (bar % 4) * 0.12}s`,
            }}
          />
        ))}
      </div>
    </div>
  );
}
