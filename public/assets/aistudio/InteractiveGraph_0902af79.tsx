import { Compass, RotateCcw, ZoomIn, ZoomOut } from 'lucide-react';
import { useEffect, useMemo, useRef, useState } from 'react';
import type { GraphPoint, GraphSpec } from '../types/math';
import { compileMathExpression, formatPlotNumber } from '../utils/mathEval';

interface InteractiveGraphProps {
  graphSpec?: GraphSpec | null;
}

const SVG_WIDTH = 640;
const SVG_HEIGHT = 400;

function chooseGridStep(span: number): number {
  const rough = span / 8;
  const pow10 = Math.pow(10, Math.floor(Math.log10(Math.max(rough, 1e-6))));
  const norm = rough / pow10;
  if (norm < 1.5) return 1 * pow10;
  if (norm < 3.5) return 2 * pow10;
  if (norm < 7.5) return 5 * pow10;
  return 10 * pow10;
}

function getPointStyle(kind: GraphPoint['kind']) {
  switch (kind) {
    case 'vertex':
      return { fill: '#D97706', shape: 'diamond', roleText: 'Vértice' };
    case 'intersection':
      return { fill: '#7C3AED', shape: 'circle', roleText: 'Intersección' };
    case 'x-intercept':
      return { fill: '#059669', shape: 'circle', roleText: 'Corte X' };
    case 'y-intercept':
      return { fill: '#0284C7', shape: 'square', roleText: 'Corte Y' };
    default:
      return { fill: '#DC2626', shape: 'circle', roleText: 'Punto' };
  }
}

export function InteractiveGraph({ graphSpec }: InteractiveGraphProps) {
  const [customExpr, setCustomExpr] = useState('');
  const [customActiveExpr, setCustomActiveExpr] = useState<string | null>(null);
  const [customError, setCustomError] = useState<string | null>(null);

  const initialXRange = useMemo<[number, number]>(
    () => (graphSpec?.xRange ? [graphSpec.xRange[0], graphSpec.xRange[1]] : [-6, 6]),
    [graphSpec],
  );
  const initialYRange = useMemo<[number, number]>(
    () => (graphSpec?.yRange ? [graphSpec.yRange[0], graphSpec.yRange[1]] : [-5, 5]),
    [graphSpec],
  );

  const [xRange, setXRange] = useState<[number, number]>(initialXRange);
  const [yRange, setYRange] = useState<[number, number]>(initialYRange);
  const [hoverPos, setHoverPos] = useState<{ x: number; y: number } | null>(null);
  const dragRef = useRef<{
    active: boolean;
    startX: number;
    startY: number;
    origXRange: [number, number];
    origYRange: [number, number];
  } | null>(null);

  // Reset bounds when graphSpec changes
  useEffect(() => {
    setXRange(initialXRange);
    setYRange(initialYRange);
    if (graphSpec && graphSpec.functions.length > 0) {
      setCustomActiveExpr(null);
      setCustomError(null);
    }
  }, [graphSpec, initialXRange, initialYRange]);

  const activeFunctions = useMemo(() => {
    const base = graphSpec?.functions ?? [];
    if (customActiveExpr) {
      return [
        ...base,
        {
          expr: customActiveExpr,
          latex: `y = ${customActiveExpr}`,
          label: `y = ${customActiveExpr}`,
          color: base.length === 0 ? '#0284C7' : '#D97706',
        },
      ];
    }
    return base;
  }, [graphSpec, customActiveExpr]);

  const compiledFunctions = useMemo(
    () =>
      activeFunctions
        .map((f) => ({
          ...f,
          fn: compileMathExpression(f.expr),
        }))
        .filter((f): f is typeof f & { fn: (x: number) => number } => f.fn !== null),
    [activeFunctions],
  );

  const points = graphSpec?.points ?? [];
  const hasPlotData = compiledFunctions.length > 0 || points.length > 0;

  const toSvgX = (x: number) => ((x - xRange[0]) / (xRange[1] - xRange[0])) * SVG_WIDTH;
  const toSvgY = (y: number) => ((yRange[1] - y) / (yRange[1] - yRange[0])) * SVG_HEIGHT;
  const toMathX = (px: number) => xRange[0] + (px / SVG_WIDTH) * (xRange[1] - xRange[0]);
  const toMathY = (py: number) => yRange[1] - (py / SVG_HEIGHT) * (yRange[1] - yRange[0]);

  const zoomBy = (factor: number) => {
    const cx = (xRange[0] + xRange[1]) / 2;
    const cy = (yRange[0] + yRange[1]) / 2;
    const halfW = ((xRange[1] - xRange[0]) / 2) * factor;
    const halfH = ((yRange[1] - yRange[0]) / 2) * factor;
    if (halfW < 0.25 || halfW > 500) return;
    setXRange([cx - halfW, cx + halfW]);
    setYRange([cy - halfH, cy + halfH]);
  };

  const resetView = () => {
    setXRange(initialXRange);
    setYRange(initialYRange);
  };

  const handleCustomPlotSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = customExpr.trim();
    if (!trimmed) {
      setCustomError('Ingresa una función en x, por ejemplo: x^2 - 4');
      return;
    }
    const fn = compileMathExpression(trimmed);
    if (!fn) {
      setCustomError('Expresión no válida para graficar. Usa x, +, -, *, /, ^, sin(x), sqrt(x).');
      return;
    }
    setCustomError(null);
    setCustomActiveExpr(trimmed);
  };

  const gridLines = useMemo(() => {
    const xStep = chooseGridStep(xRange[1] - xRange[0]);
    const yStep = chooseGridStep(yRange[1] - yRange[0]);

    const xTicks: number[] = [];
    const startX = Math.ceil(xRange[0] / xStep) * xStep;
    for (let x = startX; x <= xRange[1]; x += xStep) {
      xTicks.push(Number(x.toFixed(6)));
    }

    const yTicks: number[] = [];
    const startY = Math.ceil(yRange[0] / yStep) * yStep;
    for (let y = startY; y <= yRange[1]; y += yStep) {
      yTicks.push(Number(y.toFixed(6)));
    }

    return { xTicks, yTicks };
  }, [xRange, yRange]);

  const curvePaths = useMemo(() => {
    const samples = 360;
    const ySpan = yRange[1] - yRange[0];
    const clipLimit = ySpan * 4;

    return compiledFunctions.map((item) => {
      const segments: string[] = [];
      let currentPath = '';
      let prevY: number | null = null;

      for (let i = 0; i <= samples; i++) {
        const x = xRange[0] + (i / samples) * (xRange[1] - xRange[0]);
        const y = item.fn(x);
        if (!Number.isFinite(y) || Math.abs(y - (yRange[0] + yRange[1]) / 2) > clipLimit) {
          if (currentPath) {
            segments.push(currentPath);
            currentPath = '';
          }
          prevY = null;
          continue;
        }
        if (prevY !== null && Math.abs(y - prevY) > ySpan * 1.5) {
          if (currentPath) {
            segments.push(currentPath);
            currentPath = '';
          }
        }
        const px = toSvgX(x).toFixed(2);
        const py = toSvgY(y).toFixed(2);
        currentPath += currentPath ? ` L ${px} ${py}` : `M ${px} ${py}`;
        prevY = y;
      }

      if (currentPath) segments.push(currentPath);
      return { ...item, segments };
    });
  }, [compiledFunctions, xRange, yRange]);

  const handlePointerDown = (e: React.PointerEvent<SVGSVGElement>) => {
    e.currentTarget.setPointerCapture(e.pointerId);
    dragRef.current = {
      active: true,
      startX: e.clientX,
      startY: e.clientY,
      origXRange: xRange,
      origYRange: yRange,
    };
  };

  const handlePointerMove = (e: React.PointerEvent<SVGSVGElement>) => {
    const rect = e.currentTarget.getBoundingClientRect();
    const px = ((e.clientX - rect.left) / rect.width) * SVG_WIDTH;
    const py = ((e.clientY - rect.top) / rect.height) * SVG_HEIGHT;
    setHoverPos({ x: toMathX(px), y: toMathY(py) });

    if (dragRef.current?.active) {
      const dxPx = ((e.clientX - dragRef.current.startX) / rect.width) * SVG_WIDTH;
      const dyPx = ((e.clientY - dragRef.current.startY) / rect.height) * SVG_HEIGHT;
      const spanX = dragRef.current.origXRange[1] - dragRef.current.origXRange[0];
      const spanY = dragRef.current.origYRange[1] - dragRef.current.origYRange[0];
      const dxMath = (dxPx / SVG_WIDTH) * spanX;
      const dyMath = (dyPx / SVG_HEIGHT) * spanY;
      setXRange([dragRef.current.origXRange[0] - dxMath, dragRef.current.origXRange[1] - dxMath]);
      setYRange([dragRef.current.origYRange[0] + dyMath, dragRef.current.origYRange[1] + dyMath]);
    }
  };

  const handlePointerUp = () => {
    if (dragRef.current) dragRef.current.active = false;
  };

  const handleWheel = (e: React.WheelEvent<SVGSVGElement>) => {
    e.preventDefault();
    const factor = e.deltaY > 0 ? 1.15 : 0.87;
    zoomBy(factor);
  };

  const originX = toSvgX(0);
  const originY = toSvgY(0);

  return (
    <section
      id="grafica"
      className="rounded-xl border border-slate-200 bg-white p-5 dark:border-slate-800 dark:bg-slate-900"
    >
      <div className="mb-4 flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
        <div className="min-w-0">
          <h2 className="text-base font-semibold text-slate-900 dark:text-slate-100">
            Plano cartesiano interactivo
          </h2>
          <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">
            Arrastra para desplazarte, usa la rueda para hacer zoom o pasa el cursor sobre la curva.
          </p>
        </div>

        <div className="flex items-center gap-1.5 shrink-0">
          <button
            type="button"
            onClick={() => zoomBy(0.75)}
            aria-label="Acercar gráfica"
            className="inline-flex min-h-[36px] items-center gap-1 rounded-md border border-slate-200 bg-slate-50 px-2.5 py-1.5 text-xs font-medium text-slate-700 transition-colors hover:bg-slate-100 focus-visible:outline-2 focus-visible:outline-sky-600 whitespace-nowrap shrink-0 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
          >
            <ZoomIn className="h-3.5 w-3.5" aria-hidden="true" />
            Acercar
          </button>
          <button
            type="button"
            onClick={() => zoomBy(1.33)}
            aria-label="Alejar gráfica"
            className="inline-flex min-h-[36px] items-center gap-1 rounded-md border border-slate-200 bg-slate-50 px-2.5 py-1.5 text-xs font-medium text-slate-700 transition-colors hover:bg-slate-100 focus-visible:outline-2 focus-visible:outline-sky-600 whitespace-nowrap shrink-0 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
          >
            <ZoomOut className="h-3.5 w-3.5" aria-hidden="true" />
            Alejar
          </button>
          <button
            type="button"
            onClick={resetView}
            aria-label="Restablecer vista del plano"
            className="inline-flex min-h-[36px] items-center gap-1 rounded-md border border-slate-200 bg-slate-50 px-2.5 py-1.5 text-xs font-medium text-slate-700 transition-colors hover:bg-slate-100 focus-visible:outline-2 focus-visible:outline-sky-600 whitespace-nowrap shrink-0 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
          >
            <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
            Centrar
          </button>
        </div>
      </div>

      {/* Custom quick function plotter */}
      <form onSubmit={handleCustomPlotSubmit} className="mb-3 flex flex-col gap-2 sm:flex-row">
        <div className="flex-1">
          <label htmlFor="custom-graph-expr" className="sr-only">
            Graficar función adicional en el plano
          </label>
          <input
            id="custom-graph-expr"
            type="text"
            value={customExpr}
            onChange={(e) => setCustomExpr(e.target.value)}
            placeholder="Graficar función rápida, ej: y = x^2 - 4 o sin(x)"
            className="w-full rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 font-mono text-xs text-slate-900 placeholder:text-slate-400 focus:border-sky-600 focus:bg-white focus:outline-none dark:border-slate-700 dark:bg-slate-950 dark:text-slate-100 dark:placeholder:text-slate-500 dark:focus:border-sky-400"
          />
        </div>
        <button
          type="submit"
          className="inline-flex min-h-[38px] items-center justify-center rounded-lg border border-slate-200 bg-slate-100 px-3.5 py-2 text-xs font-semibold text-slate-800 transition-colors hover:bg-slate-200 focus-visible:outline-2 focus-visible:outline-sky-600 whitespace-nowrap shrink-0 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100 dark:hover:bg-slate-700"
        >
          Graficar función
        </button>
      </form>
      {customError && (
        <p className="mb-2 text-xs text-red-600 dark:text-red-400" role="alert">
          {customError}
        </p>
      )}

      {/* SVG Cartesian Canvas */}
      <div
        data-testid="cartesian-graph"
        className="relative overflow-hidden rounded-lg border border-slate-200 bg-slate-50 dark:border-slate-800 dark:bg-slate-950"
      >
        <svg
          viewBox={`0 0 ${SVG_WIDTH} ${SVG_HEIGHT}`}
          className="h-auto w-full cursor-grab touch-none select-none active:cursor-grabbing"
          onPointerDown={handlePointerDown}
          onPointerMove={handlePointerMove}
          onPointerUp={handlePointerUp}
          onPointerLeave={() => {
            handlePointerUp();
            setHoverPos(null);
          }}
          onWheel={handleWheel}
          role="img"
          aria-label="Plano cartesiano con ejes X e Y, curvas y puntos notables"
        >
          {/* Vertical gridlines */}
          {gridLines.xTicks.map((tx) => {
            const px = toSvgX(tx);
            return (
              <g key={`vx-${tx}`}>
                <line
                  x1={px}
                  y1={0}
                  x2={px}
                  y2={SVG_HEIGHT}
                  className="stroke-slate-200/80 dark:stroke-slate-800/90"
                  strokeWidth={1}
                />
                {Math.abs(tx) > 1e-6 && (
                  <text
                    x={px + 3}
                    y={Math.min(Math.max(originY + 14, 14), SVG_HEIGHT - 6)}
                    className="fill-slate-500 font-mono text-[10px] dark:fill-slate-400"
                  >
                    {formatPlotNumber(tx)}
                  </text>
                )}
              </g>
            );
          })}

          {/* Horizontal gridlines */}
          {gridLines.yTicks.map((ty) => {
            const py = toSvgY(ty);
            return (
              <g key={`hy-${ty}`}>
                <line
                  x1={0}
                  y1={py}
                  x2={SVG_WIDTH}
                  y2={py}
                  className="stroke-slate-200/80 dark:stroke-slate-800/90"
                  strokeWidth={1}
                />
                {Math.abs(ty) > 1e-6 && (
                  <text
                    x={Math.min(Math.max(originX + 5, 6), SVG_WIDTH - 28)}
                    y={py - 4}
                    className="fill-slate-500 font-mono text-[10px] dark:fill-slate-400"
                  >
                    {formatPlotNumber(ty)}
                  </text>
                )}
              </g>
            );
          })}

          {/* Axes */}
          {originX >= 0 && originX <= SVG_WIDTH && (
            <line
              x1={originX}
              y1={0}
              x2={originX}
              y2={SVG_HEIGHT}
              className="stroke-slate-400 dark:stroke-slate-500"
              strokeWidth={1.5}
            />
          )}
          {originY >= 0 && originY <= SVG_HEIGHT && (
            <line
              x1={0}
              y1={originY}
              x2={SVG_WIDTH}
              y2={originY}
              className="stroke-slate-400 dark:stroke-slate-500"
              strokeWidth={1.5}
            />
          )}

          {/* Axis labels */}
          <text
            x={SVG_WIDTH - 14}
            y={Math.min(Math.max(originY - 8, 16), SVG_HEIGHT - 10)}
            className="fill-slate-600 font-mono text-[11px] font-semibold dark:fill-slate-300"
          >
            x
          </text>
          <text
            x={Math.min(Math.max(originX + 8, 10), SVG_WIDTH - 16)}
            y={14}
            className="fill-slate-600 font-mono text-[11px] font-semibold dark:fill-slate-300"
          >
            y
          </text>

          {/* Plotted Curves */}
          {curvePaths.map((curve, idx) =>
            curve.segments.map((d, segIdx) => (
              <path
                key={`curve-${idx}-${segIdx}`}
                d={d}
                fill="none"
                stroke={curve.color || '#0284C7'}
                strokeWidth={2.5}
                strokeLinecap="round"
                strokeLinejoin="round"
              />
            )),
          )}

          {/* Hover trace markers on curves */}
          {hoverPos &&
            compiledFunctions.map((curve, idx) => {
              const yVal = curve.fn(hoverPos.x);
              if (!Number.isFinite(yVal)) return null;
              const py = toSvgY(yVal);
              if (py < -20 || py > SVG_HEIGHT + 20) return null;
              return (
                <circle
                  key={`trace-${idx}`}
                  cx={toSvgX(hoverPos.x)}
                  cy={py}
                  r={4.5}
                  fill={curve.color || '#0284C7'}
                  stroke="#ffffff"
                  strokeWidth={1.5}
                />
              );
            })}

          {/* Notable points */}
          {points.map((pt, idx) => {
            const px = toSvgX(pt.x);
            const py = toSvgY(pt.y);
            if (px < -10 || px > SVG_WIDTH + 10 || py < -10 || py > SVG_HEIGHT + 10) {
              return null;
            }
            const style = getPointStyle(pt.kind);
            return (
              <g key={`pt-${idx}`}>
                <circle
                  cx={px}
                  cy={py}
                  r={5.5}
                  fill={style.fill}
                  stroke="#ffffff"
                  strokeWidth={2}
                />
                <text
                  x={px + 9}
                  y={py - 8}
                  className="fill-slate-800 font-mono text-[11px] font-semibold dark:fill-slate-100"
                >
                  {pt.label}
                </text>
              </g>
            );
          })}
        </svg>

        {/* Coordinate readout bar */}
        <div className="flex flex-wrap items-center justify-between gap-2 border-t border-slate-200 bg-white/90 px-3 py-2 text-xs dark:border-slate-800 dark:bg-slate-900/90">
          <div className="font-mono tabular-nums text-slate-600 dark:text-slate-300">
            {hoverPos ? (
              <span>
                Cursor: ({formatPlotNumber(hoverPos.x)}, {formatPlotNumber(hoverPos.y)})
              </span>
            ) : (
              <span>
                Rango X: [{formatPlotNumber(xRange[0])}, {formatPlotNumber(xRange[1])}] · Rango Y: [
                {formatPlotNumber(yRange[0])}, {formatPlotNumber(yRange[1])}]
              </span>
            )}
          </div>

          {!hasPlotData && (
            <div className="flex items-center gap-1.5 text-slate-500 dark:text-slate-400">
              <Compass className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Se activa automáticamente con ecuaciones, funciones o sistemas</span>
            </div>
          )}
        </div>
      </div>

      {/* Curve and point legend (clean unboxed metadata) */}
      {hasPlotData && (
        <div className="mt-3 flex flex-wrap items-center gap-x-4 gap-y-1.5 text-xs text-slate-600 dark:text-slate-300">
          {compiledFunctions.map((fn, idx) => (
            <div key={`leg-fn-${idx}`} className="flex items-center gap-1.5 font-mono">
              <span
                className="inline-block h-2.5 w-4 rounded-sm"
                style={{ backgroundColor: fn.color || '#0284C7' }}
                aria-hidden="true"
              />
              <span>{fn.label}</span>
            </div>
          ))}
          {points.map((pt, idx) => {
            const style = getPointStyle(pt.kind);
            return (
              <div key={`leg-pt-${idx}`} className="flex items-center gap-1.5">
                <span
                  className="inline-block h-2.5 w-2.5 rounded-full"
                  style={{ backgroundColor: style.fill }}
                  aria-hidden="true"
                />
                <span>{pt.label}</span>
              </div>
            );
          })}
        </div>
      )}
    </section>
  );
}
