import { ButtonLink, Card, Logo } from "@/components/ui";

export default function NotFound() {
  return (
    <div className="relative flex min-h-screen items-center justify-center bg-ink px-5 py-16">
      <div aria-hidden className="pointer-events-none absolute inset-0 overflow-hidden">
        <div className="absolute inset-0 grid-lines opacity-70" />
        <div className="absolute left-1/3 top-[-8rem] h-[26rem] w-[26rem] rounded-full bg-violet-600/25 blur-[130px]" />
      </div>
      <Card className="relative w-full max-w-md p-8 text-center">
        <div className="flex justify-center">
          <Logo />
        </div>
        <p className="mt-6 font-mono text-5xl font-bold text-gradient">404</p>
        <h1 className="mt-2 text-xl font-extrabold text-white">Страница не найдена</h1>
        <p className="mt-2 text-sm text-mist">Возможно, ссылка устарела или команда была удалена.</p>
        <div className="mt-6 flex flex-wrap justify-center gap-2">
          <ButtonLink href="/dashboard">В панель</ButtonLink>
          <ButtonLink href="/commands" variant="secondary">
            Команды
          </ButtonLink>
        </div>
      </Card>
    </div>
  );
}
