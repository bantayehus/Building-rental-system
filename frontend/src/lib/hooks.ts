"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { api, ApiError, withQuery } from "./api";
import type { Lookup, LookupCategory, Page } from "./types";

/** Loads data from the API and reloads when the path or query changes. */
export function useApi<T>(path: string | null, query?: Record<string, string | number | boolean | undefined | null>) {
  const [data, setData] = useState<T | undefined>();
  const [error, setError] = useState<ApiError | undefined>();
  const [loading, setLoading] = useState(Boolean(path));
  const key = path ? withQuery(path, query) : null;
  const seq = useRef(0);

  const reload = useCallback(async () => {
    if (!key) return;
    const id = ++seq.current;
    setLoading(true);
    try {
      const result = await api<T>(key);
      if (id === seq.current) {
        setData(result);
        setError(undefined);
      }
    } catch (e) {
      if (id === seq.current) setError(e as ApiError);
    } finally {
      if (id === seq.current) setLoading(false);
    }
  }, [key]);

  useEffect(() => {
    reload();
  }, [reload]);

  return { data, error, loading, reload, setData };
}

/** A paged, searchable list with filters. */
export function useList<T>(path: string, initialFilters: Record<string, string> = {}, size = 20) {
  const [page, setPage] = useState(0);
  const [q, setQ] = useState("");
  const [debounced, setDebounced] = useState("");
  const [filters, setFilters] = useState<Record<string, string>>(initialFilters);

  useEffect(() => {
    const t = setTimeout(() => {
      setDebounced(q);
      setPage(0);
    }, 300);
    return () => clearTimeout(t);
  }, [q]);

  const result = useApi<Page<T>>(path, { ...filters, q: debounced, page, size });
  const setFilter = (k: string, v: string) => {
    setFilters((f) => ({ ...f, [k]: v }));
    setPage(0);
  };
  return { ...result, page, setPage, q, setQ, filters, setFilter };
}

/** An organization's configurable drop-down values. */
export function useLookups(category: LookupCategory) {
  const { data } = useApi<Lookup[]>("/lookups", { category });
  return (data ?? []).filter((l) => l.active).map((l) => l.label);
}
