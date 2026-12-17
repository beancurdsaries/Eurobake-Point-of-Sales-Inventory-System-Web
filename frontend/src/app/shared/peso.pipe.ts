import { Pipe, PipeTransform } from '@angular/core';
import { formatPeso } from '../core/money';

/** {{ 305 | peso }} renders ₱305.00. */
@Pipe({ name: 'peso' })
export class PesoPipe implements PipeTransform {
  transform(value: number | null | undefined): string {
    return formatPeso(value);
  }
}
