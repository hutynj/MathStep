import { ImagePlus, Keyboard, Loader2, Play, Trash2, Upload } from 'lucide-react';
import { useRef, useState } from 'react';
import { formatRawPreviewLatex } from '../utils/mathEngine';
import { MathKeyboard } from './MathKeyboard';
import { MathRenderer } from './MathRenderer';

export type InputMode = 'text' | 'image';

export interface UploadedImage {
  dataUrl: string;
  base64: string;
  mimeType: string;
  fileName: string;
}

interface InputPanelProps {
  mode: InputMode;
  onModeChange: (mode: InputMode) => void;
  textInput: string;
  onTextChange: (value: string) => void;
  imageNote: string;
  onImageNoteChange: (value: string) => void;
  uploadedImage: UploadedImage | null;
  onImageChange: (img: UploadedImage | null) => void;
  onSubmit: () => void;
  isLoading: boolean;
}

export function InputPanel({
  mode,
  onModeChange,
  textInput,
  onTextChange,
  imageNote,
  onImageNoteChange,
  uploadedImage,
  onImageChange,
  onSubmit,
  isLoading,
}: InputPanelProps) {
  const [showKeyboard, setShowKeyboard] = useState(true);
  const [isDragging, setIsDragging] = useState(false);
  const [imageError, setImageError] = useState<string | null>(null);
  const textareaRef = useRef<HTMLTextAreaElement | null>(null);
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  const previewLatex = formatRawPreviewLatex(textInput);

  const handleInsertSymbol = (snippet: string, cursorOffset = 0) => {
    const el = textareaRef.current;
    if (!el) {
      onTextChange(textInput + snippet);
      return;
    }
    const start = el.selectionStart ?? textInput.length;
    const end = el.selectionEnd ?? textInput.length;
    const next = textInput.slice(0, start) + snippet + textInput.slice(end);
    onTextChange(next);

    requestAnimationFrame(() => {
      el.focus();
      const targetPos = start + snippet.length + cursorOffset;
      el.setSelectionRange(targetPos, targetPos);
    });
  };

  const handleBackspace = () => {
    const el = textareaRef.current;
    if (!el) {
      onTextChange(textInput.slice(0, -1));
      return;
    }
    const start = el.selectionStart ?? textInput.length;
    const end = el.selectionEnd ?? textInput.length;
    if (start !== end) {
      const next = textInput.slice(0, start) + textInput.slice(end);
      onTextChange(next);
      requestAnimationFrame(() => {
        el.focus();
        el.setSelectionRange(start, start);
      });
    } else if (start > 0) {
      const next = textInput.slice(0, start - 1) + textInput.slice(start);
      onTextChange(next);
      requestAnimationFrame(() => {
        el.focus();
        el.setSelectionRange(start - 1, start - 1);
      });
    }
  };

  const processFile = (file: File) => {
    setImageError(null);
    if (!['image/png', 'image/jpeg', 'image/jpg', 'image/webp'].includes(file.type)) {
      setImageError('Solo se aceptan imágenes PNG, JPG o WEBP.');
      return;
    }
    if (file.size > 10 * 1024 * 1024) {
      setImageError('La imagen supera los 10 MB permitidos.');
      return;
    }
    const reader = new FileReader();
    reader.onload = () => {
      const dataUrl = typeof reader.result === 'string' ? reader.result : '';
      const base64 = dataUrl.includes(',') ? dataUrl.split(',')[1] : '';
      if (!base64) {
        setImageError('No pudimos leer el archivo de imagen.');
        return;
      }
      onImageChange({
        dataUrl,
        base64,
        mimeType: file.type,
        fileName: file.name,
      });
      onModeChange('image');
    };
    reader.onerror = () => {
      setImageError('Ocurrió un error al cargar la imagen.');
    };
    reader.readAsDataURL(file);
  };

  const handleDrop = (e: React.DragEvent<HTMLDivElement>) => {
    e.preventDefault();
    setIsDragging(false);
    const file = e.dataTransfer.files?.[0];
    if (file) processFile(file);
  };

  const handlePaste = (e: React.ClipboardEvent<HTMLDivElement>) => {
    const items = e.clipboardData?.items;
    if (!items) return;
    for (const item of items) {
      if (item.type.startsWith('image/')) {
        const file = item.getAsFile();
        if (file) {
          e.preventDefault();
          processFile(file);
          break;
        }
      }
    }
  };

  const canSubmit =
    !isLoading &&
    (mode === 'text' ? textInput.trim().length > 0 : Boolean(uploadedImage || imageNote.trim()));

  return (
    <section
      id="entrada"
      onPaste={handlePaste}
      className="rounded-xl border border-slate-200 bg-white p-5 dark:border-slate-800 dark:bg-slate-900"
    >
      {/* Mode Switcher Tabs */}
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <div
          role="tablist"
          aria-label="Modo de entrada del ejercicio"
          className="inline-flex items-center gap-1 rounded-lg bg-slate-100 p-1 dark:bg-slate-800"
        >
          <button
            type="button"
            role="tab"
            aria-selected={mode === 'text'}
            onClick={() => onModeChange('text')}
            className={`inline-flex min-h-[36px] items-center gap-1.5 rounded-md px-3 py-1.5 text-xs font-semibold transition-colors whitespace-nowrap shrink-0 ${
              mode === 'text'
                ? 'bg-white text-slate-900 shadow-xs dark:bg-slate-950 dark:text-slate-100'
                : 'text-slate-600 hover:text-slate-900 dark:text-slate-300 dark:hover:text-white'
            }`}
          >
            <Keyboard className="h-3.5 w-3.5" aria-hidden="true" />
            Escribir ecuación
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={mode === 'image'}
            onClick={() => onModeChange('image')}
            className={`inline-flex min-h-[36px] items-center gap-1.5 rounded-md px-3 py-1.5 text-xs font-semibold transition-colors whitespace-nowrap shrink-0 ${
              mode === 'image'
                ? 'bg-white text-slate-900 shadow-xs dark:bg-slate-950 dark:text-slate-100'
                : 'text-slate-600 hover:text-slate-900 dark:text-slate-300 dark:hover:text-white'
            }`}
          >
            <ImagePlus className="h-3.5 w-3.5" aria-hidden="true" />
            Subir imagen
          </button>
        </div>

        {mode === 'text' && (
          <button
            type="button"
            onClick={() => setShowKeyboard((prev) => !prev)}
            aria-expanded={showKeyboard}
            className="inline-flex min-h-[36px] items-center gap-1.5 rounded-md border border-slate-200 bg-slate-50 px-3 py-1.5 text-xs font-medium text-slate-700 transition-colors hover:bg-slate-100 whitespace-nowrap shrink-0 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
          >
            <Keyboard className="h-3.5 w-3.5" aria-hidden="true" />
            {showKeyboard ? 'Ocultar teclado' : 'Mostrar teclado'}
          </button>
        )}
      </div>

      {mode === 'text' ? (
        <div className="space-y-3">
          <div>
            <label
              htmlFor="math-expression-input"
              className="mb-1.5 block text-sm font-medium text-slate-800 dark:text-slate-200"
            >
              Escribe tu ecuación o problema matemático / científico
            </label>
            <textarea
              ref={textareaRef}
              id="math-expression-input"
              rows={3}
              value={textInput}
              onChange={(e) => onTextChange(e.target.value)}
              onKeyDown={(e) => {
                if ((e.metaKey || e.ctrlKey) && e.key === 'Enter' && canSubmit) {
                  e.preventDefault();
                  onSubmit();
                }
              }}
              placeholder="Ej.: 3/4 + 5/6 - 1/12,  2x^2 - 5x + 2 = 0,  o calcula el pH de una solución..."
              className="w-full rounded-lg border border-slate-200 bg-slate-50 px-3.5 py-2.5 font-mono text-sm text-slate-900 placeholder:font-sans placeholder:text-slate-400 focus:border-sky-600 focus:bg-white focus:outline-none dark:border-slate-700 dark:bg-slate-950 dark:text-slate-100 dark:placeholder:text-slate-500 dark:focus:border-sky-400"
            />
          </div>

          {/* Live KaTeX Preview */}
          {previewLatex && (
            <div
              className="rounded-lg border border-slate-200 bg-slate-50/70 px-3.5 py-2.5 dark:border-slate-800 dark:bg-slate-950/70"
              aria-live="polite"
            >
              <div className="mb-1 text-[11px] font-medium text-slate-500 dark:text-slate-400">
                Vista matemática previa
              </div>
              <MathRenderer latex={previewLatex} displayMode />
            </div>
          )}

          {showKeyboard && (
            <MathKeyboard
              onInsert={handleInsertSymbol}
              onBackspace={handleBackspace}
              onClear={() => onTextChange('')}
            />
          )}
        </div>
      ) : (
        <div className="space-y-3">
          <div
            onDragOver={(e) => {
              e.preventDefault();
              setIsDragging(true);
            }}
            onDragLeave={() => setIsDragging(false)}
            onDrop={handleDrop}
            className={`rounded-lg border-2 border-dashed p-5 text-center transition-colors ${
              isDragging
                ? 'border-sky-500 bg-sky-50/60 dark:border-sky-400 dark:bg-sky-950/30'
                : 'border-slate-300 bg-slate-50/60 dark:border-slate-700 dark:bg-slate-950/50'
            }`}
          >
            <input
              ref={fileInputRef}
              id="exercise-image-upload"
              type="file"
              accept="image/png,image/jpeg,image/webp"
              className="sr-only"
              onChange={(e) => {
                const file = e.target.files?.[0];
                if (file) processFile(file);
                e.target.value = '';
              }}
            />

            {uploadedImage ? (
              <div className="space-y-3">
                <div className="overflow-hidden rounded-lg border border-slate-200 bg-white dark:border-slate-800 dark:bg-slate-900">
                  <img
                    src={uploadedImage.dataUrl}
                    alt="Vista previa del ejercicio subido"
                    referrerPolicy="no-referrer"
                    className="mx-auto max-h-60 w-auto object-contain"
                  />
                </div>
                <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-slate-600 dark:text-slate-300">
                  <span className="truncate font-medium">{uploadedImage.fileName}</span>
                  <div className="flex items-center gap-2">
                    <button
                      type="button"
                      onClick={() => fileInputRef.current?.click()}
                      className="inline-flex min-h-[34px] items-center gap-1 rounded-md border border-slate-200 bg-white px-2.5 py-1 font-medium text-slate-700 hover:bg-slate-100 whitespace-nowrap shrink-0 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200"
                    >
                      Cambiar imagen
                    </button>
                    <button
                      type="button"
                      onClick={() => onImageChange(null)}
                      aria-label="Quitar imagen subida"
                      className="inline-flex min-h-[34px] items-center gap-1 rounded-md border border-red-200 bg-red-50 px-2.5 py-1 font-medium text-red-700 hover:bg-red-100 whitespace-nowrap shrink-0 dark:border-red-900/50 dark:bg-red-950/50 dark:text-red-300"
                    >
                      <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
                      Quitar
                    </button>
                  </div>
                </div>
              </div>
            ) : (
              <div className="space-y-2.5 py-3">
                <Upload className="mx-auto h-8 w-8 text-slate-400 dark:text-slate-500" aria-hidden="true" />
                <div className="text-sm font-medium text-slate-800 dark:text-slate-200">
                  Arrastra una foto o captura de tu ejercicio aquí
                </div>
                <p className="text-xs text-slate-500 dark:text-slate-400">
                  También puedes pegar una captura con Ctrl+V (PNG, JPG o WEBP, máx. 10 MB)
                </p>
                <button
                  type="button"
                  onClick={() => fileInputRef.current?.click()}
                  className="inline-flex min-h-[40px] items-center gap-2 rounded-lg border border-slate-300 bg-white px-4 py-2 text-xs font-semibold text-slate-800 transition-colors hover:bg-slate-100 whitespace-nowrap shrink-0 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100 dark:hover:bg-slate-700"
                >
                  <ImagePlus className="h-4 w-4" aria-hidden="true" />
                  Seleccionar archivo
                </button>
              </div>
            )}
          </div>

          {imageError && (
            <p className="text-xs font-medium text-red-600 dark:text-red-400" role="alert">
              {imageError}
            </p>
          )}

          <div>
            <label
              htmlFor="image-note-input"
              className="mb-1 block text-xs font-medium text-slate-600 dark:text-slate-300"
            >
              Nota o indicación adicional (opcional)
            </label>
            <input
              id="image-note-input"
              type="text"
              value={imageNote}
              onChange={(e) => onImageNoteChange(e.target.value)}
              placeholder="Ej.: Resuelve por el método de sustitución o grafica la función"
              className="w-full rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-sm text-slate-900 placeholder:text-slate-400 focus:border-sky-600 focus:bg-white focus:outline-none dark:border-slate-700 dark:bg-slate-950 dark:text-slate-100 dark:placeholder:text-slate-500 dark:focus:border-sky-400"
            />
          </div>
        </div>
      )}

      {/* Primary Action */}
      <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 pt-4 dark:border-slate-800">
        <span className="text-xs text-slate-500 dark:text-slate-400">
          Simplificación irreducible garantizada antes del valor decimal
        </span>
        <button
          type="button"
          onClick={onSubmit}
          disabled={!canSubmit}
          className="inline-flex min-h-[42px] items-center justify-center gap-2 rounded-lg bg-sky-600 px-5 py-2 text-sm font-semibold text-white transition-colors hover:bg-sky-700 disabled:cursor-not-allowed disabled:opacity-50 focus-visible:outline-2 focus-visible:outline-sky-600 whitespace-nowrap shrink-0 dark:bg-sky-500 dark:text-slate-950 dark:hover:bg-sky-400"
        >
          {isLoading ? (
            <>
              <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
              Resolviendo...
            </>
          ) : (
            <>
              <Play className="h-4 w-4" aria-hidden="true" />
              Resolver paso a paso
            </>
          )}
        </button>
      </div>
    </section>
  );
}
