"use client";

import { Bar, BarChart, CartesianGrid, Cell, Legend, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";

export interface Slice { name: string; value: number; color: string }

const tooltipStyle = { borderRadius: 12, border: "1px solid rgb(148 163 184 / 0.3)", background: "rgb(255 255 255 / 0.96)", color: "#0f172a", fontSize: 13 };

/** A donut with the total in the middle and a small legend underneath. */
export function Donut({ slices, center, sub, format = (v) => v.toLocaleString() }: {
  slices: Slice[]; center: React.ReactNode; sub?: string; format?: (v: number) => string;
}) {
  const shown = slices.filter((s) => s.value > 0);
  const empty = shown.length === 0;
  return (
    <div>
      <div className="relative h-52">
        <ResponsiveContainer>
          <PieChart>
            <Pie data={empty ? [{ name: "None", value: 1, color: "var(--color-zinc-200)" }] : shown} dataKey="value" nameKey="name"
              innerRadius="68%" outerRadius="92%" paddingAngle={empty ? 0 : 3} cornerRadius={6} stroke="none" isAnimationActive={false}>
              {(empty ? [{ color: "var(--color-zinc-200)" }] : shown).map((s, i) => <Cell key={i} fill={s.color} />)}
            </Pie>
            {!empty && <Tooltip formatter={(v) => format(Number(v))} contentStyle={tooltipStyle} />}
          </PieChart>
        </ResponsiveContainer>
        <div className="pointer-events-none absolute inset-0 flex flex-col items-center justify-center">
          <span className="text-2xl font-bold tabular-nums text-zinc-900 dark:text-zinc-50">{center}</span>
          {sub && <span className="max-w-[9rem] text-center text-xs leading-tight text-zinc-500">{sub}</span>}
        </div>
      </div>
      <ul className="mt-3 grid grid-cols-2 gap-x-4 gap-y-1.5 text-sm">
        {slices.map((s) => (
          <li key={s.name} className="flex items-center justify-between gap-2">
            <span className="flex items-center gap-2 text-zinc-600 dark:text-zinc-300"><span className="h-2.5 w-2.5 rounded-full" style={{ background: s.color }} />{s.name}</span>
            <span className="font-medium tabular-nums">{format(s.value)}</span>
          </li>
        ))}
      </ul>
    </div>
  );
}

/** Income and expenses side by side for each building. */
export function BuildingBars({ rows, currency }: { rows: { building: string; income: number; expenses: number }[]; currency: string }) {
  if (rows.length === 0) return <p className="py-16 text-center text-sm text-zinc-500">No income or expenses this month yet.</p>;
  return (
    <div className="h-64 w-full">
      <ResponsiveContainer>
        <BarChart data={rows} margin={{ top: 8, right: 8, left: 8, bottom: 0 }} barGap={4}>
          <CartesianGrid strokeDasharray="3 3" stroke="currentColor" strokeOpacity={0.1} vertical={false} />
          <XAxis dataKey="building" tick={{ fill: "currentColor", fontSize: 12 }} stroke="currentColor" strokeOpacity={0.3} />
          <YAxis tick={{ fill: "currentColor", fontSize: 12 }} stroke="currentColor" strokeOpacity={0.3} tickFormatter={(v) => Number(v).toLocaleString()} width={70} />
          <Tooltip formatter={(v) => `${currency} ${Number(v).toLocaleString(undefined, { minimumFractionDigits: 2 })}`} contentStyle={tooltipStyle} cursor={{ fill: "rgb(99 102 241 / 0.06)" }} />
          <Legend iconType="circle" wrapperStyle={{ fontSize: 13 }} />
          <Bar dataKey="income" name="Income" fill="#6366f1" radius={[6, 6, 0, 0]} maxBarSize={36} />
          <Bar dataKey="expenses" name="Expenses" fill="#e879f9" radius={[6, 6, 0, 0]} maxBarSize={36} />
        </BarChart>
      </ResponsiveContainer>
    </div>
  );
}
