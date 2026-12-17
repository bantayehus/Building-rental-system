package com.rentease.export;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.temporal.TemporalAccessor;
import java.util.List;

/** Writes a {@link Table} as CSV (opens in Excel, UTF-8) or as a formatted .xlsx workbook. */
public final class TableWriter {
    private TableWriter() {}

    public static byte[] csv(Table t) {
        StringBuilder b = new StringBuilder("\uFEFF");
        line(b, t.headers());
        for (List<Object> row : t.rows()) line(b, row);
        return b.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static void line(StringBuilder b, List<?> values) {
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) b.append(',');
            Object v = values.get(i);
            String s = v == null ? "" : v instanceof BigDecimal d ? d.toPlainString() : String.valueOf(v);
            // Cells starting with = + - @ could run as formulas in spreadsheet programs.
            if (!s.isEmpty() && "=+-@".indexOf(s.charAt(0)) >= 0 && !(v instanceof Number)) s = "'" + s;
            if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
                s = "\"" + s.replace("\"", "\"\"") + "\"";
            }
            b.append(s);
        }
        b.append("\r\n");
    }

    public static byte[] xlsx(Table t) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet(safeSheetName(t.title()));
            Font bold = wb.createFont();
            bold.setBold(true);
            CellStyle head = wb.createCellStyle();
            head.setFont(bold);
            head.setBorderBottom(BorderStyle.THIN);
            CellStyle money = wb.createCellStyle();
            money.setDataFormat(wb.createDataFormat().getFormat("#,##0.00"));
            CellStyle date = wb.createCellStyle();
            date.setDataFormat(wb.createDataFormat().getFormat("yyyy-mm-dd"));
            CellStyle titleStyle = wb.createCellStyle();
            Font big = wb.createFont();
            big.setBold(true);
            big.setFontHeightInPoints((short) 13);
            titleStyle.setFont(big);

            Row title = sheet.createRow(0);
            Cell tc = title.createCell(0);
            tc.setCellValue(t.title());
            tc.setCellStyle(titleStyle);
            Row h = sheet.createRow(2);
            for (int i = 0; i < t.headers().size(); i++) {
                Cell c = h.createCell(i);
                c.setCellValue(t.headers().get(i));
                c.setCellStyle(head);
            }
            int r = 3;
            for (List<Object> row : t.rows()) {
                Row x = sheet.createRow(r++);
                for (int i = 0; i < row.size(); i++) {
                    Object v = row.get(i);
                    if (v == null) continue;
                    Cell c = x.createCell(i);
                    if (v instanceof BigDecimal d) {
                        c.setCellValue(d.doubleValue());
                        c.setCellStyle(money);
                    } else if (v instanceof Number n) {
                        c.setCellValue(n.doubleValue());
                    } else if (v instanceof LocalDate d) {
                        c.setCellValue(d);
                        c.setCellStyle(date);
                    } else if (v instanceof Boolean bo) {
                        c.setCellValue(bo ? "Yes" : "No");
                    } else if (v instanceof TemporalAccessor) {
                        c.setCellValue(v.toString());
                    } else {
                        c.setCellValue(String.valueOf(v));
                    }
                }
            }
            sheet.createFreezePane(0, 3);
            for (int i = 0; i < t.headers().size(); i++) {
                try {
                    sheet.autoSizeColumn(i);
                    sheet.setColumnWidth(i, Math.min(sheet.getColumnWidth(i) + 512, 60 * 256));
                } catch (Throwable noFonts) {
                    // Servers without fonts cannot measure text; fall back to a fixed width.
                    sheet.setColumnWidth(i, 18 * 256);
                }
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Could not create the Excel file", e);
        }
    }

    private static String safeSheetName(String s) {
        String n = s.replaceAll("[\\\\/?*\\[\\]:]", " ").trim();
        return n.isEmpty() ? "Report" : n.length() > 31 ? n.substring(0, 31) : n;
    }
}
