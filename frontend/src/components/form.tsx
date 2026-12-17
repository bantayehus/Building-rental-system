"use client";

import { useEffect, useState } from "react";
import { ApiError } from "@/lib/api";
import { ErrorBox, Spinner } from "./ui";

export type FieldType = "text" | "email" | "password" | "number" | "date" | "textarea" | "select" | "checkbox" | "color" | "tel";

export interface FieldDef {
  name: string;
  label: string;
  type?: FieldType;
  required?: boolean;
  options?: { value: string; label: string }[] | string[];
  placeholder?: string;
  help?: string;
  step?: string;
  min?: number;
  full?: boolean;
  hidden?: boolean;
  disabled?: boolean;
}

export type Values = Record<string, unknown>;

/**
 * A form built from a list of field definitions. Server validation errors are shown
 * next to the matching field; other errors appear above the buttons.
 */
export function DynamicForm({ fields, initial, onSubmit, submitLabel = "Save", onCancel, onChange }: {
  fields: FieldDef[];
  initial?: Values;
  onSubmit: (values: Values) => Promise<void>;
  submitLabel?: string;
  onCancel?: () => void;
  onChange?: (values: Values, setValues: (v: Values) => void) => void;
}) {
  const [values, setValues] = useState<Values>(initial ?? {});
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [message, setMessage] = useState<string>();
  const [busy, setBusy] = useState(false);

  // Reset only when the initial values really change, not on every parent render.
  const initialKey = JSON.stringify(initial ?? {});
  useEffect(() => setValues(JSON.parse(initialKey)), [initialKey]);

  const set = (name: string, v: unknown) => {
    const next = { ...values, [name]: v };
    setValues(next);
    onChange?.(next, setValues);
  };

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setErrors({});
    setMessage(undefined);
    try {
      const clean: Values = {};
      for (const f of fields) {
        const v = values[f.name];
        if (f.type === "number") clean[f.name] = v === "" || v === undefined || v === null ? null : Number(v);
        else if (f.type === "checkbox") clean[f.name] = Boolean(v);
        else clean[f.name] = v === "" ? null : v;
      }
      Object.keys(values).forEach((k) => { if (!(k in clean)) clean[k] = values[k]; });
      await onSubmit(clean);
    } catch (err) {
      if (err instanceof ApiError) {
        setErrors(err.fieldErrors);
        setMessage(Object.keys(err.fieldErrors).length ? "Please correct the highlighted fields." : err.message);
      } else {
        setMessage("Something went wrong. Please try again.");
      }
    } finally {
      setBusy(false);
    }
  };

  return (
    <form onSubmit={submit} className="space-y-4" noValidate>
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
        {fields.filter((f) => !f.hidden).map((f) => (
          <div key={f.name} className={f.full || f.type === "textarea" ? "sm:col-span-2" : ""}>
            <Field field={f} value={values[f.name]} onChange={(v) => set(f.name, v)} error={errors[f.name]} />
          </div>
        ))}
      </div>
      <ErrorBox message={message} />
      <div className="flex justify-end gap-2 pt-2">
        {onCancel && <button type="button" className="btn-secondary" onClick={onCancel}>Cancel</button>}
        <button type="submit" className="btn-primary" disabled={busy}>
          {busy && <Spinner className="h-4 w-4 text-current" />} {submitLabel}
        </button>
      </div>
    </form>
  );
}

export function Field({ field: f, value, onChange, error }: { field: FieldDef; value: unknown; onChange: (v: unknown) => void; error?: string }) {
  const id = `f-${f.name}`;
  const common = { id, name: f.name, required: f.required, disabled: f.disabled, "aria-invalid": Boolean(error) };
  const options = (f.options ?? []).map((o) => (typeof o === "string" ? { value: o, label: o } : o));
  let input: React.ReactNode;
  switch (f.type) {
    case "textarea":
      input = <textarea {...common} rows={3} className="input" value={(value as string) ?? ""} placeholder={f.placeholder} onChange={(e) => onChange(e.target.value)} />;
      break;
    case "select":
      input = (
        <select {...common} className="input" value={(value as string) ?? ""} onChange={(e) => onChange(e.target.value)}>
          <option value="">{f.placeholder ?? "Select…"}</option>
          {options.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
        </select>
      );
      break;
    case "checkbox":
      return (
        <label className="flex items-center gap-2 pt-6 text-sm">
          <input {...common} type="checkbox" className="h-4 w-4 accent-zinc-900 dark:accent-zinc-100" checked={Boolean(value)} onChange={(e) => onChange(e.target.checked)} />
          {f.label}
        </label>
      );
    case "color":
      input = (
        <div className="flex items-center gap-2">
          <input type="color" aria-label={`${f.label} picker`} className="h-10 w-12 cursor-pointer rounded border border-zinc-300 bg-transparent dark:border-zinc-700" value={(value as string) || "#2563eb"} onChange={(e) => onChange(e.target.value)} />
          <input {...common} className="input" value={(value as string) ?? ""} onChange={(e) => onChange(e.target.value)} />
        </div>
      );
      break;
    default:
      input = (
        <input
          {...common}
          type={f.type ?? "text"}
          step={f.step ?? (f.type === "number" ? "any" : undefined)}
          min={f.min}
          className="input"
          placeholder={f.placeholder}
          value={value === null || value === undefined ? "" : String(value)}
          onChange={(e) => onChange(e.target.value)}
        />
      );
  }
  return (
    <div>
      <label htmlFor={id} className="label">{f.label}{f.required && <span className="text-red-500"> *</span>}</label>
      {input}
      {f.help && !error && <p className="mt-1 text-xs text-zinc-500 dark:text-zinc-400">{f.help}</p>}
      {error && <p className="mt-1 text-xs text-red-600 dark:text-red-400">{error}</p>}
    </div>
  );
}
