/** yyyy-MM-dd in the browser's local time zone (the bakery's), as the API expects for dates. */
export function isoDate(date: Date): string {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

export function daysAgo(days: number, from = new Date()): Date {
  const result = new Date(from);
  result.setDate(result.getDate() - days);
  return result;
}
