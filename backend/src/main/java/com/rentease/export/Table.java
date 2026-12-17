package com.rentease.export;

import java.util.ArrayList;
import java.util.List;

/** A report ready to be written as CSV or Excel: title, column names and rows of values. */
public record Table(String title, List<String> headers, List<List<Object>> rows) {
    public Table(String title, List<String> headers) {
        this(title, headers, new ArrayList<>());
    }

    public Table add(Object... values) {
        rows.add(java.util.Arrays.asList(values));
        return this;
    }
}
