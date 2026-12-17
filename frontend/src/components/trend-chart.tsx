"use client";

import { Bar, BarChart, CartesianGrid, Legend, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";

export interface TrendRow { month: string; invoiced: number; collected: number; expenses: number }

const label = (m: string) => new Date(m + "-01T00:00:00").toLocaleDateString("en-GB", { month: "short", year: "2-digit" });

/** Invoiced, collected and spent per month. */
export function TrendChart({ rows, currency }: { rows: TrendRow[]; currency: string }) {
  const data = rows.map((r) => ({ ...r, month: label(r.month), invoiced: Number(r.invoiced), collected: Number(r.collected), expenses: Number(r.expenses) }));
  return (
    <div className="h-72 w-full">
      <ResponsiveContainer>
        <BarChart data={data} margin={{ top: 8, right: 8, left: 8, bottom: 0 }}>
          <CartesianGrid strokeDasharray="3 3" stroke="currentColor" strokeOpacity={0.1} vertical={false} />
          <XAxis dataKey="month" tick={{ fill: "currentColor", fontSize: 12 }} stroke="currentColor" strokeOpacity={0.3} />
          <YAxis tick={{ fill: "currentColor", fontSize: 12 }} stroke="currentColor" strokeOpacity={0.3} tickFormatter={(v) => Number(v).toLocaleString()} width={70} />
          <Tooltip
            formatter={(v) => `${currency} ${Number(v).toLocaleString(undefined, { minimumFractionDigits: 2 })}`}
            contentStyle={{ background: "var(--tooltip-bg, #fff)", borderRadius: 8, border: "1px solid #e4e4e7", color: "#18181b" }}
          />
          <Legend iconType="circle" wrapperStyle={{ fontSize: 13 }} />
          <Bar dataKey="invoiced" name="Invoiced" fill="var(--brand-muted)" radius={[6, 6, 0, 0]} />
          <Bar dataKey="collected" name="Collected" fill="var(--brand)" radius={[6, 6, 0, 0]} />
          <Bar dataKey="expenses" name="Expenses" fill="#f59e0b" fillOpacity={0.8} radius={[6, 6, 0, 0]} />
        </BarChart>
      </ResponsiveContainer>
    </div>
  );
}
