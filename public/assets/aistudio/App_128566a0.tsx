import { History, Moon, Sun, Trash2 } from 'lucide-react';
import { useEffect, useState } from 'react';
import { InputPanel, type InputMode, type UploadedImage } from './components/InputPanel';
import { InteractiveGraph } from './components/InteractiveGraph';
import { MathRenderer } from './components/MathRenderer';
import { SolutionPanel } from './components/SolutionPanel';
import type { MathSolution, QuickExample } from './types/math';
import { QUICK_EXAMPLES, solveLocalMathProblem } from './utils/mathEngine';

const THEME_STORAGE_KEY = 'mathstep-theme';
const HISTORY_STORAGE_KEY = 'mathstep-history';

export default function App() {
  const [darkMode, setDarkMode] = useState<boolean>(() => {
    try {
      const saved = localStorage.getItem(THEME_STORAGE_KEY);
      if (saved === 'dark') return true;
      if (saved === 'light') return false;
      return window.matchMedia?.('(prefers-color-scheme: dark)').matches ?? false;
    } catch {
      return false;
    }
  });

  const [inputMode, setInputMode] = useState<InputMode>('text');
  const [textInput, setTextInput] = useState('');
  const [imageNote, setImageNote] = useState('');
  const [uploadedImage, setUploadedImage] = useState<UploadedImage | null>(null);
  const [solution, setSolution] = useState<MathSolution | null>(null);
  const [isLoading, setIsLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const [history, setHistory] = useState<MathSolution[]>(() => {
    try {
      const raw = localStorage.getItem(HISTORY_STORAGE_KEY);
      return raw ? (JSON.parse(raw) as MathSolution[]) : [];
    } catch {
      return [];
    }
  });

  useEffect(() => {
    const root = document.documentElement;
    if (darkMode) {
      root.classList.add('dark');
    } else {
      root.classList.remove('dark');
    }
    try {
      localStorage.setItem(THEME_STORAGE_KEY, darkMode ? 'dark' : 'light');
    } catch {
      // Ignore storage errors
    }
  }, [darkMode]);

  const recordSolution = (sol: MathSolution) => {
    setSolution(sol);
    setHistory((prev) => {
      const filtered = prev.filter((item) => item.problemLatex !== sol.problemLatex);
      const next = [sol, ...filtered].slice(0, 6);
      try {
        localStorage.setItem(HISTORY_STORAGE_KEY, JSON.stringify(next));
      } catch {
        // Ignore storage errors
      }
      return next;
    });
  };

  const handleQuickExample = (example: QuickExample) => {
    setInputMode('text');
    setUploadedImage(null);
    setTextInput(example.expression);
    setError(null);
    const localSol = solveLocalMathProblem(example.expression);
    if (localSol) {
      recordSolution(localSol);
    }
  };

  const handleSolve = async () => {
    setError(null);

    if (inputMode === 'text' && !uploadedImage) {
      const trimmed = textInput.trim();
      if (!trimmed) {
        setError('Escribe una ecuación o problema antes de resolver.');
        return;
      }

      // Use deterministic exact solver when the input matches arithmetic/algebra forms
      const localSol = solveLocalMathProblem(trimmed);
      if (localSol) {
        recordSolution(localSol);
        return;
      }
    }

    const activePromptText =
      inputMode === 'image' ? imageNote.trim() : textInput.trim();

    if (inputMode === 'image' && !uploadedImage && !activePromptText) {
      setError('Sube una imagen del ejercicio o escribe una indicación para resolverlo.');
      return;
    }

    setIsLoading(true);
    try {
      const response = await fetch('/api/solve', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          text: activePromptText,
          imageBase64: uploadedImage?.base64,
          imageMimeType: uploadedImage?.mimeType,
        }),
      });

      const data = await response.json();
      if (!response.ok) {
        throw new Error(data.error || 'Error al comunicarse con el servidor de resolución.');
      }

      recordSolution(data as MathSolution);
    } catch (err: unknown) {
      const msg =
        err instanceof Error ? err.message : 'Error inesperado al resolver el ejercicio.';
      setError(msg);
    } finally {
      setIsLoading(false);
    }
  };

  const handleClearHistory = () => {
    setHistory([]);
    try {
      localStorage.removeItem(HISTORY_STORAGE_KEY);
    } catch {
      // Ignore
    }
  };

  return (
    <div
      id="top"
      className="min-h-screen bg-slate-50 text-slate-900 transition-colors dark:bg-slate-950 dark:text-slate-100"
    >
      {/* Top Bar Contract: 1 row, 3 zones separated by gap-8 */}
      <header className="sticky top-0 z-30 border-b border-slate-200 bg-white/95 backdrop-blur-sm dark:border-slate-800 dark:bg-slate-950/95">
        <div className="mx-auto flex max-w-[1400px] items-center justify-between gap-8 px-4 py-3.5 sm:px-6">
          <a
            href="#top"
            className="text-lg font-bold tracking-tight text-slate-900 whitespace-nowrap shrink-0 dark:text-white"
          >
            MathStep
          </a>

          <nav
            aria-label="Navegación principal"
            className="hidden md:flex items-center gap-6 text-sm font-medium text-slate-600 dark:text-slate-300"
          >
            <a
              href="#entrada"
              className="hover:text-slate-900 hover:underline underline-offset-4 transition-colors whitespace-nowrap shrink-0 dark:hover:text-white"
            >
              Entrada
            </a>
            <a
              href="#grafica"
              className="hover:text-slate-900 hover:underline underline-offset-4 transition-colors whitespace-nowrap shrink-0 dark:hover:text-white"
            >
              Gráfica
            </a>
            <a
              href="#solucion"
              className="hover:text-slate-900 hover:underline underline-offset-4 transition-colors whitespace-nowrap shrink-0 dark:hover:text-white"
            >
              Solución
            </a>
            <a
              href="#historial"
              className="hover:text-slate-900 hover:underline underline-offset-4 transition-colors whitespace-nowrap shrink-0 dark:hover:text-white"
            >
              Historial
            </a>
          </nav>

          <div className="flex items-center shrink-0">
            <button
              type="button"
              onClick={() => setDarkMode((prev) => !prev)}
              aria-label={darkMode ? 'Cambiar a modo claro' : 'Cambiar a modo oscuro'}
              className="inline-flex min-h-[38px] items-center gap-2 rounded-lg border border-slate-200 bg-slate-50 px-3.5 py-1.5 text-xs font-semibold text-slate-800 transition-colors hover:bg-slate-100 focus-visible:outline-2 focus-visible:outline-sky-600 whitespace-nowrap shrink-0 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100 dark:hover:bg-slate-800"
            >
              {darkMode ? (
                <>
                  <Sun className="h-4 w-4 text-amber-400" aria-hidden="true" />
                  Modo claro
                </>
              ) : (
                <>
                  <Moon className="h-4 w-4 text-slate-700" aria-hidden="true" />
                  Modo oscuro
                </>
              )}
            </button>
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-[1400px] px-4 py-6 sm:px-6">
        {/* Hero / Quick Examples Bar */}
        <section className="mb-6 flex flex-col gap-4 border-b border-slate-200 pb-6 lg:flex-row lg:items-end lg:justify-between dark:border-slate-800">
          <div className="max-w-2xl">
            <h1 className="text-2xl font-bold tracking-tight text-slate-900 sm:text-3xl [text-wrap:balance] dark:text-white">
              Resolución matemática y científica paso a paso
            </h1>
            <p className="mt-1.5 text-sm leading-relaxed text-slate-600 dark:text-slate-300">
              Introduce ecuaciones o sube una foto del ejercicio. Obtén cada regla explicada,
              fracciones simplificadas hasta su forma irreducible y gráficas cartesianas interactivas.
            </p>
          </div>

          <div className="flex flex-col gap-2">
            <span className="text-xs font-semibold text-slate-500 dark:text-slate-400">
              Ejemplos rápidos
            </span>
            <div className="flex flex-wrap items-center gap-2">
              {QUICK_EXAMPLES.map((ex, index) => {
                const isActive = inputMode === 'text' && textInput.trim() === ex.expression;
                return (
                  <button
                    key={ex.id}
                    type="button"
                    onClick={() => handleQuickExample(ex)}
                    aria-pressed={isActive}
                    className={`inline-flex min-h-[40px] items-center gap-2 rounded-lg border px-3.5 py-2 text-xs font-semibold transition-colors focus-visible:outline-2 focus-visible:outline-sky-600 whitespace-nowrap shrink-0 ${
                      isActive
                        ? 'border-sky-600 bg-sky-50 text-sky-800 dark:border-sky-400 dark:bg-sky-950/70 dark:text-sky-200'
                        : 'border-slate-200 bg-white text-slate-800 hover:border-sky-500 hover:bg-sky-50 hover:text-sky-700 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100 dark:hover:border-sky-400 dark:hover:bg-sky-950/60 dark:hover:text-sky-300'
                    }`}
                  >
                    <span className="font-mono text-[11px] text-slate-400 dark:text-slate-500">
                      0{index + 1}.
                    </span>
                    {ex.label}
                  </button>
                );
              })}
            </div>
          </div>
        </section>

        {/* Split Workspace: Left (Input + Interactive Graph), Right (Step-by-Step Solution) */}
        <div className="grid grid-cols-1 items-start gap-6 lg:grid-cols-12">
          <div className="space-y-6 lg:col-span-6">
            <InputPanel
              mode={inputMode}
              onModeChange={setInputMode}
              textInput={textInput}
              onTextChange={setTextInput}
              imageNote={imageNote}
              onImageNoteChange={setImageNote}
              uploadedImage={uploadedImage}
              onImageChange={setUploadedImage}
              onSubmit={handleSolve}
              isLoading={isLoading}
            />

            <InteractiveGraph graphSpec={solution?.graphSpec} />
          </div>

          <div className="lg:col-span-6 lg:sticky lg:top-20">
            <SolutionPanel
              solution={solution}
              isLoading={isLoading}
              error={error}
              onRetry={handleSolve}
            />
          </div>
        </div>

        {/* Session History */}
        <section
          id="historial"
          className="mt-8 rounded-xl border border-slate-200 bg-white p-5 dark:border-slate-800 dark:bg-slate-900"
        >
          <div className="mb-3 flex items-center justify-between gap-3">
            <div className="flex items-center gap-2">
              <History className="h-4 w-4 text-slate-500 dark:text-slate-400" aria-hidden="true" />
              <h2 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
                Ejercicios recientes
              </h2>
            </div>

            {history.length > 0 && (
              <button
                type="button"
                onClick={handleClearHistory}
                className="inline-flex min-h-[32px] items-center gap-1 rounded-md px-2.5 py-1 text-xs font-medium text-slate-500 transition-colors hover:bg-slate-100 hover:text-slate-800 whitespace-nowrap shrink-0 dark:text-slate-400 dark:hover:bg-slate-800 dark:hover:text-slate-200"
              >
                <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
                Limpiar historial
              </button>
            )}
          </div>

          {history.length === 0 ? (
            <p className="text-xs text-slate-500 dark:text-slate-400">
              Aún no has resuelto ejercicios en esta sesión. Tus ejercicios recientes aparecerán aquí
              para volver a consultarlos al instante.
            </p>
          ) : (
            <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
              {history.map((item) => (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => {
                    setSolution(item);
                    setError(null);
                  }}
                  className="flex flex-col items-start justify-between rounded-lg border border-slate-200 bg-slate-50/70 p-3.5 text-left transition-colors hover:border-sky-500 hover:bg-sky-50/50 dark:border-slate-800 dark:bg-slate-950/60 dark:hover:border-sky-400 dark:hover:bg-sky-950/30"
                >
                  <div className="text-[11px] font-medium text-slate-500 dark:text-slate-400">
                    {item.topic} · {item.steps.length} pasos
                  </div>
                  <div className="mt-1.5 w-full overflow-hidden text-sm">
                    <MathRenderer latex={item.problemLatex} />
                  </div>
                </button>
              ))}
            </div>
          )}
        </section>
      </main>
    </div>
  );
}
