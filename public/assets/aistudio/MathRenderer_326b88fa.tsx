import katex from 'katex';
import 'katex/dist/katex.min.css';
import { useEffect, useMemo, useRef, useState } from 'react';
import { lookupOperatorInfo, type MathOperatorDef } from '../utils/mathOperators';

interface MathRendererProps {
  latex: string;
  displayMode?: boolean;
  className?: string;
  tutorialMode?: boolean;
}

interface ActiveTooltip {
  def: MathOperatorDef;
  left: number;
  top: number;
  placement: 'above' | 'below';
}

export function MathRenderer({
  latex,
  displayMode = false,
  className = '',
  tutorialMode = false,
}: MathRendererProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mathHostRef = useRef<HTMLSpanElement | null>(null);
  const [tooltip, setTooltip] = useState<ActiveTooltip | null>(null);
  const operatorMapRef = useRef<WeakMap<HTMLElement, MathOperatorDef>>(new WeakMap());

  const html = useMemo(() => {
    const cleaned = (latex || '').trim();
    if (!cleaned) return '';
    try {
      return katex.renderToString(cleaned, {
        displayMode,
        throwOnError: false,
        strict: false,
        trust: false,
      });
    } catch {
      return '';
    }
  }, [latex, displayMode]);

  useEffect(() => {
    setTooltip(null);
    const host = mathHostRef.current;
    if (!host) return;

    const map = new WeakMap<HTMLElement, MathOperatorDef>();
    operatorMapRef.current = map;

    if (!tutorialMode) {
      return;
    }

    const katexHtml = host.querySelector('.katex-html');
    if (!katexHtml) return;

    const annotated: HTMLElement[] = [];

    const annotateElement = (el: HTMLElement, def: MathOperatorDef, isFracLine = false) => {
      if (map.has(el) || el.closest('[data-tutorial-op]') || el.querySelector('[data-tutorial-op]')) {
        return;
      }
      map.set(el, def);
      el.setAttribute('data-tutorial-op', def.id);
      el.setAttribute('tabindex', '0');
      el.setAttribute('role', 'button');
      el.setAttribute('aria-label', `${def.name}: ${def.definition}`);
      el.classList.add(isFracLine ? 'mathstep-frac-target' : 'mathstep-op-target');
      annotated.push(el);
    };

    // Binary, relational, and named operators (.mbin, .mrel, .mop)
    const opNodes = katexHtml.querySelectorAll<HTMLElement>('.mbin, .mrel, .mop');
    opNodes.forEach((node) => {
      const text = node.textContent?.trim() ?? '';
      const def = lookupOperatorInfo(text);
      if (def) {
        annotateElement(node, def);
      }
    });

    // Special uppercase symbols like Δ
    const mordNodes = katexHtml.querySelectorAll<HTMLElement>('.mord');
    mordNodes.forEach((node) => {
      if (node.children.length === 0) {
        const text = node.textContent?.trim() ?? '';
        const def = lookupOperatorInfo(text);
        if (def) {
          annotateElement(node, def);
        }
      }
    });

    // Fraction bars (.frac-line)
    const fracNodes = katexHtml.querySelectorAll<HTMLElement>('.frac-line');
    fracNodes.forEach((node) => {
      const def = lookupOperatorInfo('', 'frac-line');
      if (def) {
        annotateElement(node, def, true);
      }
    });

    // Square root signs (.sqrt-sign)
    const sqrtNodes = katexHtml.querySelectorAll<HTMLElement>('.sqrt-sign');
    sqrtNodes.forEach((node) => {
      const def = lookupOperatorInfo('', 'sqrt');
      if (def) {
        annotateElement(node, def);
      }
    });

    const showForTarget = (target: EventTarget | null) => {
      if (!(target instanceof HTMLElement)) return;
      const opEl = target.closest('[data-tutorial-op]') as HTMLElement | null;
      if (!opEl || !containerRef.current) return;
      const def = operatorMapRef.current.get(opEl);
      if (!def) return;

      const containerRect = containerRef.current.getBoundingClientRect();
      const opRect = opEl.getBoundingClientRect();
      const centerX = opRect.left - containerRect.left + opRect.width / 2;
      const clampedX = Math.max(120, Math.min(containerRect.width - 120, centerX));
      const spaceAbove = opRect.top;
      const placement: 'above' | 'below' = spaceAbove > 130 ? 'above' : 'below';
      const top =
        placement === 'above'
          ? opRect.top - containerRect.top - 8
          : opRect.bottom - containerRect.top + 8;

      setTooltip({ def, left: clampedX, top, placement });
    };

    const hideTooltip = () => setTooltip(null);

    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        setTooltip(null);
      } else if (e.key === 'Enter' || e.key === ' ') {
        const active = document.activeElement;
        if (active instanceof HTMLElement && active.hasAttribute('data-tutorial-op')) {
          e.preventDefault();
          showForTarget(active);
        }
      }
    };

    const onMouseOver = (e: MouseEvent) => showForTarget(e.target);
    const onMouseOut = (e: MouseEvent) => {
      const related = e.relatedTarget;
      if (related instanceof HTMLElement && related.closest('[data-tutorial-op]')) return;
      hideTooltip();
    };
    const onFocusIn = (e: FocusEvent) => showForTarget(e.target);
    const onFocusOut = () => hideTooltip();
    const onClick = (e: MouseEvent) => showForTarget(e.target);

    host.addEventListener('mouseover', onMouseOver);
    host.addEventListener('mouseout', onMouseOut);
    host.addEventListener('focusin', onFocusIn);
    host.addEventListener('focusout', onFocusOut);
    host.addEventListener('click', onClick);
    host.addEventListener('keydown', handleKeyDown);

    return () => {
      host.removeEventListener('mouseover', onMouseOver);
      host.removeEventListener('mouseout', onMouseOut);
      host.removeEventListener('focusin', onFocusIn);
      host.removeEventListener('focusout', onFocusOut);
      host.removeEventListener('click', onClick);
      host.removeEventListener('keydown', handleKeyDown);
      for (const el of annotated) {
        el.removeAttribute('data-tutorial-op');
        el.removeAttribute('tabindex');
        el.removeAttribute('role');
        el.removeAttribute('aria-label');
        el.classList.remove('mathstep-op-target', 'mathstep-frac-target');
      }
      setTooltip(null);
    };
  }, [html, tutorialMode]);

  if (!html) {
    return <span className={`font-mono text-sm ${className}`}>{latex}</span>;
  }

  const tooltipNode = tooltip && (
    <div
      role="tooltip"
      style={{
        left: `${tooltip.left}px`,
        top: `${tooltip.top}px`,
        transform:
          tooltip.placement === 'above' ? 'translate(-50%, -100%)' : 'translate(-50%, 0)',
      }}
      className="pointer-events-none absolute z-40 w-64 rounded-lg border border-slate-700 bg-slate-900 px-3 py-2.5 text-left text-xs text-slate-50 shadow-lg dark:border-slate-600 dark:bg-slate-800 dark:text-slate-100"
    >
      <div className="flex items-center gap-2 font-semibold text-sky-300">
        <span className="font-mono text-sm">{tooltip.def.symbol}</span>
        <span>{tooltip.def.name}</span>
      </div>
      <p className="mt-1 leading-relaxed text-slate-200 dark:text-slate-200">
        {tooltip.def.definition}
      </p>
    </div>
  );

  if (displayMode) {
    return (
      <div ref={containerRef} className={`relative ${className}`}>
        <div className="overflow-x-auto py-1 text-slate-900 dark:text-slate-100">
          <span ref={mathHostRef} dangerouslySetInnerHTML={{ __html: html }} />
        </div>
        {tooltipNode}
      </div>
    );
  }

  return (
    <span ref={containerRef} className={`relative inline-block ${className}`}>
      <span
        ref={mathHostRef}
        className="text-slate-900 dark:text-slate-100"
        dangerouslySetInnerHTML={{ __html: html }}
      />
      {tooltipNode}
    </span>
  );
}
