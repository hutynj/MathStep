import {
  AlertCircle,
  BookOpen,
  Check,
  ChevronLeft,
  ChevronRight,
  Copy,
  GraduationCap,
  ListChecks,
  Loader2,
  RotateCcw,
} from 'lucide-react';
import { useEffect, useState } from 'react';
import type { MathSolution } from '../types/math';
import { MathRenderer } from './MathRenderer';

interface SolutionPanelProps {
  solution: MathSolution | null;
  isLoading: boolean;
  error: string | null;
  onRetry: () => void;
}

export function SolutionPanel({ solution, isLoading, error, onRetry }: SolutionPanelProps) {
  const [stepByStepMode, setStepByStepMode] = useState(false);
  const [tutorialMode, setTutorialMode] = useState(false);
  const [visibleSteps, setVisibleSteps] = useState(1);
  const [copied, setCopied] = useState(false);

  useEffect(() => {
    if (solution) {
      setStepByStepMode(false);
      setVisibleSteps(solution.steps.length);
      setCopied(false);
    }
  }, [solution]);

  const handleCopyLatex = async () => {
    if (!solution) return;
    const summary = [
      `Problema: ${solution.problemLatex}`,
      ...solution.steps.map(
        (s) => `Paso ${s.stepNumber} (${s.ruleApplied}): ${s.mathLatex}`,
      ),
      `Resultado exacto: ${solution.exactResultLatex}`,
    ].join('\n');
    try {
      await navigator.clipboard.writeText(summary);
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch {
      // Clipboard blocked in some contexts; fail gracefully without crashing
    }
  };

  if (isLoading) {
    return (
      <section
        id="solucion"
        aria-busy="true"
        className="flex min-h-[420px] flex-col items-center justify-center rounded-xl border border-slate-200 bg-white p-8 text-center dark:border-slate-800 dark:bg-slate-900"
      >
        <Loader2 className="mb-3 h-8 w-8 animate-spin text-sky-600 dark:text-sky-400" aria-hidden="true" />
        <h2 className="text-base font-semibold text-slate-900 dark:text-slate-100">
          Resolviendo ejercicio paso a paso
        </h2>
        <p className="mt-1 max-w-sm text-sm text-slate-500 dark:text-slate-400">
          Analizando el enunciado, aplicando propiedades matemáticas y verificando fracciones irreducibles.
        </p>
      </section>
    );
  }

  if (error) {
    return (
      <section
        id="solucion"
        role="alert"
        className="rounded-xl border border-red-200 bg-white p-6 dark:border-red-900/60 dark:bg-slate-900"
      >
        <div className="flex items-start gap-3">
          <AlertCircle className="mt-0.5 h-5 w-5 shrink-0 text-red-600 dark:text-red-400" aria-hidden="true" />
          <div className="space-y-3">
            <div>
              <h2 className="text-base font-semibold text-red-800 dark:text-red-300">
                No se pudo completar la resolución
              </h2>
              <p className="mt-1 text-sm text-slate-700 dark:text-slate-300">{error}</p>
            </div>
            <button
              type="button"
              onClick={onRetry}
              className="inline-flex min-h-[38px] items-center gap-1.5 rounded-lg border border-red-200 bg-red-50 px-3.5 py-1.5 text-xs font-semibold text-red-800 transition-colors hover:bg-red-100 whitespace-nowrap shrink-0 dark:border-red-800 dark:bg-red-950/60 dark:text-red-200 dark:hover:bg-red-900/60"
            >
              <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
              Intentar de nuevo
            </button>
          </div>
        </div>
      </section>
    );
  }

  if (!solution) {
    return (
      <section
        id="solucion"
        className="flex min-h-[420px] flex-col justify-between rounded-xl border border-slate-200 bg-white p-6 dark:border-slate-800 dark:bg-slate-900"
      >
        <div>
          <div className="mb-4 inline-flex h-10 w-10 items-center justify-center rounded-lg bg-sky-50 text-sky-700 dark:bg-sky-950/60 dark:text-sky-300">
            <BookOpen className="h-5 w-5" aria-hidden="true" />
          </div>
          <h2 className="text-lg font-semibold text-slate-900 dark:text-slate-100">
            Solución didáctica paso a paso
          </h2>
          <p className="mt-2 max-w-prose text-sm leading-relaxed text-slate-600 dark:text-slate-300">
            Escribe una ecuación con el teclado matemático, sube una foto del ejercicio o elige uno
            de los tres ejemplos rápidos superiores para ver el procedimiento completo.
          </p>
        </div>

        <div className="mt-6 grid gap-3 border-t border-slate-100 pt-5 sm:grid-cols-3 dark:border-slate-800">
          <div>
            <div className="text-xs font-semibold text-slate-900 dark:text-slate-100">
              1. Regla en cada paso
            </div>
            <p className="mt-1 text-xs leading-relaxed text-slate-500 dark:text-slate-400">
              Cada línea explica la propiedad o teorema aplicado.
            </p>
          </div>
          <div>
            <div className="text-xs font-semibold text-slate-900 dark:text-slate-100">
              2. Fracción irreducible
            </div>
            <p className="mt-1 text-xs leading-relaxed text-slate-500 dark:text-slate-400">
              Mostramos el MCD que divide numerador y denominador antes del decimal.
            </p>
          </div>
          <div>
            <div className="text-xs font-semibold text-slate-900 dark:text-slate-100">
              3. Gráfica cartesiana
            </div>
            <p className="mt-1 text-xs leading-relaxed text-slate-500 dark:text-slate-400">
              Visualiza raíces, vértices e intersecciones con zoom interactivo.
            </p>
          </div>
        </div>
      </section>
    );
  }

  const displayedSteps = stepByStepMode
    ? solution.steps.slice(0, visibleSteps)
    : solution.steps;

  return (
    <section
      id="solucion"
      aria-label="Solución paso a paso"
      className="rounded-xl border border-slate-200 bg-white p-5 sm:p-6 dark:border-slate-800 dark:bg-slate-900"
    >
      {/* Header & Unboxed Metadata (Zero-Pill Discipline) */}
      <div className="flex flex-wrap items-start justify-between gap-3 border-b border-slate-100 pb-4 dark:border-slate-800">
        <div>
          <div className="flex flex-wrap items-center gap-2 text-xs text-slate-500 dark:text-slate-400">
            <span className="font-medium text-sky-700 dark:text-sky-400">{solution.topic}</span>
            <span aria-hidden="true">·</span>
            <span className="tabular-nums">{solution.steps.length} pasos</span>
            <span aria-hidden="true">·</span>
            <span>Simplificación exacta</span>
          </div>
          <h2 className="mt-1 text-lg font-semibold text-slate-900 dark:text-slate-100">
            {solution.title}
          </h2>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => setTutorialMode((prev) => !prev)}
            aria-pressed={tutorialMode}
            className={`inline-flex min-h-[36px] items-center gap-1.5 rounded-md border px-3 py-1.5 text-xs font-medium transition-colors whitespace-nowrap shrink-0 ${
              tutorialMode
                ? 'border-sky-600 bg-sky-50 text-sky-800 dark:border-sky-400 dark:bg-sky-950/70 dark:text-sky-200'
                : 'border-slate-200 bg-slate-50 text-slate-700 hover:bg-slate-100 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700'
            }`}
          >
            <GraduationCap className="h-3.5 w-3.5" aria-hidden="true" />
            Modo tutorial
          </button>

          <button
            type="button"
            onClick={() => {
              if (!stepByStepMode) {
                setStepByStepMode(true);
                setVisibleSteps(1);
              } else {
                setStepByStepMode(false);
                setVisibleSteps(solution.steps.length);
              }
            }}
            className="inline-flex min-h-[36px] items-center gap-1.5 rounded-md border border-slate-200 bg-slate-50 px-3 py-1.5 text-xs font-medium text-slate-700 transition-colors hover:bg-slate-100 whitespace-nowrap shrink-0 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
          >
            <ListChecks className="h-3.5 w-3.5" aria-hidden="true" />
            {stepByStepMode ? 'Ver todos' : 'Guiado paso a paso'}
          </button>

          <button
            type="button"
            onClick={handleCopyLatex}
            aria-label="Copiar solución en LaTeX"
            className="inline-flex min-h-[36px] items-center gap-1.5 rounded-md border border-slate-200 bg-slate-50 px-3 py-1.5 text-xs font-medium text-slate-700 transition-colors hover:bg-slate-100 whitespace-nowrap shrink-0 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
          >
            {copied ? (
              <>
                <Check className="h-3.5 w-3.5 text-emerald-600 dark:text-emerald-400" aria-hidden="true" />
                Copiado
              </>
            ) : (
              <>
                <Copy className="h-3.5 w-3.5" aria-hidden="true" />
                Copiar LaTeX
              </>
            )}
          </button>
        </div>
      </div>

      {/* Tutorial Mode Contextual Guidance */}
      {tutorialMode && (
        <div
          role="status"
          className="mt-3 rounded-lg border border-sky-200 bg-sky-50/70 px-3.5 py-2 text-xs text-sky-900 dark:border-sky-900/60 dark:bg-sky-950/40 dark:text-sky-200"
        >
          Modo tutorial activo: pasa el cursor o enfoca cualquier operador resaltado (+, −, ÷, =, ±, √, MCD, etc.) en los pasos para ver su definición matemática.
        </div>
      )}

      {/* Exercise Statement */}
      <div className="mt-4 rounded-lg border border-slate-200 bg-slate-50 px-4 py-3 dark:border-slate-800 dark:bg-slate-950">
        <div className="text-xs font-medium text-slate-500 dark:text-slate-400">
          Planteamiento del ejercicio
        </div>
        <div className="mt-1">
          <MathRenderer latex={solution.problemLatex} displayMode tutorialMode={tutorialMode} />
        </div>
      </div>

      {/* Progressive playback controls when guided mode is active */}
      {stepByStepMode && (
        <div className="mt-4 flex items-center justify-between rounded-lg border border-slate-200 bg-slate-50 px-3.5 py-2 dark:border-slate-800 dark:bg-slate-950">
          <span className="text-xs font-medium tabular-nums text-slate-600 dark:text-slate-300">
            Mostrando {visibleSteps} de {solution.steps.length} pasos
          </span>
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={() => setVisibleSteps((v) => Math.max(1, v - 1))}
              disabled={visibleSteps <= 1}
              aria-label="Paso anterior"
              className="inline-flex min-h-[32px] items-center gap-1 rounded-md border border-slate-200 bg-white px-2.5 py-1 text-xs font-medium text-slate-700 disabled:opacity-40 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200"
            >
              <ChevronLeft className="h-3.5 w-3.5" aria-hidden="true" />
              Anterior
            </button>
            <button
              type="button"
              onClick={() => setVisibleSteps((v) => Math.min(solution.steps.length, v + 1))}
              disabled={visibleSteps >= solution.steps.length}
              aria-label="Siguiente paso"
              className="inline-flex min-h-[32px] items-center gap-1 rounded-md bg-sky-600 px-2.5 py-1 text-xs font-semibold text-white disabled:opacity-40 dark:bg-sky-500 dark:text-slate-950"
            >
              Siguiente
              <ChevronRight className="h-3.5 w-3.5" aria-hidden="true" />
            </button>
          </div>
        </div>
      )}

      {/* Steps List */}
      <ol className="mt-5 space-y-4">
        {displayedSteps.map((step) => (
          <li
            key={step.stepNumber}
            className="rounded-lg border border-slate-200 bg-white p-4 dark:border-slate-800 dark:bg-slate-900/80"
          >
            <div className="flex flex-wrap items-baseline justify-between gap-2">
              <h3 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
                <span className="mr-2 font-mono text-xs text-sky-700 tabular-nums dark:text-sky-400">
                  Paso {step.stepNumber}
                </span>
                {step.title}
              </h3>
              <span className="text-xs font-medium text-slate-500 dark:text-slate-400">
                {step.ruleApplied}
              </span>
            </div>

            <p className="mt-2 text-sm leading-relaxed text-slate-600 dark:text-slate-300">
              {step.explanation}
            </p>

            <div className="mt-3 rounded-md bg-slate-50 px-3 py-2.5 dark:bg-slate-950">
              <MathRenderer latex={step.mathLatex} displayMode tutorialMode={tutorialMode} />
            </div>

            {step.simplificationNote && (
              <p className="mt-2.5 text-xs font-medium text-emerald-700 dark:text-emerald-400">
                Simplificación verificada: {step.simplificationNote}
              </p>
            )}
          </li>
        ))}
      </ol>

      {/* Final Irreducible Exact Result */}
      {(!stepByStepMode || visibleSteps >= solution.steps.length) && (
        <div className="mt-5 rounded-lg border border-emerald-200 bg-emerald-50/70 p-4 dark:border-emerald-900/60 dark:bg-emerald-950/30">
          <div className="text-xs font-semibold text-emerald-800 dark:text-emerald-300">
            Resultado final exacto (forma irreducible)
          </div>
          <div className="mt-1.5">
            <MathRenderer latex={solution.exactResultLatex} displayMode />
          </div>
          {solution.decimalApproximation && (
            <p className="mt-2 border-t border-emerald-200/70 pt-2 font-mono text-xs tabular-nums text-emerald-900/80 dark:border-emerald-900/50 dark:text-emerald-200/80">
              Equivalente decimal aproximado: {solution.decimalApproximation}
            </p>
          )}
        </div>
      )}
    </section>
  );
}
