import { format, parseISO } from 'date-fns';

/** Parse a date-only string (YYYY-MM-DD) without timezone shift */
export function parseDateOnly(dateStr: string): Date {
  if (/^\d{4}-\d{2}-\d{2}$/.test(dateStr)) {
    return parseISO(`${dateStr}T12:00:00`);
  }
  return parseISO(dateStr);
}

export function formatDate(dateStr: string, fmt: string): string {
  return format(parseDateOnly(dateStr), fmt);
}
