import { ChangeDetectionStrategy, Component, input } from '@angular/core';

/** The wheat sheaf and serif wordmark of the Eurobake sign. */
@Component({
  selector: 'eb-brand',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <svg
      class="wheat"
      [attr.width]="size()"
      [attr.height]="size()"
      viewBox="0 0 32 32"
      aria-hidden="true"
    >
      <g fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round">
        <path d="M16 30V9M16 30c-2-6-6-9-10-10M16 30c2-6 6-9 10-10" />
      </g>
      <g fill="currentColor">
        <ellipse cx="16" cy="5" rx="2" ry="3.6" />
        @for (y of [10, 15, 20]; track y) {
          <ellipse
            [attr.cx]="12.6"
            [attr.cy]="y"
            rx="1.9"
            ry="3.4"
            [attr.transform]="'rotate(-35 12.6 ' + y + ')'"
          />
          <ellipse
            [attr.cx]="19.4"
            [attr.cy]="y"
            rx="1.9"
            ry="3.4"
            [attr.transform]="'rotate(35 19.4 ' + y + ')'"
          />
        }
      </g>
    </svg>
    @if (wordmark()) {
      <span class="word">Eurobake</span>
    }
  `,
  styles: `
    :host {
      display: inline-flex;
      align-items: center;
      gap: 8px;
    }
    .wheat {
      color: var(--eb-green-700);
    }
    .word {
      color: var(--eb-red-700);
      font: 700 1.65rem/1 var(--eb-font-serif);
      letter-spacing: -0.01em;
    }
    :host(.on-dark) .wheat {
      color: var(--eb-gold-400);
    }
    :host(.on-dark) .word {
      color: var(--eb-white);
    }
  `,
})
export class Brand {
  readonly size = input(32);
  readonly wordmark = input(true);
}

/** Three loaves on a board, drawn for the banners. */
@Component({
  selector: 'eb-loaves',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <svg viewBox="0 0 360 200" role="img" aria-label="Freshly baked loaves">
      <defs>
        <linearGradient id="crust" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stop-color="#f5c27a" />
          <stop offset="1" stop-color="#c9772f" />
        </linearGradient>
      </defs>
      <ellipse cx="190" cy="176" rx="150" ry="16" fill="#fdf1d6" />
      <g stroke="#8a4a1c" stroke-width="3">
        <ellipse
          cx="215"
          cy="88"
          rx="105"
          ry="58"
          fill="url(#crust)"
          transform="rotate(-18 215 88)"
        />
        <ellipse
          cx="140"
          cy="128"
          rx="100"
          ry="48"
          fill="url(#crust)"
          transform="rotate(8 140 128)"
        />
        <ellipse cx="262" cy="140" rx="70" ry="38" fill="url(#crust)" />
      </g>
      <g fill="none" stroke="#fde7bf" stroke-width="6" stroke-linecap="round">
        <path d="M180 58q10 20 6 42M215 46q10 22 6 44M250 40q10 20 6 40" />
        <path d="M90 112q12 16 8 34M128 108q12 16 8 36M166 112q12 16 8 34" />
        <path d="M238 124q8 12 6 26M268 120q8 14 6 28" />
      </g>
      <g fill="#e9bd62">
        <path d="M60 60l4 10 10 4-10 4-4 10-4-10-10-4 10-4z" />
        <path d="M318 40l3 7 7 3-7 3-3 7-3-7-7-3 7-3z" />
        <circle cx="330" cy="96" r="3" />
      </g>
    </svg>
  `,
  styles: ':host { display: block; } svg { width: 100%; height: auto; display: block; }',
})
export class Loaves {}
