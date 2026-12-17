import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { Order } from '../core/models';
import { PesoPipe } from './peso.pipe';

/** The printed receipt. Printing hides everything else on the page (see styles/_print.scss). */
@Component({
  selector: 'eb-receipt',
  imports: [DatePipe, PesoPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @let o = order();
    <article class="receipt" aria-label="Receipt for order {{ o.id }}">
      <header>
        <strong class="name">Eurobake</strong>
        <span>Bakery &amp; Café</span>
        <span>Official receipt</span>
      </header>
      <dl class="meta">
        <div>
          <dt>Order</dt>
          <dd>#{{ o.id }}</dd>
        </div>
        <div>
          <dt>Date</dt>
          <dd>{{ o.createdAt | date: 'd MMM y, h:mm a' }}</dd>
        </div>
        <div>
          <dt>Cashier</dt>
          <dd>{{ o.cashier }}</dd>
        </div>
      </dl>
      <table>
        <tbody>
          @for (line of o.lines; track $index) {
            <tr>
              <td>
                {{ line.productName }}<br /><small
                  >{{ line.quantity }} × {{ line.unitPrice | peso }}</small
                >
              </td>
              <td class="num">{{ line.lineTotal | peso }}</td>
            </tr>
          }
        </tbody>
        <tfoot>
          <tr class="total">
            <th>Total ({{ o.itemCount }} items)</th>
            <td class="num">{{ o.total | peso }}</td>
          </tr>
          @if (o.payment; as p) {
            @if (p.method === 'CASH') {
              <tr>
                <th>Cash</th>
                <td class="num">{{ p.tendered | peso }}</td>
              </tr>
              <tr>
                <th>Change</th>
                <td class="num">{{ p.change | peso }}</td>
              </tr>
            } @else {
              <tr>
                <th>{{ p.cardBrand }} ****{{ p.cardLast4 }}</th>
                <td class="num">{{ p.amount | peso }}</td>
              </tr>
              <tr>
                <th>Approval</th>
                <td class="num">{{ p.authCode }}</td>
              </tr>
            }
          }
        </tfoot>
      </table>
      @if (o.status === 'REFUNDED') {
        <p class="refunded">REFUNDED {{ o.refundedAt | date: 'd MMM y' }}: {{ o.refundReason }}</p>
      }
      <footer>
        <span>Ref {{ o.requestId }}</span>
        <span>Salamat po! Come back soon.</span>
      </footer>
    </article>
  `,
  styles: `
    .receipt {
      max-width: 340px;
      margin: 0 auto;
      padding: 20px;
      background: #fff;
      border: 1px dashed var(--eb-cream-200);
      font: 13px/1.45 var(--eb-font-mono);
      color: #111;
    }
    header,
    footer {
      display: grid;
      text-align: center;
      gap: 2px;
    }
    .name {
      font: 700 22px var(--eb-font-serif);
      color: var(--eb-red-700);
    }
    .meta {
      margin: 12px 0;
      padding: 8px 0;
      border-block: 1px dashed #bbb;
    }
    .meta div {
      display: flex;
      justify-content: space-between;
    }
    dt,
    dd {
      margin: 0;
    }
    table {
      width: 100%;
      border-collapse: collapse;
    }
    td,
    th {
      padding: 4px 0;
      vertical-align: top;
      text-align: left;
      font-weight: 400;
    }
    small {
      color: #555;
    }
    tfoot tr:first-child th,
    tfoot tr:first-child td {
      padding-top: 8px;
      border-top: 1px dashed #bbb;
    }
    .total th,
    .total td {
      font-weight: 700;
      font-size: 15px;
    }
    .refunded {
      margin-top: 10px;
      padding: 6px;
      border: 2px solid var(--eb-red-700);
      color: var(--eb-red-700);
      text-align: center;
      font-weight: 700;
    }
    footer {
      margin-top: 12px;
      padding-top: 8px;
      border-top: 1px dashed #bbb;
      color: #555;
    }
  `,
})
export class Receipt {
  readonly order = input.required<Order>();
}

/** Prints only the receipt; the body class is removed again once the dialog closes. */
export function printReceipt(): void {
  document.body.classList.add('printing-receipt');
  const done = () => {
    document.body.classList.remove('printing-receipt');
    window.removeEventListener('afterprint', done);
  };
  window.addEventListener('afterprint', done);
  window.print();
}
