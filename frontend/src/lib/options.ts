/** Shared choices used by several forms. */

export const PERIODS = [
  { value: "1", label: "Every month" }, { value: "2", label: "Every 2 months" }, { value: "3", label: "Every 3 months" },
  { value: "4", label: "Every 4 months" }, { value: "6", label: "Every 6 months" }, { value: "12", label: "Every year" },
];

export const CYCLES = PERIODS;

export function periodLabel(months?: number) {
  if (!months) return "—";
  return PERIODS.find((p) => p.value === String(months))?.label ?? `Every ${months} months`;
}

export const UNIT_KINDS = [
  { value: "UNIT", label: "Unit (rented monthly)" },
  { value: "WHOLE_FLOOR", label: "Whole floor (rented monthly)" },
  { value: "EVENT_SPACE", label: "Event space (booked per event)" },
];

export const KIND_LABEL: Record<string, string> = { UNIT: "Unit", WHOLE_FLOOR: "Whole floor", EVENT_SPACE: "Event space" };

export const PRICE_UNITS = [
  { value: "EVENT", label: "per event" }, { value: "DAY", label: "per day" },
  { value: "HALF_DAY", label: "per half day" }, { value: "HOUR", label: "per hour" },
];

export const priceUnitLabel = (u?: string) => PRICE_UNITS.find((p) => p.value === u)?.label ?? "";

export function months(n?: number) {
  if (!n) return "—";
  return n === 1 ? "1 month" : `${n} months`;
}
