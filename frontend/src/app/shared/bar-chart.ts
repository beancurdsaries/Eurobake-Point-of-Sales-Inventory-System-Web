import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { formatPeso } from '../core/money';

export interface BarPoint {
  label: string;
  value: number;
  /** Shown in the tooltip and to screen readers. */
  detail?: string;
}

/**
 * A dependency-free SVG bar chart. Scales to its container; each bar carries a <title> tooltip,
 * and a visually hidden table gives screen readers the same numbers.
 */
@Component({
  selector: 'eb-bar-chart',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <svg
      [attr.viewBox]="'0 0 ' + width + ' ' + height"
      preserveAspectRatio="none"
      aria-hidden="true"
    >
      @for (tick of ticks(); track tick.y) {
        <line x1="0" [attr.x2]="width" [attr.y1]="tick.y" [attr.y2]="tick.y" class="grid" />
      }
      @for (bar of bars(); track bar.label) {
        <rect
          [attr.x]="bar.x"
          [attr.y]="bar.y"
          [attr.width]="bar.w"
          [attr.height]="bar.h"
          rx="4"
          class="bar"
        >
          <title>{{ bar.label }}: {{ bar.detail }}</title>
        </rect>
      }
    </svg>
    <div class="labels" aria-hidden="true">
      @for (bar of bars(); track bar.label; let i = $index) {
        <span [class.hide]="bars().length > 10 && i % 2 === 1">{{ bar.label }}</span>
      }
    </div>
    <table class="sr-only">
      <caption>
        {{
          caption()
        }}
      </caption>
      <tbody>
        @for (p of points(); track p.label) {
          <tr>
            <th scope="row">{{ p.label }}</th>
            <td>{{ p.detail ?? p.value }}</td>
          </tr>
        }
      </tbody>
    </table>
  `,
  styles: `
    :host {
      display: block;
    }
    svg {
      width: 100%;
      height: 180px;
      display: block;
    }
    .grid {
      stroke: var(--eb-cream-200);
      stroke-width: 1;
      vector-effect: non-scaling-stroke;
    }
    .bar {
      fill: var(--eb-green-600);
      transition: fill 0.15s;
    }
    .bar:hover {
      fill: var(--eb-gold-500);
    }
    .labels {
      display: flex;
      justify-content: space-around;
      margin-top: 6px;
      color: var(--eb-muted);
      font-size: 0.72rem;
    }
    .labels span {
      flex: 1;
      text-align: center;
      overflow: hidden;
      white-space: nowrap;
    }
    .labels .hide {
      visibility: hidden;
    }
  `,
})
export class BarChart {
  readonly points = input.required<BarPoint[]>();
  readonly caption = input('Chart data');

  protected readonly width = 600;
  protected readonly height = 180;

  private readonly max = computed(() => Math.max(1, ...this.points().map((p) => p.value)));

  protected readonly ticks = computed(() =>
    [0.25, 0.5, 0.75, 1].map((f) => ({ y: this.height - f * (this.height - 8) })),
  );

  protected readonly bars = computed(() => {
    const points = this.points();
    const slot = this.width / Math.max(points.length, 1);
    const w = Math.max(4, slot * 0.62);
    return points.map((p, i) => {
      const h = (p.value / this.max()) * (this.height - 8);
      return {
        label: p.label,
        detail: p.detail ?? formatPeso(p.value),
        x: i * slot + (slot - w) / 2,
        y: this.height - h,
        w,
        h: Math.max(h, p.value > 0 ? 2 : 0),
      };
    });
  });
}
