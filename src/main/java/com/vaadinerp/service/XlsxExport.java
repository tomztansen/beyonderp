package com.vaadinerp.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.function.LongSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;

/**
 * Penyusun file .xlsx untuk tombol "Export Excel" di grid. Tiap sel membawa teks yang tampil di grid
 * dan nilai mentahnya: tanggal jadi sel tanggal, angka jadi angka, selebihnya teks apa adanya, sehingga
 * Excel tidak menebak-nebak (nomor tag 26-11/1927 tidak berubah jadi tanggal). Ditulis streaming
 * (SXSSF) supaya memori tetap kecil pada data besar.
 */
public final class XlsxExport {

    /** Satu sel: teks yang tampil di grid dan nilai mentahnya (boleh null). */
    public record Value(String display, Object raw) {
    }

    /** Batas ekspor "semua baris" pada grid berhalaman. */
    public static final int MAX_ROWS = 100_000;

    /** Ekspor ditolak; pesannya boleh ditampilkan ke pengguna. */
    public static final class Rejected extends RuntimeException {
        public Rejected(String message) {
            super(message);
        }
    }

    private static final int MAX_CELL_TEXT = 32_767;
    private static final Pattern ISO_TEXT = Pattern.compile("(\\d{4}-\\d{2}-\\d{2})(?:[ T](\\d{2}:\\d{2}(?::\\d{2})?).*)?");
    private static final Pattern MONTH_NAME = Pattern.compile("\\d{1,2}([ /.-])[A-Za-z]{3}.*");
    private static final Pattern NUMERIC_DATE = Pattern.compile("\\d{1,2}([/.-])\\d{1,2}.*");

    private XlsxExport() {
    }

    /**
     * Semua baris sesuai filter untuk grid berhalaman. Melebihi batas = ditolak, bukan dipotong diam-diam;
     * hasil kosong padahal ada datanya (query gagal ditelan service) juga ditolak.
     */
    public static <T> List<T> allRows(LongSupplier count, IntFunction<List<T>> fetch) {
        long total = count.getAsLong();
        if (total > MAX_ROWS) {
            throw new Rejected("Too many rows (" + total + "); the limit is " + MAX_ROWS
                    + ". Narrow the filter and try again.");
        }
        List<T> rows = fetch.apply(MAX_ROWS);
        if (rows.isEmpty() && total > 0) {
            throw new Rejected("Could not read the data. Please try again.");
        }
        return rows;
    }

    /** rows dibaca sekali dan boleh dibuat saat diminta, supaya data besar tidak digandakan di memori. */
    public static byte[] build(List<String> headers, Iterable<List<Value>> rows) throws IOException {
        try (SXSSFWorkbook wb = new SXSSFWorkbook(100); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Data");
            Map<String, CellStyle> styles = new HashMap<>();
            int[] width = new int[headers.size()];
            Row head = sheet.createRow(0);
            for (int i = 0; i < headers.size(); i++) {
                head.createCell(i).setCellValue(headers.get(i));
                width[i] = headers.get(i).length();
            }
            int r = 1;
            for (List<Value> values : rows) {
                Row row = sheet.createRow(r++);
                for (int i = 0; i < values.size(); i++) {
                    Value v = values.get(i);
                    if (v.display() == null || v.display().isEmpty()) {
                        continue;
                    }
                    write(row.createCell(i), v, wb, styles);
                    width[i] = Math.max(width[i], v.display().length());
                }
            }
            // Kolom sempit membuat Excel menampilkan #### pada tanggal.
            for (int i = 0; i < width.length; i++) {
                sheet.setColumnWidth(i, Math.min(60, width[i] + 3) * 256);
            }
            wb.write(out);
            return out.toByteArray();
        }
    }

    private static void write(Cell cell, Value v, SXSSFWorkbook wb, Map<String, CellStyle> styles) {
        String display = v.display();
        Object raw = v.raw();
        if (raw instanceof java.sql.Time || raw instanceof LocalTime) {
            LocalTime t = raw instanceof LocalTime lt ? lt : ((java.sql.Time) raw).toLocalTime();
            cell.setCellValue(t.toSecondOfDay() / 86_400d);
            style(cell, display.length() > 5 ? "hh:mm:ss" : "hh:mm", wb, styles);
            return;
        }
        LocalDateTime when = dateOf(display, raw);
        if (when != null && when.getYear() >= 1900) {
            cell.setCellValue(when);
            style(cell, dateFormat(display), wb, styles);
            return;
        }
        if (raw instanceof Number n && writeNumber(cell, display, n, wb, styles)) {
            return;
        }
        cell.setCellValue(display.length() > MAX_CELL_TEXT ? display.substring(0, MAX_CELL_TEXT) : display);
    }

    private static LocalDateTime dateOf(String display, Object raw) {
        if (raw instanceof java.sql.Timestamp ts) {
            return ts.toLocalDateTime();
        }
        if (raw instanceof java.sql.Date d) {
            return d.toLocalDate().atStartOfDay();
        }
        if (raw instanceof java.util.Date d) {
            return new java.sql.Timestamp(d.getTime()).toLocalDateTime();
        }
        if (raw instanceof LocalDate d) {
            return d.atStartOfDay();
        }
        if (raw instanceof LocalDateTime dt) {
            return dt;
        }
        if (raw instanceof OffsetDateTime odt) {
            return odt.toLocalDateTime();
        }
        if (raw instanceof ZonedDateTime zdt) {
            return zdt.toLocalDateTime();
        }
        if (raw instanceof Instant i) {
            return LocalDateTime.ofInstant(i, ZoneId.systemDefault());
        }
        // Teks ISO yang oleh grid ditampilkan dalam format lain = memang tanggal.
        if (raw instanceof String s && !s.equals(display)) {
            Matcher m = ISO_TEXT.matcher(s);
            if (m.matches()) {
                try {
                    LocalDate d = LocalDate.parse(m.group(1));
                    return m.group(2) == null ? d.atStartOfDay() : d.atTime(LocalTime.parse(m.group(2)));
                } catch (DateTimeParseException e) {
                    return null;
                }
            }
        }
        return null;
    }

    /** Format Excel mengikuti bentuk teks di grid. */
    private static String dateFormat(String display) {
        Matcher name = MONTH_NAME.matcher(display);
        Matcher numeric = NUMERIC_DATE.matcher(display);
        String format;
        if (display.matches("\\d{4}-.*")) {
            format = "yyyy-mm-dd";
        } else if (name.matches()) {
            format = "dd" + name.group(1) + "mmm" + name.group(1) + "yyyy";
        } else {
            String sep = numeric.matches() ? numeric.group(1) : "/";
            format = "dd" + sep + "mm" + sep + "yyyy";
        }
        if (display.matches(".*\\d{1,2}:\\d{2}:\\d{2}.*")) {
            return format + " hh:mm:ss";
        }
        return display.matches(".*\\d{1,2}:\\d{2}.*") ? format + " hh:mm" : format;
    }

    /**
     * Angka hanya bila teks di grid memang menyatakan nilai mentahnya (titik atau koma desimal). Kolom LOV
     * menyimpan id tetapi menampilkan label, jadi tidak boleh ditulis sebagai angka.
     */
    private static boolean writeNumber(Cell cell, String display, Number n, SXSSFWorkbook wb,
            Map<String, CellStyle> styles) {
        if (display.matches("-?0\\d.*")) {
            return false;
        }
        BigDecimal value;
        try {
            value = new BigDecimal(n.toString());
        } catch (NumberFormatException e) {
            return false;
        }
        for (String[] sep : new String[][] { { ",", "." }, { ".", "," } }) {
            String group = Pattern.quote(sep[0]);
            if (!display.matches("-?(\\d{1,3}(" + group + "\\d{3})+|\\d+)(" + Pattern.quote(sep[1]) + "\\d+)?")) {
                continue;
            }
            BigDecimal shown = new BigDecimal(display.replace(sep[0], "").replace(sep[1], "."));
            if (shown.precision() > 15 || value.setScale(shown.scale(), RoundingMode.HALF_UP).compareTo(shown) != 0) {
                continue;
            }
            cell.setCellValue(value.doubleValue());
            boolean grouped = display.contains(sep[0]);
            if (grouped || shown.scale() > 0 || value.stripTrailingZeros().scale() > 0) {
                String format = grouped ? "#,##0" : "0";
                style(cell, shown.scale() > 0 ? format + "." + "0".repeat(shown.scale()) : format, wb, styles);
            }
            return true;
        }
        return false;
    }

    private static void style(Cell cell, String format, SXSSFWorkbook wb, Map<String, CellStyle> styles) {
        cell.setCellStyle(styles.computeIfAbsent(format, f -> {
            CellStyle s = wb.createCellStyle();
            s.setDataFormat(wb.createDataFormat().getFormat(f));
            return s;
        }));
    }
}
