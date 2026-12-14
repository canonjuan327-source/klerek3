package id.jdvbusiness.uangklereklan;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipInputStream;

/** Android/SQLite implementation of the Python analyzer supplied in the original website ZIP. */
public final class KlerekAnalyzer {
    public static final long MAX_UPLOAD = 120L * 1024L * 1024L;
    private static final long MAX_EXTRACTED = 500L * 1024L * 1024L;
    private static final long MAX_DB_SIZE = 150L * 1024L * 1024L;
    private static final String[] FORMULA_COLUMNS = {
            "total_faktur", "discount", "card", "voucher", "cash_out",
            "wallet", "refund", "charity", "ol_payment"
    };

    private KlerekAnalyzer() { }

    public static String normalizeNik(String value) {
        String s = clean(value);
        if (s.endsWith(".0") && s.length() > 2 && s.substring(0, s.length() - 2).matches("\\d+")) {
            return s.substring(0, s.length() - 2);
        }
        return s;
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim();
    }

    private static String parseDate(String value) {
        String s = clean(value);
        if (s.isEmpty()) return "";
        int space = s.indexOf(' ');
        if (space >= 0) s = s.substring(0, space);
        // ISO datetime values are accepted by the desktop implementation as well.
        if (s.length() >= 10 && s.charAt(4) == '-' && s.charAt(7) == '-') s = s.substring(0, 10);
        String[] patterns = {"dd/MM/yyyy", "yyyy-MM-dd", "dd-MM-yyyy", "yyyy/MM/dd", "MM/dd/yyyy"};
        for (String pattern : patterns) {
            SimpleDateFormat format = new SimpleDateFormat(pattern, Locale.US);
            format.setLenient(false);
            format.setTimeZone(TimeZone.getTimeZone("UTC"));
            ParsePosition position = new ParsePosition(0);
            Date parsed = format.parse(s, position);
            if (parsed != null && position.getIndex() == s.length()) {
                SimpleDateFormat output = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
                output.setTimeZone(TimeZone.getTimeZone("UTC"));
                return output.format(parsed);
            }
        }
        return "";
    }

    private static BigDecimal asDecimal(String value) {
        if (value == null || value.trim().isEmpty()) return BigDecimal.ZERO;
        String s = value.trim().replace("Rp", "").replace(" ", "");
        if (s.contains(",") && s.contains(".")) {
            if (s.lastIndexOf(',') > s.lastIndexOf('.')) {
                s = s.replace(".", "").replace(',', '.');
            } else {
                s = s.replace(",", "");
            }
        } else if (s.contains(",")) {
            s = s.replace(',', '.');
        }
        try { return new BigDecimal(s); }
        catch (Exception ignored) { return BigDecimal.ZERO; }
    }

    private static long whole(BigDecimal value) {
        return value.setScale(0, RoundingMode.HALF_UP).longValue();
    }

    public static JSONObject analyze(File zipFile, String targetNik, String targetDate,
                                     String nikColumn, File cacheDir) throws Exception {
        if (zipFile.length() > MAX_UPLOAD) throw new IllegalArgumentException("Ukuran ZIP melebihi batas 120 MB.");
        String targetIso = parseDate(targetDate);
        if (targetIso.isEmpty()) throw new IllegalArgumentException("Tanggal tidak valid. Gunakan tanggal transaksi yang benar.");
        if (!("user_id".equals(nikColumn) || "nik_trans".equals(nikColumn))) {
            throw new IllegalArgumentException("Kolom NIK tidak dikenal.");
        }

        List<JSONObject> allRows = new ArrayList<>();
        JSONArray dbReport = new JSONArray();
        JSONArray skipped = new JSONArray();
        Set<String> seen = new HashSet<>();
        long[] duplicatesSkipped = new long[]{0};
        long totalExtracted = 0;
        int dbFileCount = 0;

        try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(new java.io.FileInputStream(zipFile)))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.isDirectory()) { zip.closeEntry(); continue; }
                String fileName = entry.getName();
                String lowerName = fileName.toLowerCase(Locale.ROOT);
                if (!(lowerName.endsWith(".db") || lowerName.endsWith(".sqlite") || lowerName.endsWith(".sqlite3"))) {
                    zip.closeEntry();
                    continue;
                }
                if (entry.getSize() > MAX_DB_SIZE) {
                    JSONObject skip = new JSONObject();
                    skip.put("file", fileName);
                    skip.put("reason", "Ukuran database melebihi batas 150 MB.");
                    skipped.put(skip);
                    zip.closeEntry();
                    continue;
                }

                File tempDb = File.createTempFile("klerek_", ".db", cacheDir);
                long currentSize = 0;
                boolean tooLarge = false;
                try {
                    try (BufferedOutputStream out = new BufferedOutputStream(new FileOutputStream(tempDb))) {
                        byte[] buffer = new byte[32 * 1024];
                        int read;
                        while ((read = zip.read(buffer)) != -1) {
                            currentSize += read;
                            if (currentSize > MAX_DB_SIZE) {
                                tooLarge = true;
                                break;
                            }
                            if (totalExtracted + currentSize > MAX_EXTRACTED) {
                                throw new IllegalArgumentException("Total ukuran database di dalam ZIP melebihi batas 500 MB.");
                            }
                            out.write(buffer, 0, read);
                        }
                    }
                } catch (Exception extractionError) {
                    //noinspection ResultOfMethodCallIgnored
                    tempDb.delete();
                    throw extractionError;
                } finally {
                    try {
                        zip.closeEntry();
                    } catch (IOException closeError) {
                        //noinspection ResultOfMethodCallIgnored
                        tempDb.delete();
                        throw closeError;
                    }
                }
                if (tooLarge) {
                    tempDb.delete();
                    JSONObject skip = new JSONObject();
                    skip.put("file", fileName);
                    skip.put("reason", "Ukuran database melebihi batas 150 MB.");
                    skipped.put(skip);
                    continue;
                }
                totalExtracted += currentSize;
                dbFileCount++;
                try {
                    analyzeDatabase(tempDb, fileName, targetNik, targetIso, nikColumn,
                            allRows, dbReport, seen, duplicatesSkipped);
                } finally {
                    // SQLite is read-only; the extracted working copy is removed immediately.
                    //noinspection ResultOfMethodCallIgnored
                    tempDb.delete();
                }
            }
        } catch (ZipException e) {
            throw new IllegalArgumentException("File yang diunggah bukan ZIP yang valid.");
        }

        if (dbFileCount == 0) {
            throw new IllegalArgumentException("Tidak ditemukan file .db, .sqlite, atau .sqlite3 di dalam ZIP.");
        }

        Collections.sort(allRows, new Comparator<JSONObject>() {
            @Override public int compare(JSONObject a, JSONObject b) {
                int c = a.optString("date").compareTo(b.optString("date"));
                if (c != 0) return c;
                c = a.optString("time").compareTo(b.optString("time"));
                if (c != 0) return c;
                return a.optString("faktur").compareTo(b.optString("faktur"));
            }
        });

        List<JSONObject> selectedRows = new ArrayList<>();
        Map<String, DateGroup> groups = new LinkedHashMap<>();
        for (JSONObject row : allRows) {
            String date = row.optString("date");
            DateGroup group = groups.get(date);
            if (group == null) { group = new DateGroup(date); groups.put(date, group); }
            group.count++;
            group.klerek += row.optLong("klerek");
            group.totalFaktur += row.optLong("total_faktur");
            if (targetIso.equals(date)) selectedRows.add(row);
        }

        long[] totals = new long[FORMULA_COLUMNS.length];
        long klerek = 0;
        for (JSONObject row : selectedRows) {
            for (int i = 0; i < FORMULA_COLUMNS.length; i++) totals[i] += row.optLong(FORMULA_COLUMNS[i]);
            klerek += row.optLong("klerek");
        }

        JSONObject summary = new JSONObject();
        summary.put("klerek", klerek);
        for (int i = 0; i < FORMULA_COLUMNS.length; i++) summary.put(FORMULA_COLUMNS[i], totals[i]);

        JSONArray dateSummary = new JSONArray();
        List<DateGroup> dateGroups = new ArrayList<>(groups.values());
        Collections.sort(dateGroups, (a, b) -> b.date.compareTo(a.date));
        for (DateGroup group : dateGroups) {
            JSONObject item = new JSONObject();
            item.put("date", group.date);
            item.put("count", group.count);
            item.put("klerek", group.klerek);
            item.put("total_faktur", group.totalFaktur);
            dateSummary.put(item);
        }

        JSONObject result = new JSONObject();
        result.put("target_nik", targetNik);
        result.put("target_date", targetIso);
        result.put("nik_column", nikColumn);
        result.put("zip_db_count", dbFileCount);
        result.put("db_report", dbReport);
        result.put("skipped_files", skipped);
        result.put("duplicates_skipped", duplicatesSkipped[0]);
        result.put("matching_all_dates", allRows.size());
        result.put("matching_selected_date", selectedRows.size());
        result.put("summary", summary);
        result.put("date_summary", dateSummary);
        JSONArray details = new JSONArray();
        for (JSONObject row : selectedRows) details.put(row);
        result.put("details", details);
        return result;
    }

    private static void analyzeDatabase(File file, String fileName, String targetNik, String targetIso,
                                        String nikColumn, List<JSONObject> allRows,
                                        JSONArray dbReport, Set<String> seen, long[] duplicatesSkipped) throws JSONException {
        SQLiteDatabase database = null;
        try {
            database = SQLiteDatabase.openDatabase(file.getAbsolutePath(), null, SQLiteDatabase.OPEN_READONLY);
            String tableName = null;
            try (Cursor tables = database.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null)) {
                while (tables.moveToNext()) {
                    String name = tables.getString(0);
                    if ("tx_tsale".equalsIgnoreCase(name)) { tableName = name; break; }
                }
            }
            if (tableName == null) {
                addReport(dbReport, fileName, "Tidak ada tabel tx_tsale", 0);
                return;
            }

            Map<String, Integer> columns = new HashMap<>();
            try (Cursor info = database.rawQuery("PRAGMA table_info(\"" + tableName.replace("\"", "\"\"") + "\")", null)) {
                while (info.moveToNext()) columns.put(info.getString(info.getColumnIndexOrThrow("name")).toLowerCase(Locale.ROOT), info.getInt(info.getColumnIndexOrThrow("cid")));
            }
            String[] required = {"date_tx", nikColumn, "total_faktur"};
            List<String> missing = new ArrayList<>();
            for (String name : required) if (!columns.containsKey(name)) missing.add(name);
            if (!missing.isEmpty()) {
                addReport(dbReport, fileName, "Kolom wajib tidak lengkap: " + android.text.TextUtils.join(", ", missing), 0);
                return;
            }

            long countInTable = 0;
            String quotedTable = "\"" + tableName.replace("\"", "\"\"") + "\"";
            try (Cursor rows = database.rawQuery("SELECT * FROM " + quotedTable, null)) {
                Map<String, Integer> index = new HashMap<>();
                for (int i = 0; i < rows.getColumnCount(); i++) index.put(rows.getColumnName(i).toLowerCase(Locale.ROOT), i);
                while (rows.moveToNext()) {
                    String nik = normalizeNik(read(rows, index, nikColumn));
                    if (!targetNik.equals(nik)) continue;
                    String rawDate = read(rows, index, "date_tx");
                    String dateIso = parseDate(rawDate);
                    if (dateIso.isEmpty()) continue;
                    countInTable++;

                    String storeId = read(rows, index, "store_id");
                    String userId = normalizeNik(read(rows, index, "user_id"));
                    String faktur = read(rows, index, "faktur");
                    if (!storeId.isEmpty() && !faktur.isEmpty()) {
                        String key = storeId + "\u001f" + dateIso + "\u001f" + userId + "\u001f" + faktur;
                        if (!seen.add(key)) { duplicatesSkipped[0]++; continue; }
                    }

                    BigDecimal[] amounts = new BigDecimal[FORMULA_COLUMNS.length];
                    for (int i = 0; i < FORMULA_COLUMNS.length; i++) amounts[i] = asDecimal(read(rows, index, FORMULA_COLUMNS[i]));
                    BigDecimal result = amounts[0].subtract(amounts[1]).subtract(amounts[2])
                            .subtract(amounts[3]).subtract(amounts[4]).subtract(amounts[5])
                            .subtract(amounts[6]).add(amounts[7]).subtract(amounts[8]);

                    JSONObject record = new JSONObject();
                    record.put("source_file", fileName);
                    record.put("date", dateIso);
                    record.put("date_raw", rawDate);
                    record.put("nik_selected", nik);
                    record.put("user_id", userId);
                    record.put("nik_trans", normalizeNik(read(rows, index, "nik_trans")));
                    record.put("faktur", faktur);
                    record.put("time", read(rows, index, "time_tx"));
                    for (int i = 0; i < FORMULA_COLUMNS.length; i++) record.put(FORMULA_COLUMNS[i], whole(amounts[i]));
                    record.put("klerek", whole(result));
                    allRows.add(record);
                }
            }
            addReport(dbReport, fileName, "Berhasil diperiksa", countInTable);
        } catch (Exception e) {
            String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            addReport(dbReport, fileName, "Database tidak dapat dibaca: " + message.substring(0, Math.min(160, message.length())), 0);
        } finally {
            if (database != null) database.close();
        }
    }

    private static String read(Cursor cursor, Map<String, Integer> index, String name) {
        Integer column = index.get(name.toLowerCase(Locale.ROOT));
        if (column == null || cursor.isNull(column)) return "";
        return cursor.getString(column);
    }

    private static void addReport(JSONArray report, String file, String status, long rows) throws JSONException {
        JSONObject item = new JSONObject();
        item.put("file", file);
        item.put("status", status);
        item.put("rows", rows);
        report.put(item);
    }

    private static final class DateGroup {
        final String date;
        long count;
        long klerek;
        long totalFaktur;
        DateGroup(String date) { this.date = date; }
    }
}
