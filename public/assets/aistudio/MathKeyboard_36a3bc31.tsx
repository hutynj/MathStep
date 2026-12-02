import { Delete, Eraser } from 'lucide-react';

interface KeyDef {
  label: string;
  insert: string;
  ariaLabel: string;
  cursorOffset?: number;
}

const KEY_GROUPS: { title: string; keys: KeyDef[] }[] = [
  {
    title: 'Operaciones y Fracciones',
    keys: [
      { label: 'a/b', insert: '/', ariaLabel: 'Insertar barra de fracción' },
      { label: 'frac{}{}', insert: '\\frac{}{}', ariaLabel: 'Insertar plantilla de fracción LaTeX', cursorOffset: -3 },
      { label: '+', insert: ' + ', ariaLabel: 'Insertar suma' },
      { label: '−', insert: ' - ', ariaLabel: 'Insertar resta' },
      { label: '×', insert: '*', ariaLabel: 'Insertar multiplicación' },
      { label: '=', insert: ' = ', ariaLabel: 'Insertar signo igual' },
      { label: ';', insert: '; ', ariaLabel: 'Separar ecuaciones del sistema' },
      { label: '( )', insert: '()', ariaLabel: 'Insertar paréntesis', cursorOffset: -1 },
    ],
  },
  {
    title: 'Potencias, Raíces y Variables',
    keys: [
      { label: 'x', insert: 'x', ariaLabel: 'Insertar variable x' },
      { label: 'y', insert: 'y', ariaLabel: 'Insertar variable y' },
      { label: 'x²', insert: '^2', ariaLabel: 'Insertar al cuadrado' },
      { label: 'xⁿ', insert: '^', ariaLabel: 'Insertar exponente' },
      { label: '√', insert: 'sqrt()', ariaLabel: 'Insertar raíz cuadrada', cursorOffset: -1 },
      { label: '|x|', insert: 'abs()', ariaLabel: 'Insertar valor absoluto', cursorOffset: -1 },
      { label: 'π', insert: 'pi', ariaLabel: 'Insertar constante pi' },
      { label: 'e', insert: 'e', ariaLabel: 'Insertar constante e' },
    ],
  },
  {
    title: 'Funciones y Comparación',
    keys: [
      { label: 'sin', insert: 'sin()', ariaLabel: 'Insertar seno', cursorOffset: -1 },
      { label: 'cos', insert: 'cos()', ariaLabel: 'Insertar coseno', cursorOffset: -1 },
      { label: 'tan', insert: 'tan()', ariaLabel: 'Insertar tangente', cursorOffset: -1 },
      { label: 'ln', insert: 'ln()', ariaLabel: 'Insertar logaritmo natural', cursorOffset: -1 },
      { label: 'log', insert: 'log()', ariaLabel: 'Insertar logaritmo base 10', cursorOffset: -1 },
      { label: '≤', insert: ' <= ', ariaLabel: 'Insertar menor o igual' },
      { label: '≥', insert: ' >= ', ariaLabel: 'Insertar mayor o igual' },
      { label: '≠', insert: ' != ', ariaLabel: 'Insertar distinto de' },
    ],
  },
];

interface MathKeyboardProps {
  onInsert: (text: string, cursorOffset?: number) => void;
  onBackspace: () => void;
  onClear: () => void;
}

export function MathKeyboard({ onInsert, onBackspace, onClear }: MathKeyboardProps) {
  return (
    <div
      className="rounded-lg border border-slate-200 bg-slate-50/70 p-3 dark:border-slate-800 dark:bg-slate-900/70"
      aria-label="Teclado matemático interactivo"
    >
      <div className="mb-2.5 flex items-center justify-between gap-2">
        <span className="text-xs font-medium text-slate-600 dark:text-slate-300">
          Teclado matemático
        </span>
        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={onBackspace}
            aria-label="Borrar último carácter"
            className="inline-flex min-h-[34px] items-center gap-1.5 rounded-md border border-slate-200 bg-white px-2.5 py-1 text-xs font-medium text-slate-700 transition-colors hover:bg-slate-100 focus-visible:outline-2 focus-visible:outline-sky-600 whitespace-nowrap shrink-0 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
          >
            <Delete className="h-3.5 w-3.5" aria-hidden="true" />
            Borrar
          </button>
          <button
            type="button"
            onClick={onClear}
            aria-label="Limpiar entrada matemática"
            className="inline-flex min-h-[34px] items-center gap-1.5 rounded-md border border-slate-200 bg-white px-2.5 py-1 text-xs font-medium text-slate-700 transition-colors hover:bg-slate-100 focus-visible:outline-2 focus-visible:outline-sky-600 whitespace-nowrap shrink-0 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
          >
            <Eraser className="h-3.5 w-3.5" aria-hidden="true" />
            Limpiar
          </button>
        </div>
      </div>

      <div className="space-y-2.5">
        {KEY_GROUPS.map((group) => (
          <div key={group.title}>
            <div className="mb-1 text-[11px] font-medium text-slate-500 dark:text-slate-400">
              {group.title}
            </div>
            <div className="grid grid-cols-4 gap-1.5 sm:grid-cols-8">
              {group.keys.map((keyDef) => (
                <button
                  key={keyDef.label}
                  type="button"
                  onClick={() => onInsert(keyDef.insert, keyDef.cursorOffset)}
                  aria-label={keyDef.ariaLabel}
                  className="inline-flex min-h-[38px] items-center justify-center rounded-md border border-slate-200 bg-white px-2 py-1.5 font-mono text-xs font-medium text-slate-800 transition-colors hover:border-sky-500 hover:bg-sky-50 hover:text-sky-700 focus-visible:outline-2 focus-visible:outline-sky-600 active:scale-[0.98] whitespace-nowrap shrink-0 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100 dark:hover:border-sky-400 dark:hover:bg-sky-950/60 dark:hover:text-sky-300"
                >
                  {keyDef.label}
                </button>
              ))}
            </div>
          </div>
        ))}
      </div>
    </div>
  );
}
